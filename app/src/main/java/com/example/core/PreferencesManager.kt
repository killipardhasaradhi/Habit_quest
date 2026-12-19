package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private val Context.dataStore by preferencesDataStore(name = "habitquest_prefs")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ReminderKind { HABIT, TASK }

data class ReminderSchedule(
    val itemId: String,
    val kind: ReminderKind,
    val title: String,
    val subtitle: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val triggerAtMillis: Long = 0L,
    val daysOfWeek: List<Int> = ALL_DAYS
) {
    fun formattedTime(): String {
        val period = if (hour >= 12) "PM" else "AM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format(Locale.US, "%d:%02d %s", displayHour, minute, period)
    }

    fun short24Hour(): String = String.format(Locale.US, "%02d:%02d", hour, minute)

    fun formattedDaysLabel(): String = formatDaysLabel(daysOfWeek)

    companion object {
        val ALL_DAYS = listOf(1, 2, 3, 4, 5, 6, 7)
        private val SUNDAY_FIRST_ORDER = listOf(7, 1, 2, 3, 4, 5, 6)
        private val DAY_LABELS = mapOf(
            7 to "Sun",
            1 to "Mon",
            2 to "Tue",
            3 to "Wed",
            4 to "Thu",
            5 to "Fri",
            6 to "Sat"
        )

        fun normalizeDays(days: List<Int>): List<Int> {
            val filtered = days.filter { it in 1..7 }.distinct().sorted()
            return if (filtered.isEmpty()) ALL_DAYS else filtered
        }

        fun formatDaysLabel(days: List<Int>): String {
            val normalized = normalizeDays(days).toSet()
            if (normalized.size == 7) return "Any day of the week"
            if (normalized == setOf(1, 2, 3, 4, 5)) return "Weekdays (Mon–Fri)"
            if (normalized == setOf(6, 7)) return "Weekends (Sat, Sun)"
            return SUNDAY_FIRST_ORDER.filter { it in normalized }.mapNotNull { DAY_LABELS[it] }.joinToString(", ")
        }
    }
}

data class ReminderRuntimeConfig(
    val habitRemindersEnabled: Boolean = true,
    val taskRemindersEnabled: Boolean = true,
    val quietHoursStart: Long = 23L,
    val quietHoursEnd: Long = 7L
)

data class AccessibilityPrefs(
    val textScale: Float = 1.0f,
    val themeMode: ThemeMode = ThemeMode.DARK
)

class PreferencesManager(private val context: Context) {
    private val keyTextScale = floatPreferencesKey("text_scale")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyRemindersJson = stringPreferencesKey("reminder_schedules_json")
    private val keyHabitRemindersOn = booleanPreferencesKey("habit_reminders_on")
    private val keyTaskRemindersOn = booleanPreferencesKey("task_reminders_on")
    private val keyQuietStart = longPreferencesKey("quiet_hours_start")
    private val keyQuietEnd = longPreferencesKey("quiet_hours_end")
    private val keyOnboardingCompleted = booleanPreferencesKey("onboarding_completed")

