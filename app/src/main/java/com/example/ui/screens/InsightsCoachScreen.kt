package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AiUiState
import com.example.domain.model.CheckInStatus
import com.example.domain.model.PlatformCatalogs
import com.example.engines.AiCoachRecommendationResult
import com.example.engines.Engine2TrackingRepository
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatBadgeChip
import com.example.ui.components.parseSafeColor
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberStreak
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.TealPrimary
import com.example.ui.theme.VioletSoft
import com.example.ui.theme.VioletXp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsCoachScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    aiCoachState: AiUiState<AiCoachRecommendationResult>
) {
    var subTab by remember { mutableIntStateOf(0) }
    var showScoringRulesDialog by remember { mutableStateOf(false) }
    var focusArea by remember { mutableStateOf("Study & Exam Consistency") }

    val last7DaysStats = remember(data.checkIns, data.activeHabits) {
        (6 downTo 0).map { offset ->
            val dk = Engine2TrackingRepository.dateKeyDaysAgo(offset)
            val completedCount = data.checkIns.count {
                it.dateKey == dk && (it.status == CheckInStatus.COMPLETED.name || it.status == CheckInStatus.REST_DAY.name)
            }
            dk.takeLast(5) to completedCount
        }
    }

    val categoryCounts = remember(data.activeHabits) {
        data.activeHabits.groupingBy { it.category }.eachCount()
    }

    val mostMissedHabit = remember(data.activeHabits, data.checkIns) {
        data.activeHabits.minByOrNull { h ->
            data.checkIns.count { it.habitId == h.id && it.status == CheckInStatus.COMPLETED.name }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Analytics & AI") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Leaderboard") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("Rewards") })
        }

        when (subTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Personal Insights",
                            subtitle = "Factual stats separated across tasks vs habits"
                        )
                    }

                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile(
                                label = "Today Habits",
                                value = "${data.todayHabitCompletionPercent}%",
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Best Streak",
                                value = "${data.bestStreakAcrossHabits}d",
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Tasks Done",
                                value = "${data.completedTaskCount}/${data.tasks.size}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 7-day completion bar chart via Compose Canvas
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("7-Day Completed Check-Ins", style = MaterialTheme.typography.titleMedium)
                                val barColor = MaterialTheme.colorScheme.primary
                                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                                val maxVal = (last7DaysStats.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                ) {
                                    val count = last7DaysStats.size
                                    val slotWidth = size.width / count
                                    val barWidth = slotWidth * 0.48f
                                    last7DaysStats.forEachIndexed { idx, (_, value) ->
                                        val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                                        drawRoundRect(
                                            color = trackColor,
                                            topLeft = Offset(x, 0f),
                                            size = Size(barWidth, size.height),
                                            cornerRadius = CornerRadius(12f, 12f)
                                        )
                                        val h = (value.toFloat() / maxVal.toFloat()) * size.height
                                        if (h > 0f) {
                                            drawRoundRect(
                                                color = barColor,
                                                topLeft = Offset(x, size.height - h),
                                                size = Size(barWidth, h),
                                                cornerRadius = CornerRadius(12f, 12f)
                                            )
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    last7DaysStats.forEach { (label, valCount) ->
                                        Text(
                                            text = "$label\n($valCount)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Factual observations (ANA-13, ANA-14)
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Factual Pattern Insights", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (mostMissedHabit != null) {
                                        "Needs gentle focus: \"${mostMissedHabit.title}\" has the fewest check-ins so far. Consider lowering its minimum target on busy days."
                                    } else {
                                        "Add active habits to unlock missed-pattern and category insights."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (categoryCounts.isNotEmpty()) {
                                    Text(
                                        text = "Category mix: " + categoryCounts.entries.joinToString(" · ") { "${it.key} (${it.value})" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // AI Habit Recommendations (ANA-15) via Firebase AI Logic
                    item {
                        SectionHeader(
                            title = "AI Habit Coach",
                            subtitle = "Respects your Privacy Settings before generating suggestions"
                        )
                    }

                    item {
                        val aiAllowed = data.privateSettings?.aiRecommendationsEnabled != false
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = VioletXp)
                                        Column {
                                            Text("Personalised Suggestions", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = if (aiAllowed) {
                                                    "Privacy check: Habits=${data.privateSettings?.aiShareHabits != false}, Stats=${data.privateSettings?.aiShareStats != false}"
                                                } else {
                                                    "Disabled in Privacy Settings"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "Study & Exam Consistency",
                                        "Coding & Placement Prep",
                                        "Hostel Fitness & Sleep",
                                        "Screen-Time Reduction"
                                    ).forEach { area ->
                                        FilterChip(
                                            selected = focusArea == area,
                                            onClick = { focusArea = area },
                                            label = { Text(area) }
                                        )
                                    }
                                }

                                Button(
                                    enabled = aiAllowed && aiCoachState !is AiUiState.Loading,
                                    onClick = { viewModel.generateAiCoachRecommendations(focusArea) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("generate_ai_coach_button")
                                ) {
                                    if (aiCoachState is AiUiState.Loading) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Generating tailored habits...")
                                    } else {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Get AI Habit Recommendations")
                                    }
                                }

                                when (aiCoachState) {
                                    is AiUiState.Error -> {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = aiCoachState.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    }

                                    is AiUiState.Success -> {
                                        Text(
                                            text = aiCoachState.data.coachSummary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        aiCoachState.data.suggestions.forEach { s ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                                shape = MaterialTheme.shapes.small,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            "${s.title} (${s.targetValue} ${s.unit})",
                                                            style = MaterialTheme.typography.titleSmall
                                                        )
                                                        Text(
                                                            "${s.category} · ${s.rationale}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = { viewModel.addHabitFromAiSuggestion(s) }
                                                    ) {
                                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Text("Add")
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Public Student Rankings", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Only opt-in public profiles are listed (Rule 6 & Rule 7)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { showScoringRulesDialog = true }) {
                                Icon(Icons.Default.Info, contentDescription = "View scoring rules")
                            }
                        }
                    }

                    if (data.publicLeaderboard.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Leaderboard,
                                title = "No public rankings yet",
                                message = "Enable Public Visibility and Leaderboard Opt-in in Profile to participate."
                            )
                        }
                    } else {
                        items(data.publicLeaderboard.withIndex().toList(), key = { "lb_${it.value.userId}" }) { (index, user) ->
                            val isMe = user.userId == data.userId
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isMe) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "#${index + 1}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (index < 3) AmberStreak else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(parseSafeColor(user.avatarColorHex)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = user.displayName.take(1).uppercase(),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = androidx.compose.ui.graphics.Color.White
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isMe) "${user.displayName} (You)" else user.displayName,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "@${user.username} · Level ${user.level}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${user.xp} XP",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = VioletXp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                val xp = data.profile?.xp ?: 0L
                val coins = data.profile?.coins ?: 0L
                val unlocked = data.profile?.unlockedItems.orEmpty()

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Surface(
                            color = AmberSoft,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Stars, contentDescription = null, tint = AmberStreak)
                                Column {
                                    Text("Balance: $coins Virtual Coins", style = MaterialTheme.typography.titleSmall, color = AmberStreak)
                                    Text(
                                        "Rule 9: Virtual XP and coins are strictly in-app collectibles and never represent real money.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberStreak
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(title = "Achievement Badges", subtitle = "Earned automatically from verified activity")
                    }
                    items(PlatformCatalogs.badges, key = { it.id }) { badge ->
                        val earned = badge.checkUnlocked(
                            xp,
                            data.bestStreakAcrossHabits,
                            data.completedTaskCount,
                            data.completedChallengeCount
                        )
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (earned) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (earned) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(badge.title, style = MaterialTheme.typography.titleSmall)
                                    Text(badge.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatBadgeChip(
                                    icon = if (earned) Icons.Default.CheckCircle else Icons.Default.Lock,
                                    label = if (earned) "Unlocked" else badge.requirementLabel,
                                    containerColor = if (earned) EmeraldSoft else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (earned) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        SectionHeader(title = "Virtual Rewards Catalogue", subtitle = "Unlockable digital crests & titles")
                    }
                    items(PlatformCatalogs.virtualRewards, key = { it.id }) { item ->
                        val owned = unlocked.contains(item.id)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${item.category} · ${item.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (owned) {
                                    StatBadgeChip(
                                        icon = Icons.Default.CheckCircle,
                                        label = "Owned",
                                        containerColor = EmeraldSoft,
                                        contentColor = EmeraldSuccess
                                    )
                                } else {
                                    Button(
                                        enabled = coins >= item.coinCost,
                                        onClick = { viewModel.redeemVirtualReward(item) }
                                    ) {
                                        Text("${item.coinCost} Coins")
                                    }
                                }
                            }
                        }
                    }

                    if (data.xpLedger.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Recent XP Ledger",
                                subtitle = "Deduplicated audit trail (1 award per activity)"
                            )
                        }
                        items(data.xpLedger.take(8), key = { it.id }) { entry ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.description, style = MaterialTheme.typography.bodySmall)
                                        Text(entry.sourceType, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("+${entry.xpDelta} XP", style = MaterialTheme.typography.labelLarge, color = VioletXp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScoringRulesDialog) {
        AlertDialog(
            onDismissRequest = { showScoringRulesDialog = false },
            title = { Text("Transparent Scoring & Level Rules") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• One-time Task completion: +${PlatformCatalogs.XP_PER_TASK} XP (awarded once).")
                    Text("• Habit Check-in: +${PlatformCatalogs.XP_PER_HABIT_CHECKIN} XP full, +${PlatformCatalogs.XP_PER_PARTIAL_CHECKIN} XP partial.")
                    Text("• Streak Milestones (3/7/14/30d): +${PlatformCatalogs.XP_STREAK_BONUS} XP bonus.")
                    Text("• Daily Fair Cap: ${PlatformCatalogs.DAILY_XP_CAP} XP per day.")
                    Text("• Rule 4: One activity NEVER awards duplicate XP across overlapping routines or challenges.")
                    Text("• Level Curve: Level 2 at 200 XP, Level 3 at 500 XP, increasing smoothly each level.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showScoringRulesDialog = false }) { Text("Got it") }
            }
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = TealPrimary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
