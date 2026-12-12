package com.example.domain.model

data class HabitTemplate(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val targetValue: Long,
    val minCompletionValue: Long,
    val unit: String,
    val difficulty: HabitDifficulty,
    val reduceGoal: Boolean = false
)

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

data class VerifiedCollegeSeed(
    val id: String,
    val name: String,
    val city: String,
    val departments: List<String>,
    val hostels: List<String>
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

    val habitTemplates = listOf(
        HabitTemplate(
            id = "tpl_reading",
            title = "Daily Technical Reading",
            description = "Read textbooks, research notes, or engineering blogs daily.",
            category = "Reading",
            targetValue = 20,
            minCompletionValue = 5,
            unit = "pages",
            difficulty = HabitDifficulty.EASY
        ),
        HabitTemplate(
            id = "tpl_dsa",
            title = "DSA & Coding Practice",
            description = "Solve algorithmic problems with full focus.",
            category = "Coding",
            targetValue = 5,
            minCompletionValue = 1,
            unit = "questions",
            difficulty = HabitDifficulty.HARD
        ),
        HabitTemplate(
            id = "tpl_deep_study",
            title = "Deep Focus Study Block",
            description = "Distraction-free lecture revision or lab prep.",
            category = "Study",
            targetValue = 45,
            minCompletionValue = 15,
            unit = "minutes",
            difficulty = HabitDifficulty.MEDIUM
        ),
        HabitTemplate(
            id = "tpl_fitness",
            title = "Campus Run or Workout",
            description = "Stay energized between classes and labs.",
            category = "Fitness",
            targetValue = 30,
            minCompletionValue = 10,
            unit = "minutes",
            difficulty = HabitDifficulty.MEDIUM
        ),
        HabitTemplate(
            id = "tpl_hydration",
            title = "Hydration Check",
            description = "Drink water regularly across study blocks.",
            category = "Health",
            targetValue = 8,
            minCompletionValue = 4,
            unit = "glasses",
            difficulty = HabitDifficulty.EASY
        ),
        HabitTemplate(
            id = "tpl_screen_reduce",
            title = "Limit Late-Night Reels",
            description = "Reduce passive scrolling after 10 PM (reduce-goal).",
            category = "Mindfulness",
            targetValue = 30,
            minCompletionValue = 30,
            unit = "minutes",
            difficulty = HabitDifficulty.MEDIUM,
            reduceGoal = true
        )
    )

    val starterChallenges = listOf(
        StarterChallengeSpec(
            id = "plt_7day_study",
            title = "7-Day Focus Sprint",
            description = "Log at least 7 deep study sessions over 7 days. Platform-verified starter challenge.",
            category = "Study",
            targetValue = 7,
            unit = "sessions",
            durationDays = 7,
            rulesSummary = "Self-check verification. Matching Study check-ins auto-contribute once per day. No duplicate XP.",
            xpReward = 120,
            coinReward = 25
        ),
        StarterChallengeSpec(
            id = "plt_reading_140",
            title = "140-Page Reader Club",
            description = "Read 140 pages across any books or course notes within 10 days.",
            category = "Reading",
            targetValue = 140,
            unit = "pages",
            durationDays = 10,
            rulesSummary = "Measurable progress in pages. Minimum 5 pages per check-in counts.",
            xpReward = 150,
            coinReward = 35
        ),
        StarterChallengeSpec(
            id = "plt_dsa_25",
            title = "25 Coding Problems Gauntlet",
            description = "Sharpen problem solving by completing 25 coding questions in 14 days.",
            category = "Coding",
            targetValue = 25,
            unit = "questions",
            durationDays = 14,
            rulesSummary = "Eligible Coding habits contribute directly via Engine 2 verified check-ins.",
            xpReward = 200,
            coinReward = 50
        ),
        StarterChallengeSpec(
            id = "plt_campus_move",
            title = "Campus Active 210",
            description = "Log 210 minutes of walking, running, or sports across two weeks.",
            category = "Fitness",
            targetValue = 210,
            unit = "minutes",
            durationDays = 14,
            rulesSummary = "Rest days never break your personal streak; log active minutes when you move.",
            xpReward = 180,
            coinReward = 40
        )
    )

    val badges = listOf(
        BadgeDefinition(
            id = "badge_first_step",
            title = "First Spark",
            description = "Earned your first XP through an eligible task or habit.",
            requirementLabel = "25+ XP",
            checkUnlocked = { xp, _, _, _ -> xp >= 25L }
        ),
        BadgeDefinition(
            id = "badge_streak_3",
            title = "3-Day Rhythm",
            description = "Maintained a 3-day scheduled habit streak.",
            requirementLabel = "3-day streak",
            checkUnlocked = { _, streak, _, _ -> streak >= 3L }
        ),
        BadgeDefinition(
            id = "badge_streak_7",
            title = "Week Warrior",
            description = "Maintained a 7-day scheduled habit streak.",
            requirementLabel = "7-day streak",
            checkUnlocked = { _, streak, _, _ -> streak >= 7L }
        ),
        BadgeDefinition(
            id = "badge_task_5",
            title = "Deadline Crusher",
            description = "Completed 5 one-time tasks cleanly.",
            requirementLabel = "5 tasks done",
            checkUnlocked = { _, _, tasks, _ -> tasks >= 5 }
        ),
        BadgeDefinition(
            id = "badge_challenger",
            title = "Challenge Finisher",
            description = "Completed at least 1 community or platform challenge.",
            requirementLabel = "1 challenge",
            checkUnlocked = { _, _, _, challenges -> challenges >= 1 }
        ),
        BadgeDefinition(
            id = "badge_scholar_500",
            title = "Campus Scholar",
            description = "Reached 500 total XP across verified activities.",
            requirementLabel = "500+ XP",
            checkUnlocked = { xp, _, _, _ -> xp >= 500L }
        )
    )

    val virtualRewards = listOf(
        VirtualRewardItem(
            id = "rwd_crest_emerald",
            title = "Emerald Scholar Crest",
            description = "In-app virtual avatar frame symbolizing 100% focus.",
            category = "Avatar Crest",
            coinCost = 20,
            badgeColorHex = "#059669"
        ),
        VirtualRewardItem(
            id = "rwd_crest_gold",
            title = "Golden Streak Crown",
            description = "In-app virtual profile emblem for consistent learners.",
            category = "Avatar Crest",
            coinCost = 50,
            badgeColorHex = "#D97706"
        ),
        VirtualRewardItem(
            id = "rwd_theme_aurora",
            title = "Aurora Focus Badge",
            description = "In-app digital collectible for your profile showcase.",
            category = "Collectible",
            coinCost = 80,
            badgeColorHex = "#7C3AED"
        ),
        VirtualRewardItem(
            id = "rwd_title_architect",
            title = "\"Habit Architect\" Title",
            description = "Display title unlocked purely inside HabitQuest (not real money).",
            category = "Profile Title",
            coinCost = 120,
            badgeColorHex = "#0D9488"
        )
    )

    val verifiedColleges = listOf(
        VerifiedCollegeSeed(
            id = "col_nit_trichy",
            name = "NIT Tiruchirappalli",
            city = "Tiruchirappalli",
            departments = listOf("CSE", "ECE", "Mechanical", "Civil"),
            hostels = listOf("Agate", "Diamond", "Opal", "Emerald")
        ),
        VerifiedCollegeSeed(
            id = "col_iit_madras",
            name = "IIT Madras",
            city = "Chennai",
            departments = listOf("CSE", "EE", "Aerospace", "Data Science"),
            hostels = listOf("Cauvery", "Ganga", "Alakananda", "Sarayu")
        ),
        VerifiedCollegeSeed(
            id = "col_bits_pilani",
            name = "BITS Pilani",
            city = "Pilani",
            departments = listOf("CS", "EEE", "Mechanical", "Economics"),
            hostels = listOf("Gandhi Bhawan", "Krishna Bhawan", "Meera Bhawan")
        )
    )
}
