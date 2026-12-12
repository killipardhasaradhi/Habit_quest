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
    val rationale: String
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
                        "rationale" to Schema.string(description = "Why this fits the student's goals and schedule")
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
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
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
            Log.w(TAG, "Primary AI model transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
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
        if (privateSettings != null && !privateSettings.aiRecommendationsEnabled) {
            return Result.failure(
                IllegalStateException("AI Habit Recommendations are turned off in your Privacy Settings.")
            )
        }

        val goalsText = profile?.goals?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Study, Fitness, Reading"
        val sharedHabitsText = if (privateSettings?.aiShareHabits != false && habits.isNotEmpty()) {
            habits.filter { !it.archived }.take(8).joinToString("; ") {
                "${it.title} (${it.targetValue} ${it.unit}, streak ${it.currentStreak})"
            }
        } else {
            "Not shared per user privacy preference"
        }
        val statsText = if (privateSettings?.aiShareStats != false) {
            "Completion rate: $completionRatePercent%, Level: ${profile?.level ?: 1}"
        } else {
            "Not shared per user privacy preference"
        }

        val prompt = """
            You are a concise, supportive student habit coach inside the HabitQuest platform.
            Respect student wellbeing: never suggest overwhelming targets, keep units explicit (minutes, pages, questions, glasses, sessions).
            Student goals: $goalsText
            Requested focus area: ${focusAreaOverride.ifBlank { "Balanced student routine" }}
            Current habits: $sharedHabitsText
            Progress summary: $statsText
            Recommend 3 realistic, measurable habits tailored to a university/college student that complement (not duplicate) existing habits.
        """.trimIndent()

        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI Coach returned an empty response."))
            }
            val json = JSONObject(rawJson)
            val summary = json.optString("coachSummary", "Here are three practical habits to boost your week.")
            val arr = json.getJSONArray("suggestions")
            val list = (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                AiHabitSuggestion(
                    title = obj.getString("title"),
                    category = obj.optString("category", "Study"),
                    targetValue = obj.optLong("targetValue", 15L).coerceIn(1L, 1000L),
                    unit = obj.optString("unit", "minutes").ifBlank { "minutes" },
                    rationale = obj.optString("rationale", "Supports steady weekly consistency.")
                )
            }
            Result.success(AiCoachRecommendationResult(summary, list))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI recommendation timed out", e)
            Result.failure(Exception("AI Coach timed out. Please try again in a moment."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI recommendation failed", e)
            Result.failure(e)
        }
    }
}
