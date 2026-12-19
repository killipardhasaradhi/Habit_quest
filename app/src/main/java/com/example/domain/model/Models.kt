package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole { STUDENT, ORGANISER, ADMIN;
    companion object {
        fun fromRaw(raw: String?): UserRole = entries.firstOrNull { it.name == raw } ?: STUDENT
    }
}

enum class VisibilityScope { PUBLIC, FRIENDS, GROUPS, COLLEGE, PRIVATE;
    companion object {
        fun fromRaw(raw: String?): VisibilityScope = entries.firstOrNull { it.name == raw } ?: PRIVATE
    }
}

enum class PriorityLevel { LOW, MEDIUM, HIGH;
    companion object {
        fun fromRaw(raw: String?): PriorityLevel = entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class ScheduleType { DAILY, WEEKLY_DAYS, FLEX_WEEKLY;
    companion object {
        fun fromRaw(raw: String?): ScheduleType = entries.firstOrNull { it.name == raw } ?: DAILY
    }
}

enum class HabitType { YES_NO, MEASURABLE;
    companion object {
        fun fromRaw(raw: String?): HabitType = entries.firstOrNull { it.name == raw } ?: YES_NO
    }
}

enum class HabitDifficulty { EASY, MEDIUM, HARD;
    companion object {
        fun fromRaw(raw: String?): HabitDifficulty = entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class CheckInStatus { COMPLETED, PARTIAL, MISSED, PENDING, REST_DAY;
    companion object {
        fun fromRaw(raw: String?): CheckInStatus = entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class XpSourceType { CHECKIN, TASK, CHALLENGE, STREAK, QUEST, REWARD_REDEEM;
    companion object {
        fun fromRaw(raw: String?): XpSourceType = entries.firstOrNull { it.name == raw } ?: CHECKIN
    }
}

enum class ChallengeCreatorRole { PLATFORM, STUDENT, ORGANISER, ADMIN;
    companion object {
        fun fromRaw(raw: String?): ChallengeCreatorRole = entries.firstOrNull { it.name == raw } ?: STUDENT
    }
}

enum class VerificationMode { SELF, FRIEND, EVIDENCE, ORGANISER;
    companion object {
        fun fromRaw(raw: String?): VerificationMode = entries.firstOrNull { it.name == raw } ?: SELF
    }
}

enum class CompetitionScope { INDIVIDUAL, FRIENDS, GROUP, HOSTEL, DEPARTMENT, COLLEGE;
    companion object {
        fun fromRaw(raw: String?): CompetitionScope = entries.firstOrNull { it.name == raw } ?: INDIVIDUAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarColorHex: String = "#0D9488",
    val avatarIcon: String = "shield",
    val avatarPhotoBase64: String = "",
    val collegeName: String = "",
    val department: String = "",
    val hostel: String = "",
    val academicYear: String = "",
    val goals: List<String> = emptyList(),
    val profileVisibility: String = VisibilityScope.PRIVATE.name,
    val leaderboardOptIn: Boolean = false,
    val xp: Long = 0L,
    val level: Long = 1L,
    val coins: Long = 0L,
    val unlockedItems: List<String> = emptyList(),
    val role: String = UserRole.STUDENT.name,
    val verifiedCollegeId: String = "",
    val selectedCollegeId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateAccountSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val aiRecommendationsEnabled: Boolean = false,
    val aiShareHabits: Boolean = false,
    val aiShareStats: Boolean = false,
    val aiConsentAccepted: Boolean = false,
    val habitRemindersEnabled: Boolean = true,
    val taskRemindersEnabled: Boolean = true,
    val socialNotificationsEnabled: Boolean = true,
    val quietHoursStart: Long = 23L,
    val quietHoursEnd: Long = 7L,
    val deactivated: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateAcademicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val collegeName: String = "",
    val department: String = "",
    val hostel: String = "",
    val academicYear: String = "",
    val goals: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarColorHex: String = "#0D9488",
    val avatarIcon: String = "shield",
    val xp: Long = 0L,
    val level: Long = 1L,
    val profileVisibility: String = VisibilityScope.PRIVATE.name,
    val leaderboardOptIn: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String = "",
    val category: String = "Study",
    val priority: String = PriorityLevel.MEDIUM.name,
    val dueDateMillis: Long = System.currentTimeMillis(),
    val startMinuteOfDay: Long = -1L,
    val endMinuteOfDay: Long = -1L,
    val completed: Boolean = false,
    val missed: Boolean = false,
    val completedAtMillis: Long? = null,
    val subtasks: List<String> = emptyList(),
    val completedSubtasks: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HabitItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "Study",
    val scheduleType: String = ScheduleType.DAILY.name,
    val scheduledDays: List<Long> = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
    val weeklyTargetCount: Long = 7L,
    val targetValue: Long = 1L,
    val minCompletionValue: Long = 1L,
    val unit: String = "sessions",
    val reduceGoal: Boolean = false,
    val difficulty: String = HabitDifficulty.MEDIUM.name,
    val priority: String = PriorityLevel.MEDIUM.name,
    val visibility: String = VisibilityScope.PRIVATE.name,
    val startMinuteOfDay: Long = -1L,
    val endMinuteOfDay: Long = -1L,
    val habitType: String = HabitType.YES_NO.name,
    val anytimeToday: Boolean = false,
    val colorHex: String = "#22C55E",
    val promptQuestion: String = "",
    val stackAfterHabitId: String = "",
    val paused: Boolean = false,
    val archived: Boolean = false,
    val currentStreak: Long = 0L,
    val bestStreak: Long = 0L,
    val startDateKey: String = "",
    val endDateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HabitCheckIn(
    @DocumentId val id: String = "",
    val userId: String = "",
    val habitId: String = "",
    val dateKey: String = "",
    val loggedValue: Long = 0L,
    val targetValue: Long = 1L,
    val status: String = CheckInStatus.PENDING.name,
    val editCount: Long = 0L,
    val lastEditNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class XpLedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceType: String = XpSourceType.CHECKIN.name,
    val sourceId: String = "",
    val description: String = "",
    val xpDelta: Long = 0L,
    val coinDelta: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = "SYSTEM",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RewardRedemption(
    @DocumentId val id: String = "",
    val userId: String = "",
    val rewardId: String = "",
    val rewardTitle: String = "",
    val coinCost: Long = 0L,
    val fulfilmentStatus: String = "UNLOCKED",
    val virtualOnly: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Challenge(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val creatorRole: String = ChallengeCreatorRole.PLATFORM.name,
    val title: String = "",
    val description: String = "",
    val category: String = "Study",
    val targetValue: Long = 7L,
    val unit: String = "sessions",
    val durationDays: Long = 7L,
    val visibility: String = "PUBLIC",
    val verificationMode: String = VerificationMode.SELF.name,
    val rulesSummary: String = "",
    val inviteCode: String = "",
    val participantLimit: Long = 100L,
    val participantCount: Long = 0L,
    val collegeId: String = "",
    val xpReward: Long = 100L,
    val coinReward: Long = 20L,
    val officialCollege: Boolean = false,
    val moderationStatus: String = "APPROVED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChallengeMembership(
    @DocumentId val id: String = "",
    val userId: String = "",
    val challengeId: String = "",
    val challengeTitle: String = "",
    val targetValue: Long = 7L,
    val unit: String = "sessions",
    val currentProgress: Long = 0L,
    val status: String = "ACTIVE",
    val xpReward: Long = 100L,
    val lastContributedDateKey: String = "",
    val evidenceNote: String = "",
    val pendingSubmissionId: String = "",
    val lastReviewStatus: String = "",
    val lastReviewNote: String = "",
    val reviewedBy: String = "",
    val reviewedAt: Timestamp? = null,
    val completionVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EvidenceSubmission(
    @DocumentId val id: String = "",
    val submissionId: String = "",
    val challengeId: String = "",
    val challengeTitle: String = "",
    val creatorId: String = "",
    val collegeId: String = "",
    val submitterId: String = "",
    val submitterName: String = "",
    val verificationMode: String = VerificationMode.EVIDENCE.name,
    val requestedDelta: Long = 1L,
    val unit: String = "sessions",
    val dateKey: String = "",
    val evidenceNote: String = "",
    val status: String = "PENDING_REVIEW",
    val reviewerId: String = "",
    val reviewerName: String = "",
    val reviewNote: String = "",
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CollegeMembershipRequest(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val userId: String = "",
    val userName: String = "",
    val collegeId: String = "",
    val collegeName: String = "",
    val studentNote: String = "",
    val status: String = "PENDING",
    val reviewedBy: String = "",
    val reviewNote: String = "",
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Friendship(
    @DocumentId val id: String = "",
    val userIds: List<String> = emptyList(),
    val requesterId: String = "",
    val recipientId: String = "",
    val requesterName: String = "",
    val recipientName: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val leaderId: String = "",
    val memberIds: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val moderatorIds: List<String> = emptyList(),
    val privacy: String = "PRIVATE",
    val inviteCode: String = "",
    val sharedGoalTitle: String = "",
    val sharedGoalTarget: Long = 50L,
    val sharedGoalProgress: Long = 0L,
    val sharedGoalUnit: String = "sessions",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupChallenge(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val groupLeaderId: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val title: String = "",
    val description: String = "",
    val targetValue: Long = 10L,
    val unit: String = "sessions",
    val memberIds: List<String> = emptyList(),
    val progressByUser: Map<String, Long> = emptyMap(),
    val memberNames: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CampusVerificationRequest(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val collegeName: String = "",
    val city: String = "",
    val departments: List<String> = emptyList(),
    val hostels: List<String> = emptyList(),
    val reason: String = "",
    val status: String = "PENDING",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CollegeCommunity(
    @DocumentId val id: String = "",
    val name: String = "",
    val city: String = "",
    val verified: Boolean = true,
    val memberCount: Long = 0L,
    val departments: List<String> = emptyList(),
    val hostels: List<String> = emptyList(),
    val organiserUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Competition(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val scope: String = CompetitionScope.COLLEGE.name,
    val visibility: String = "PUBLIC",
    val collegeId: String = "",
    val organiserId: String = "",
    val participantUids: List<String> = emptyList(),
    val rulesSummary: String = "",
    val targetUnit: String = "XP",
    val status: String = "OPEN",
    val winnerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ModerationReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "CHALLENGE",
    val targetId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "OPEN",
    val adminNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrganiserRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val collegeId: String = "",
    val collegeName: String = "",
    val roleReason: String = "",
    val status: String = "PENDING",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorId: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
