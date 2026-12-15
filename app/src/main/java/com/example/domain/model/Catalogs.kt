package com.example.domain.model

data class BadgeDefinition(
    val id: String,
    val title: String,
    val description: String,
    val requirementLabel: String,
    val checkUnlocked: (xp: Long, bestStreak: Long, completedTasks: Int, completedChallenges: Int) -> Boolean
)

data class VirtualRewardItem(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val coinCost: Long,
    val badgeColorHex: String,
    val virtualOnly: Boolean = true
)

data class StarterChallengeSpec(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val targetValue: Long,
    val unit: String,
    val durationDays: Long,
    val rulesSummary: String,
    val xpReward: Long,
    val coinReward: Long
)

object PlatformCatalogs {
    const val DAILY_XP_CAP = 300L
    const val XP_PER_TASK = 20L
    const val XP_PER_HABIT_CHECKIN = 25L
    const val XP_PER_PARTIAL_CHECKIN = 10L
    const val XP_STREAK_BONUS = 40L
    const val COINS_PER_HABIT = 5L
    const val COINS_PER_TASK = 4L

    /**
     * Transparent Level Progression Rule (GAM-03 & Rule 7):
     * Level 1 = 0..199 XP, Level 2 = 200..499 XP, Level 3 = 500..899 XP, etc.
     * XP required to reach Level L = (L - 1) * 150 + ((L - 1) * (L - 2) * 50) / 2
     */
    fun levelForXp(xp: Long): Long {
        var level = 1L
        while (xp >= xpThresholdForLevel(level + 1)) {
            level++
        }
        return level
    }

    fun xpThresholdForLevel(level: Long): Long {
        if (level <= 1L) return 0L
        val n = level - 1L
        return n * 150L + (n * (n - 1L) * 50L) / 2L
    }

    val categories = listOf("Study", "Coding", "Reading", "Fitness", "Mindfulness", "Health", "Campus", "Personal")

    val starterChallenges = listOf(
        StarterChallengeSpec(
            id = "plt_7day_study",
            title = "7-Day Focus Sprint",
            description = "Complete 7 study sessions in 7 days.",
            category = "Study",
            targetValue = 7,
            unit = "sessions",
            durationDays = 7,
            rulesSummary = "Study habit check-ins count once per day.",
            xpReward = 120,
            coinReward = 25
        ),
        StarterChallengeSpec(
            id = "plt_reading_140",
            title = "140-Page Reader Club",
            description = "Read 140 pages in 10 days.",
            category = "Reading",
            targetValue = 140,
            unit = "pages",
            durationDays = 10,
            rulesSummary = "Minimum 5 pages per check-in counts.",
            xpReward = 150,
            coinReward = 35
        ),
        StarterChallengeSpec(
            id = "plt_dsa_25",
            title = "25 Coding Problems Gauntlet",
            description = "Solve 25 coding problems in 14 days.",
            category = "Coding",
            targetValue = 25,
            unit = "questions",
            durationDays = 14,
            rulesSummary = "Coding habits count automatically on check-in.",
            xpReward = 200,
            coinReward = 50
        ),
        StarterChallengeSpec(
            id = "plt_campus_move",
            title = "Campus Active 210",
            description = "Log 210 active minutes across 14 days.",
            category = "Fitness",
            targetValue = 210,
            unit = "minutes",
            durationDays = 14,
            rulesSummary = "Fitness habits count toward total minutes.",
            xpReward = 180,
            coinReward = 40
        )
    )

    val badges = listOf(
        BadgeDefinition(
            id = "badge_first_step",
            title = "First Spark",
            description = "Earn your first XP.",
            requirementLabel = "25+ XP",
            checkUnlocked = { xp, _, _, _ -> xp >= 25L }
        ),
        BadgeDefinition(
            id = "badge_streak_3",
            title = "3-Day Rhythm",
            description = "Keep a 3-day habit streak.",
            requirementLabel = "3-day streak",
            checkUnlocked = { _, streak, _, _ -> streak >= 3L }
        ),
        BadgeDefinition(
            id = "badge_streak_7",
            title = "Week Warrior",
            description = "Keep a 7-day habit streak.",
            requirementLabel = "7-day streak",
            checkUnlocked = { _, streak, _, _ -> streak >= 7L }
        ),
        BadgeDefinition(
            id = "badge_task_5",
            title = "Deadline Crusher",
            description = "Complete 5 tasks.",
            requirementLabel = "5 tasks done",
            checkUnlocked = { _, _, tasks, _ -> tasks >= 5 }
        ),
        BadgeDefinition(
            id = "badge_challenger",
            title = "Challenge Finisher",
            description = "Finish 1 challenge.",
            requirementLabel = "1 challenge",
            checkUnlocked = { _, _, _, challenges -> challenges >= 1 }
        ),
        BadgeDefinition(
            id = "badge_scholar_500",
            title = "Campus Scholar",
            description = "Reach 500 total XP.",
            requirementLabel = "500+ XP",
            checkUnlocked = { xp, _, _, _ -> xp >= 500L }
        )
    )

    val virtualRewards = listOf(
        VirtualRewardItem(
            id = "rwd_crest_emerald",
            title = "Emerald Scholar Crest",
            description = "Emerald profile crest.",
            category = "Avatar Crest",
            coinCost = 20,
            badgeColorHex = "#059669"
        ),
        VirtualRewardItem(
            id = "rwd_crest_gold",
            title = "Golden Streak Crown",
            description = "Gold profile crown.",
            category = "Avatar Crest",
            coinCost = 50,
            badgeColorHex = "#D97706"
        ),
        VirtualRewardItem(
            id = "rwd_theme_aurora",
            title = "Aurora Focus Badge",
            description = "Aurora profile badge.",
            category = "Collectible",
            coinCost = 80,
            badgeColorHex = "#7C3AED"
        ),
        VirtualRewardItem(
            id = "rwd_title_architect",
            title = "\"Habit Architect\" Title",
            description = "Profile title.",
            category = "Profile Title",
            coinCost = 120,
            badgeColorHex = "#0D9488"
        )
    )
}
