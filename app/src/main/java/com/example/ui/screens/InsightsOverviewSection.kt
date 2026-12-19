package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitItem
import com.example.engines.Engine2TrackingRepository
import com.example.ui.HabitQuestDashboardData
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.CardShape
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class DayRhythmStat(
    val dateKey: String,
    val weekdayLabel: String,
    val completedCount: Int,
    val scheduledCount: Int,
    val isToday: Boolean
)

data class HeatmapCell(
    val dateKey: String,
    val completedCount: Int,
    val scheduledCount: Int,
    val intensity: Float,
    val isToday: Boolean
)

data class HabitConsistencyStat(
    val habit: HabitItem,
    val currentStreak: Long,
    val bestStreak: Long,
    val completedLast7: Int,
    val scheduledLast7: Int,
    val ratePercent: Int,
    val dailyDoneFlags: List<Boolean>
)

object InsightsAnalytics {
    private val dateFmt = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }
    private val weekdayFmt = ThreadLocal.withInitial {
        SimpleDateFormat("EEE", Locale.US)
    }

    fun dateKeyDaysBefore(baseDateKey: String, daysBefore: Int): String {
        val cal = Calendar.getInstance()
        val parsed = runCatching { dateFmt.get()!!.parse(baseDateKey) }.getOrNull()
        if (parsed != null) cal.time = parsed
        cal.add(Calendar.DAY_OF_YEAR, -daysBefore)
        return dateFmt.get()!!.format(cal.time)
    }

    fun weekdayShortLabel(dateKey: String): String {
        val parsed = runCatching { dateFmt.get()!!.parse(dateKey) }.getOrNull() ?: return dateKey.takeLast(2)
        return weekdayFmt.get()!!.format(parsed)
    }

    private fun isCreditStatus(status: String): Boolean =
        status == CheckInStatus.COMPLETED.name || status == CheckInStatus.REST_DAY.name

    fun buildLast7DaysRhythm(
        habits: List<HabitItem>,
        checkIns: List<HabitCheckIn>,
        todayDateKey: String
    ): List<DayRhythmStat> {
        val byDate = checkIns.groupBy { it.dateKey }
        return (6 downTo 0).map { offset ->
            val dk = dateKeyDaysBefore(todayDateKey, offset)
            val completedCount = byDate[dk].orEmpty().count { isCreditStatus(it.status) }
            val scheduledCount = habits.count { Engine2TrackingRepository.isHabitScheduledForDate(it, dk) }
            DayRhythmStat(
                dateKey = dk,
                weekdayLabel = if (offset == 0) "Today" else weekdayShortLabel(dk),
                completedCount = completedCount,
                scheduledCount = scheduledCount,
                isToday = offset == 0
            )
        }
    }

    fun build28DayHeatmap(
        habits: List<HabitItem>,
        checkIns: List<HabitCheckIn>,
        todayDateKey: String
    ): List<HeatmapCell> {
        val byDate = checkIns.groupBy { it.dateKey }
        return (27 downTo 0).map { offset ->
            val dk = dateKeyDaysBefore(todayDateKey, offset)
            val completedCount = byDate[dk].orEmpty().count { isCreditStatus(it.status) }
            val scheduledCount = habits.count { Engine2TrackingRepository.isHabitScheduledForDate(it, dk) }
            val intensity = when {
                completedCount <= 0 -> 0f
                scheduledCount > 0 -> (completedCount.toFloat() / scheduledCount.toFloat()).coerceIn(0.25f, 1f)
                else -> 1f
            }
            HeatmapCell(
                dateKey = dk,
                completedCount = completedCount,
                scheduledCount = scheduledCount,
                intensity = intensity,
                isToday = offset == 0
            )
        }
    }

    fun buildHabitBreakdown(
        habits: List<HabitItem>,
        checkIns: List<HabitCheckIn>,
        todayDateKey: String
    ): List<HabitConsistencyStat> {
        val byHabit = checkIns.groupBy { it.habitId }
        val last7Keys = (6 downTo 0).map { dateKeyDaysBefore(todayDateKey, it) }
        return habits.map { habit ->
            val habitCheckIns = byHabit[habit.id].orEmpty().associateBy { it.dateKey }
            var completedLast7 = 0
            var scheduledLast7 = 0
            val dailyFlags = last7Keys.map { dk ->
                val scheduled = Engine2TrackingRepository.isHabitScheduledForDate(habit, dk)
                val done = habitCheckIns[dk]?.let { isCreditStatus(it.status) } == true
                if (scheduled) {
                    scheduledLast7++
                    if (done) completedLast7++
                } else if (done) {
                    completedLast7++
                }
                done
            }
            val denominator = scheduledLast7.coerceAtLeast(if (completedLast7 > 0) completedLast7 else 1)
            val rate = ((completedLast7.toFloat() / denominator.toFloat()) * 100f).toInt().coerceIn(0, 100)
            HabitConsistencyStat(
                habit = habit,
                currentStreak = habit.currentStreak,
                bestStreak = habit.bestStreak,
                completedLast7 = completedLast7,
                scheduledLast7 = scheduledLast7,
                ratePercent = rate,
                dailyDoneFlags = dailyFlags
            )
        }.sortedWith(
            compareByDescending<HabitConsistencyStat> { it.ratePercent }
                .thenByDescending { it.currentStreak }
                .thenBy { it.habit.title.lowercase(Locale.US) }
        )
    }
}

