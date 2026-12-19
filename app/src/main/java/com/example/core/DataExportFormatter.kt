package com.example.core

import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitItem
import com.example.domain.model.TaskItem
import com.example.domain.model.UserProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure Kotlin formatter for full user data backups (JSON) and habit history spreadsheets (CSV).
 * Avoids android/org.json stubs so formatting rules remain fast and unit-testable on the JVM.
 */
object DataExportFormatter {

    fun currentExportTimestampIso(nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(nowMillis))
    }

    fun buildBackupFileName(extension: String, nowMillis: Long = System.currentTimeMillis()): String {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val safeExt = extension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "json" }
        return "habitquest-backup-${dayFmt.format(Date(nowMillis))}.$safeExt"
    }

    fun escapeJson(value: String): String = buildString(value.length + 8) {
        value.forEach { ch ->
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
    }

    private fun jsonStr(value: String): String = "\"${escapeJson(value)}\""

    fun buildFullBackupJson(
        userId: String,
        profile: UserProfile?,
        habits: List<HabitItem>,
        tasks: List<TaskItem>,
        checkIns: List<HabitCheckIn>,
        reminders: List<ReminderSchedule>,
        exportedAtIso: String = currentExportTimestampIso()
    ): String = buildString {
        appendLine("{")
        appendLine("  \"schemaVersion\": 2,")
        appendLine("  \"exportedAt\": ${jsonStr(exportedAtIso)},")
        appendLine("  \"user\": {")
        appendLine("    \"userId\": ${jsonStr(userId)},")
        appendLine("    \"displayName\": ${jsonStr(profile?.displayName.orEmpty())},")
        appendLine("    \"username\": ${jsonStr(profile?.username.orEmpty())},")
        appendLine("    \"collegeName\": ${jsonStr(profile?.collegeName.orEmpty())},")
        appendLine("    \"department\": ${jsonStr(profile?.department.orEmpty())},")
        appendLine("    \"role\": ${jsonStr(profile?.role ?: "STUDENT")},")
        appendLine("    \"xp\": ${profile?.xp ?: 0L},")
        appendLine("    \"level\": ${profile?.level ?: 1L},")
        appendLine("    \"coins\": ${profile?.coins ?: 0L}")
        appendLine("  },")
        appendLine("  \"summary\": {")
        appendLine("    \"habitsTracked\": ${habits.size},")
        appendLine("    \"tasksRecorded\": ${tasks.size},")
        appendLine("    \"checkInsLogged\": ${checkIns.size},")
        appendLine("    \"remindersConfigured\": ${reminders.size}")
        appendLine("  },")

        append("  \"habits\": [")
        if (habits.isNotEmpty()) {
            appendLine()
            habits.forEachIndexed { idx, h ->
                appendLine("    {")
                appendLine("      \"id\": ${jsonStr(h.id)},")
                appendLine("      \"title\": ${jsonStr(h.title)},")
                appendLine("      \"category\": ${jsonStr(h.category)},")
                appendLine("      \"habitType\": ${jsonStr(h.habitType)},")
                appendLine("      \"targetValue\": ${h.targetValue},")
                appendLine("      \"unit\": ${jsonStr(h.unit)},")
                appendLine("      \"scheduleType\": ${jsonStr(h.scheduleType)},")
                appendLine("      \"scheduledDays\": [${h.scheduledDays.joinToString(", ")}],")
                appendLine("      \"anytimeToday\": ${h.anytimeToday},")
                appendLine("      \"startMinuteOfDay\": ${h.startMinuteOfDay},")
                appendLine("      \"endMinuteOfDay\": ${h.endMinuteOfDay},")
                appendLine("      \"currentStreak\": ${h.currentStreak},")
                appendLine("      \"bestStreak\": ${h.bestStreak},")
                appendLine("      \"paused\": ${h.paused},")
                appendLine("      \"archived\": ${h.archived}")
                append("    }")
                if (idx < habits.lastIndex) append(",")
                appendLine()
            }
            append("  ")
        }
        appendLine("],")

        append("  \"tasks\": [")
        if (tasks.isNotEmpty()) {
            appendLine()
            tasks.forEachIndexed { idx, t ->
                appendLine("    {")
                appendLine("      \"id\": ${jsonStr(t.id)},")
                appendLine("      \"title\": ${jsonStr(t.title)},")
                appendLine("      \"category\": ${jsonStr(t.category)},")
                appendLine("      \"priority\": ${jsonStr(t.priority)},")
                appendLine("      \"completed\": ${t.completed},")
                appendLine("      \"dueDateMillis\": ${t.dueDateMillis}")
                append("    }")
                if (idx < tasks.lastIndex) append(",")
                appendLine()
            }
            append("  ")
        }
        appendLine("],")

        append("  \"checkIns\": [")
        if (checkIns.isNotEmpty()) {
            appendLine()
            checkIns.forEachIndexed { idx, c ->
                appendLine("    {")
                appendLine("      \"habitId\": ${jsonStr(c.habitId)},")
                appendLine("      \"dateKey\": ${jsonStr(c.dateKey)},")
                appendLine("      \"status\": ${jsonStr(c.status)},")
                appendLine("      \"loggedValue\": ${c.loggedValue},")
                appendLine("      \"note\": ${jsonStr(c.lastEditNote)}")
                append("    }")
                if (idx < checkIns.lastIndex) append(",")
                appendLine()
            }
            append("  ")
        }
        appendLine("],")

        append("  \"reminders\": [")
        if (reminders.isNotEmpty()) {
            appendLine()
            reminders.forEachIndexed { idx, r ->
                appendLine("    {")
                appendLine("      \"itemId\": ${jsonStr(r.itemId)},")
                appendLine("      \"kind\": ${jsonStr(r.kind.name)},")
                appendLine("      \"title\": ${jsonStr(r.title)},")
                appendLine("      \"hour\": ${r.hour},")
                appendLine("      \"minute\": ${r.minute},")
                appendLine("      \"daysOfWeek\": [${r.daysOfWeek.joinToString(", ")}],")
                appendLine("      \"enabled\": ${r.enabled}")
                append("    }")
                if (idx < reminders.lastIndex) append(",")
                appendLine()
            }
            append("  ")
        }
        appendLine("]")
        append("}")
    }

    fun escapeCsv(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    fun buildCheckInsCsv(
        habits: List<HabitItem>,
        checkIns: List<HabitCheckIn>
    ): String {
        val habitById = habits.associateBy { it.id }
        val sorted = checkIns.sortedWith(compareByDescending<HabitCheckIn> { it.dateKey }.thenBy { it.habitId })
        return buildString {
            appendLine("date,habit_title,category,status,logged_value,target_value,unit,note")
            sorted.forEach { ci ->
                val habit = habitById[ci.habitId]
                val row = listOf(
                    ci.dateKey,
                    habit?.title ?: ci.habitId,
                    habit?.category.orEmpty(),
                    ci.status,
                    ci.loggedValue.toString(),
                    (habit?.targetValue ?: 1L).toString(),
                    habit?.unit.orEmpty(),
                    ci.lastEditNote
                )
                appendLine(row.joinToString(",") { escapeCsv(it) })
            }
        }
    }

    fun previewLines(content: String, maxLines: Int = 14): String {
        val lines = content.lines()
        if (lines.size <= maxLines) return content
        val omitted = lines.size - maxLines
        return lines.take(maxLines).joinToString("\n") + "\n… ($omitted more lines)"
    }

    fun formatByteSize(bytes: Int): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024f)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024f * 1024f))
    }
}