    val onboardingCompleted: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[keyOnboardingCompleted] ?: false
    }

    val accessibilityPrefs: Flow<AccessibilityPrefs> = context.dataStore.data.map { prefs ->
        val scale = prefs[keyTextScale] ?: 1.0f
        val modeRaw = prefs[keyThemeMode] ?: ThemeMode.DARK.name
        val mode = ThemeMode.entries.firstOrNull { it.name == modeRaw } ?: ThemeMode.DARK
        AccessibilityPrefs(textScale = scale.coerceIn(0.85f, 1.35f), themeMode = mode)
    }

    val reminderSchedules: Flow<List<ReminderSchedule>> = context.dataStore.data.map { prefs ->
        decodeSchedules(prefs[keyRemindersJson].orEmpty())
    }

    val reminderRuntimeConfig: Flow<ReminderRuntimeConfig> = context.dataStore.data.map { prefs ->
        ReminderRuntimeConfig(
            habitRemindersEnabled = prefs[keyHabitRemindersOn] ?: true,
            taskRemindersEnabled = prefs[keyTaskRemindersOn] ?: true,
            quietHoursStart = prefs[keyQuietStart] ?: 23L,
            quietHoursEnd = prefs[keyQuietEnd] ?: 7L
        )
    }

    suspend fun getReminderSchedulesSnapshot(): List<ReminderSchedule> = reminderSchedules.first()

    suspend fun getReminderRuntimeConfigSnapshot(): ReminderRuntimeConfig = reminderRuntimeConfig.first()

    suspend fun setTextScale(scale: Float) {
        context.dataStore.edit { it[keyTextScale] = scale.coerceIn(0.85f, 1.35f) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[keyThemeMode] = mode.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[keyOnboardingCompleted] = completed }
    }

    suspend fun saveReminderConfigSnapshot(config: ReminderRuntimeConfig) {
        context.dataStore.edit {
            it[keyHabitRemindersOn] = config.habitRemindersEnabled
            it[keyTaskRemindersOn] = config.taskRemindersEnabled
            it[keyQuietStart] = config.quietHoursStart.coerceIn(0L, 23L)
            it[keyQuietEnd] = config.quietHoursEnd.coerceIn(0L, 23L)
        }
    }

    suspend fun upsertReminderSchedule(schedule: ReminderSchedule) {
        context.dataStore.edit { prefs ->
            val current = decodeSchedules(prefs[keyRemindersJson].orEmpty()).toMutableList()
            val idx = current.indexOfFirst { it.itemId == schedule.itemId }
            if (idx >= 0) current[idx] = schedule else current.add(schedule)
            prefs[keyRemindersJson] = encodeSchedules(current)
        }
    }

    suspend fun removeReminderSchedule(itemId: String) {
        context.dataStore.edit { prefs ->
            val current = decodeSchedules(prefs[keyRemindersJson].orEmpty())
                .filterNot { it.itemId == itemId }
            prefs[keyRemindersJson] = encodeSchedules(current)
        }
    }

    suspend fun clearReminderSchedules() {
        context.dataStore.edit { prefs ->
            prefs.remove(keyRemindersJson)
        }
    }

    suspend fun clearAllPreferences() {
        context.dataStore.edit { it.clear() }
    }

    private fun decodeSchedules(raw: String): List<ReminderSchedule> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val kindRaw = obj.optString("kind")
                    if (kindRaw == "ROUTINE") continue
                    val kind = ReminderKind.entries.firstOrNull { it.name == kindRaw }
                        ?: ReminderKind.HABIT
                    val daysJson = obj.optJSONArray("daysOfWeek")
                    val days = if (daysJson != null) {
                        ReminderSchedule.normalizeDays(
                            List(daysJson.length()) { idx -> daysJson.optInt(idx, 0) }
                        )
                    } else {
                        ReminderSchedule.ALL_DAYS
                    }
                    add(
                        ReminderSchedule(
                            itemId = obj.optString("itemId"),
                            kind = kind,
                            title = obj.optString("title"),
                            subtitle = obj.optString("subtitle"),
                            hour = obj.optInt("hour", 8).coerceIn(0, 23),
                            minute = obj.optInt("minute", 0).coerceIn(0, 59),
                            enabled = obj.optBoolean("enabled", true),
                            triggerAtMillis = obj.optLong("triggerAtMillis", 0L),
                            daysOfWeek = days
                        )
                    )
                }
            }.filter { it.itemId.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun encodeSchedules(list: List<ReminderSchedule>): String {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("itemId", s.itemId)
                    put("kind", s.kind.name)
                    put("title", s.title)
                    put("subtitle", s.subtitle)
                    put("hour", s.hour)
                    put("minute", s.minute)
                    put("enabled", s.enabled)
                    put("triggerAtMillis", s.triggerAtMillis)
                    put("daysOfWeek", JSONArray(ReminderSchedule.normalizeDays(s.daysOfWeek)))
                }
            )
        }
        return arr.toString()
    }
}
