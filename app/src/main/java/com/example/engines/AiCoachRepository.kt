package com.example.engines

import android.util.Log
import com.example.domain.model.HabitItem
import com.example.domain.model.PrivateAccountSettings
import com.example.domain.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiHabitSuggestion(
    val title: String,
    val category: String,
    val targetValue: Long,
    val unit: String,
    val rationale: String,
    val suggestedStartHour: Int = 9,
    val durationMinutes: Int = 60
)

data class AiCoachRecommendationResult(
    val coachSummary: String,
    val suggestions: List<AiHabitSuggestion>
)

class AiCoachRepository {
    companion object {
        private const val TAG = "AiCoachRepo"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
        private val EMAIL_REGEX = Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}")
        private val TOKEN_LIKE_REGEX = Regex("(?:AIza[0-9A-Za-z_-]{20,}|eyJ[a-zA-Z0-9_-]{10,}\\.[a-zA-Z0-9_-]{10,}|Bearer\\s+\\S+|password\\s*[:=]\\s*\\S+)", RegexOption.IGNORE_CASE)

        fun sanitizeFocusInput(raw: String): String {
            return raw.trim()
                .replace(EMAIL_REGEX, "[redacted-email]")
                .replace(TOKEN_LIKE_REGEX, "[redacted-secret]")
                .take(160)
        }

        fun buildSanitizedPrompt(
            profile: UserProfile?,
            privateSettings: PrivateAccountSettings?,
            habits: List<HabitItem>,
            completionRatePercent: Int,
            focusAreaOverride: String
        ): String? {
            if (privateSettings == null || !privateSettings.aiRecommendationsEnabled || !privateSettings.aiConsentAccepted) {
                return null
            }

            val shareHabits = privateSettings.aiShareHabits
            val shareStats = privateSettings.aiShareStats
            val safeFocus = sanitizeFocusInput(focusAreaOverride).ifBlank { "Balanced student schedule" }

            // Only include goals and habit titles when the user explicitly enabled habit sharing.
            val goalsText = if (shareHabits) {
                profile?.goals?.takeIf { it.isNotEmpty() }?.joinToString(", ") { sanitizeFocusInput(it) }
                    ?: "Balanced study routine"
            } else {
                "Not shared per user privacy preference"
            }
            val sharedHabitsText = if (shareHabits && habits.isNotEmpty()) {
                habits.filter { !it.archived }.take(8).joinToString("; ") {
                    "${sanitizeFocusInput(it.title)} (${it.targetValue} ${it.unit}, streak ${it.currentStreak})"
                }
            } else {
                "Not shared per user privacy preference"
            }
            val statsText = if (shareStats) {
                "Completion rate: ${completionRatePercent.coerceIn(0, 100)}%, Level: ${profile?.level ?: 1}"
            } else {
                "Not shared per user privacy preference"
            }

            return """
                You are a concise, supportive student habit coach inside the HabitQuest platform.
                Respect student wellbeing: never suggest overwhelming targets, keep units explicit (minutes, pages, questions, glasses, sessions).
                Student goals: $goalsText
                Requested focus area: $safeFocus
                Current habits: $sharedHabitsText
                Progress summary: $statsText
                Recommend 3 realistic, measurable habits tailored to a university/college student that complement (not duplicate) existing habits, each with a practical start hour and duration.
            """.trimIndent()
        }
    }

    private val recommendationSchema = Schema.obj(
        properties = mapOf(
            "coachSummary" to Schema.string(description = "Brief encouraging summary tailored to the student"),
            "suggestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short actionable habit title"),
                        "category" to Schema.string(description = "One of Study, Coding, Reading, Fitness, Mindfulness, Health"),
                        "targetValue" to Schema.integer(description = "Positive integer daily target"),
                        "unit" to Schema.string(description = "Measurement unit such as minutes, pages, questions, glasses"),
                        "rationale" to Schema.string(description = "Why this fits the student's goals and schedule"),
                        "suggestedStartHour" to Schema.integer(description = "Best hour of day 0-23 to schedule this habit"),
                        "durationMinutes" to Schema.integer(description = "Recommended time window length in minutes between 15 and 120")
                    )
                ),
                description = "3 recommended student habits"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = recommendationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        val message = e.message.orEmpty().lowercase()
        if ("app check" in message || "appcheck" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary AI model transient error; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun extractJsonObject(raw: String): JSONObject {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        val slice = if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
        return JSONObject(slice)
    }

    /**
     * ANA-15: Respects user's PrivateAccountSettings privacy toggles before building prompt.
     */
    suspend fun generateHabitRecommendations(
        profile: UserProfile?,
        privateSettings: PrivateAccountSettings?,
        habits: List<HabitItem>,
        completionRatePercent: Int,
        focusAreaOverride: String
    ): Result<AiCoachRecommendationResult> {
        val prompt = buildSanitizedPrompt(
            profile = profile,
            privateSettings = privateSettings,
            habits = habits,
            completionRatePercent = completionRatePercent,
            focusAreaOverride = focusAreaOverride
        ) ?: return Result.failure(
            IllegalStateException("Enable AI Habit Coach and accept data-sharing consent in Privacy Settings first.")
        )

        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI Coach returned an empty response."))
            }
            val json = extractJsonObject(rawJson)
            val summary = json.optString("coachSummary", "Here are three practical habits to boost your week.")
            val arr = json.optJSONArray("suggestions")
                ?: return Result.failure(IllegalStateException("AI Coach returned an unexpected format."))
            val list = (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val title = obj.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                AiHabitSuggestion(
                    title = title,
                    category = obj.optString("category", "Study").ifBlank { "Study" },
                    targetValue = obj.optLong("targetValue", 15L).coerceIn(1L, 1000L),
                    unit = obj.optString("unit", "minutes").ifBlank { "minutes" },
                    rationale = obj.optString("rationale", "Supports steady weekly consistency."),
                    suggestedStartHour = obj.optInt("suggestedStartHour", 9).coerceIn(5, 22),
                    durationMinutes = obj.optInt("durationMinutes", 45).coerceIn(15, 120)
                )
            }
            if (list.isEmpty()) {
                return Result.failure(IllegalStateException("AI Coach could not build suggestions. Please try again."))
            }
            Result.success(AiCoachRecommendationResult(summary, list))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI recommendation timed out", e)
            Result.failure(Exception("AI Coach timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI recommendation failed", e)
            Result.failure(e)
        }
    }
}
