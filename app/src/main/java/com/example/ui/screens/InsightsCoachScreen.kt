package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import com.example.ui.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Lock
import com.example.ui.icons.filled.MonetizationOn
import com.example.ui.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.UserProfile
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedPillTabs
import com.example.ui.components.StatBadgeChip
import com.example.ui.components.UserAvatar
import com.example.ui.components.firstNameOnly
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape

@Composable
fun InsightsCoachScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel
) {
    var subTab by remember { mutableIntStateOf(0) }
    var showScoringRulesInline by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SegmentedPillTabs(
            tabs = listOf("Overview", "Leaderboard", "Rewards"),
            selectedIndex = subTab,
            onSelect = { subTab = it }
        )

        AnimatedContent(
            targetState = subTab,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
            label = "insightsTabAnim"
        ) { tab ->
            when (tab) {
                0 -> InsightsOverviewContent(data = data)

                1 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "lb_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Leaderboard",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { showScoringRulesInline = !showScoringRulesInline },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .semantics {
                                            stateDescription = if (showScoringRulesInline) "Expanded" else "Collapsed"
                                        }
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = "XP scoring rules")
                                }
                            }
                        }

                        item(key = "lb_rules_inline") {
                            AnimatedVisibility(
                                visible = showScoringRulesInline,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Surface(
                                    shape = CardShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "XP Scoring",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Task +${PlatformCatalogs.XP_PER_TASK} XP · Habit +${PlatformCatalogs.XP_PER_HABIT_CHECKIN} XP",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Streak +${PlatformCatalogs.XP_STREAK_BONUS} XP · Daily cap ${PlatformCatalogs.DAILY_XP_CAP} XP",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (data.publicLeaderboard.isEmpty()) {
                            item(key = "lb_empty") {
                                EmptyStateCard(
                                    icon = Icons.Default.Leaderboard,
                                    title = "No public rankings"
                                )
                            }
                        } else {
                            if (data.publicLeaderboard.size >= 2) {
                                item(key = "lb_podium") {
                                    LeaderboardPodiumCard(
                                        topUsers = data.publicLeaderboard.take(3),
                                        currentUserId = data.userId
                                    )
                                }
                            }
                            items(data.publicLeaderboard.withIndex().toList(), key = { "lb_${it.value.userId}" }) { (index, user) ->
                                val isMe = user.userId == data.userId
                                Surface(
                                    shape = CardShape,
                                    color = if (isMe) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, if (isMe) BrandGreen else MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Rank ${index + 1}, ${if (isMe) "You, " else ""}${user.displayName}, Level ${user.level}, ${user.xp} XP"
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "#${index + 1}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = if (index == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        UserAvatar(
                                            photoBase64 = user.avatarPhotoBase64,
                                            avatarColorHex = user.avatarColorHex,
                                            displayName = user.displayName,
                                            size = 40.dp,
                                            borderColor = if (index == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isMe) "${firstNameOnly(user.displayName)} (You)" else user.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "@${user.username} · LV ${user.level}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${user.xp} XP",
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

                else -> {
                    val xp = data.profile?.xp ?: 0L
                    val coins = data.profile?.coins ?: 0L
                    val unlocked = data.profile?.unlockedItems.orEmpty()

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "coins_banner") {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = CardShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(ControlShape)
                                            .background(MaterialTheme.colorScheme.secondaryContainer)
                                            .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f), ControlShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MonetizationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "$coins Coins",
                                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            text = "Balance",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "badges_header") {
                            SectionHeader(title = "Badges")
                        }
                        items(PlatformCatalogs.badges, key = { it.id }) { badge ->
                            val earned = badge.checkUnlocked(
                                xp,
                                data.bestStreakAcrossHabits,
                                data.completedTaskCount,
                                data.completedChallengeCount
                            )
                            Surface(
                                shape = CardShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(ControlShape)
                                            .background(if (earned) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (earned) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = if (earned) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = badge.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = badge.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatBadgeChip(
                                        icon = if (earned) Icons.Default.CheckCircle else Icons.Default.Lock,
                                        label = if (earned) "Earned" else badge.requirementLabel,
                                        containerColor = if (earned) BrandGreenSoft else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (earned) BrandGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        item(key = "rewards_header") {
                            SectionHeader(title = "Shop")
                        }
                        items(PlatformCatalogs.virtualRewards, key = { it.id }) { item ->
                            val owned = unlocked.contains(item.id)
                            Surface(
                                shape = CardShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (owned) {
                                        StatBadgeChip(
                                            icon = Icons.Default.CheckCircle,
                                            label = "Owned",
                                            containerColor = BrandGreenSoft,
                                            contentColor = BrandGreen
                                        )
                                    } else {
                                        val buyInteraction = remember { MutableInteractionSource() }
                                        Button(
                                            enabled = coins >= item.coinCost,
                                            onClick = { viewModel.redeemVirtualReward(item) },
                                            interactionSource = buyInteraction,
                                            shape = ControlShape,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .pressScale(buyInteraction, enabled = coins >= item.coinCost)
                                                .semantics {
                                                    contentDescription = if (coins >= item.coinCost) {
                                                        "Redeem ${item.title} for ${item.coinCost} coins"
                                                    } else {
                                                        "Need ${item.coinCost} coins to redeem ${item.title}"
                                                    }
                                                }
                                        ) {
                                            Text(
                                                text = "${item.coinCost}",
                                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardPodiumCard(
    topUsers: List<UserProfile>,
    currentUserId: String
) {
    val first = topUsers.getOrNull(0)
    val second = topUsers.getOrNull(1)
    val third = topUsers.getOrNull(2)

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            if (second != null) {
                PodiumSlot(
                    rank = 2,
                    user = second,
                    isMe = second.userId == currentUserId,
                    avatarSize = 48.dp,
                    modifier = Modifier.weight(1f)
                )
            }
            if (first != null) {
                PodiumSlot(
                    rank = 1,
                    user = first,
                    isMe = first.userId == currentUserId,
                    avatarSize = 62.dp,
                    modifier = Modifier.weight(1.1f)
                )
            }
            if (third != null) {
                PodiumSlot(
                    rank = 3,
                    user = third,
                    isMe = third.userId == currentUserId,
                    avatarSize = 44.dp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PodiumSlot(
    rank: Int,
    user: UserProfile,
    isMe: Boolean,
    avatarSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val ringColor = if (rank == 1) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
    Column(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Rank $rank, ${if (isMe) "You, " else ""}${firstNameOnly(user.displayName)}, ${user.xp} XP"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            color = if (rank == 1) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (rank == 1) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            shape = ControlShape,
            border = BorderStroke(1.dp, ringColor)
        ) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        UserAvatar(
            photoBase64 = user.avatarPhotoBase64,
            avatarColorHex = user.avatarColorHex,
            displayName = user.displayName,
            size = avatarSize,
            borderColor = ringColor
        )
        Text(
            text = if (isMe) "${firstNameOnly(user.displayName)} (You)" else firstNameOnly(user.displayName),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "${user.xp} XP",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.Bold
        )
    }
}