@Composable
fun InsightsOverviewContent(data: HabitQuestDashboardData) {
    val last7DaysStats = remember(data.checkIns, data.activeHabits, data.todayDateKey) {
        InsightsAnalytics.buildLast7DaysRhythm(data.activeHabits, data.checkIns, data.todayDateKey)
    }
    val heatmapCells = remember(data.checkIns, data.activeHabits, data.todayDateKey) {
        InsightsAnalytics.build28DayHeatmap(data.activeHabits, data.checkIns, data.todayDateKey)
    }
    val habitBreakdown = remember(data.checkIns, data.activeHabits, data.todayDateKey) {
        InsightsAnalytics.buildHabitBreakdown(data.activeHabits, data.checkIns, data.todayDateKey)
    }

    var animateBars by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { animateBars = true }
    val chartProgress by animateFloatAsState(
        targetValue = if (animateBars) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "chartRise"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "metric_tiles") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "Today",
                    value = "${data.todayHabitCompletionPercent}%",
                    description = "Today habit completion ${data.todayHabitCompletionPercent} percent",
                    accent = BrandGreen,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Best Streak",
                    value = "${data.bestStreakAcrossHabits}d",
                    description = "Best streak ${data.bestStreakAcrossHabits} days",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Tasks",
                    value = "${data.completedTaskCount}/${data.tasks.size}",
                    description = "${data.completedTaskCount} of ${data.tasks.size} tasks completed",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "chart_card") {
            SevenDayRhythmCard(
                stats = last7DaysStats,
                chartProgress = chartProgress
            )
        }

        item(key = "heatmap_card") {
            ConsistencyHeatmapCard(cells = heatmapCells)
        }

        if (habitBreakdown.isNotEmpty()) {
            item(key = "habit_breakdown_hdr") {
                SectionHeader(title = "Habit Consistency (7d)")
            }
            items(habitBreakdown, key = { "ins_hb_${it.habit.id}" }) { stat ->
                HabitConsistencyRow(stat = stat)
            }
        }

        if (data.xpLedger.isNotEmpty()) {
            item(key = "insights_recent_xp_hdr") {
                SectionHeader(title = "Recent XP")
            }
            items(data.xpLedger.take(6), key = { "ins_xp_${it.id}" }) { entry ->
                val formattedSource = when (entry.sourceType.uppercase(Locale.US)) {
                    "CHECKIN" -> "Habit"
                    "TASK" -> "Task"
                    "CHALLENGE" -> "Challenge"
                    "STREAK" -> "Streak Bonus"
                    "QUEST" -> "Quest"
                    "REWARD_REDEEM" -> "Reward"
                    else -> entry.sourceType.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
                }
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {}
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = entry.description,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formattedSource,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "+${entry.xpDelta} XP",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SevenDayRhythmCard(
    stats: List<DayRhythmStat>,
    chartProgress: Float
) {
    val weekTotal = stats.sumOf { it.completedCount }
    val weekScheduled = stats.sumOf { it.scheduledCount }
    val weekRate = if (weekScheduled > 0) {
        ((weekTotal.toFloat() / weekScheduled.toFloat()) * 100f).toInt().coerceIn(0, 100)
    } else {
        0
    }
    val chartDescription = buildString {
        append("7-day habit rhythm. Total $weekTotal check-ins")
        if (weekScheduled > 0) append(", $weekRate percent rate")
        append(". ")
        stats.forEach { stat ->
            append("${stat.weekdayLabel}: ${stat.completedCount}. ")
        }
    }

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "7-Day Rhythm",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (weekTotal == 0) {
                            "Check in today to start your momentum"
                        } else if (weekScheduled > 0) {
                            "$weekRate% weekly consistency"
                        } else {
                            "Daily completed check-ins"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "$weekTotal",
                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = BrandGreen
                )
            }

            val barColor = BrandGreen
            val barColorTop = Color(0xFF4ADE80)
            val todayBarColor = Color(0xFF16A34A)
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            val maxVal = (stats.maxOfOrNull { it.completedCount } ?: 1).coerceAtLeast(1)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .semantics { contentDescription = chartDescription }
            ) {
                val count = stats.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = slotWidth * 0.44f
                stats.forEachIndexed { idx, stat ->
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    val h = ((stat.completedCount.toFloat() / maxVal.toFloat()) * size.height) * chartProgress
                    if (h > 0f) {
                        val barBrush = if (stat.isToday) {
                            Brush.verticalGradient(
                                colors = listOf(barColorTop, todayBarColor),
                                startY = size.height - h,
                                endY = size.height
                            )
                        } else {
                            Brush.verticalGradient(
                                colors = listOf(barColor.copy(alpha = 0.92f), barColor.copy(alpha = 0.65f)),
                                startY = size.height - h,
                                endY = size.height
                            )
                        }
                        drawRoundRect(
                            brush = barBrush,
                            topLeft = Offset(x, size.height - h),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                stats.forEach { stat ->
                    Text(
                        text = "${stat.weekdayLabel}\n${stat.completedCount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = if (stat.isToday) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        color = if (stat.isToday) BrandGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsistencyHeatmapCard(cells: List<HeatmapCell>) {
    val activeDays = cells.count { it.completedCount > 0 }
    val perfectDays = cells.count { it.completedCount > 0 && (it.scheduledCount == 0 || it.completedCount >= it.scheduledCount) }
    val heatmapDescription =
        "28-day consistency heatmap. $activeDays active days out of 28, $perfectDays perfect days."

    val emptyColor = MaterialTheme.colorScheme.surfaceVariant
    val todayBorder = MaterialTheme.colorScheme.secondary

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = heatmapDescription
            }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "28-Day Heatmap",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$perfectDays perfect · $activeDays active days",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${((activeDays / 28f) * 100f).toInt()}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = BrandGreen
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                cells.chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        week.forEach { cell ->
                            val cellColor = when {
                                cell.intensity <= 0f -> emptyColor
                                cell.intensity < 0.4f -> BrandGreen.copy(alpha = 0.30f)
                                cell.intensity < 0.75f -> BrandGreen.copy(alpha = 0.58f)
                                cell.intensity < 1f -> BrandGreen.copy(alpha = 0.80f)
                                else -> BrandGreen
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.45f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cellColor)
                                    .then(
                                        if (cell.isToday) {
                                            Modifier.border(1.5.dp, todayBorder, RoundedCornerShape(6.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Less",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 6.dp)
                )
                listOf(0f, 0.3f, 0.58f, 0.8f, 1f).forEach { level ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .size(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (level == 0f) emptyColor else BrandGreen.copy(alpha = level))
                    )
                }
                Text(
                    text = "More",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun HabitConsistencyRow(stat: HabitConsistencyStat) {
    val summaryDescription =
        "${stat.habit.title}, ${stat.ratePercent} percent over last 7 days, " +
            "current streak ${stat.currentStreak} days, best streak ${stat.bestStreak} days"
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = summaryDescription
            }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stat.habit.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Streak ${stat.currentStreak}d · Best ${stat.bestStreak}d",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${stat.ratePercent}%",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (stat.ratePercent >= 70) BrandGreen else MaterialTheme.colorScheme.secondary
                )
            }
            LinearProgressIndicator(
                progress = { stat.ratePercent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = BrandGreen,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                stat.dailyDoneFlags.forEach { done ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (done) BrandGreen else MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    description: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = description
        },
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
