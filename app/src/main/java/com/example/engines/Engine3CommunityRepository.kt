package com.example.engines

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.Challenge
import com.example.domain.model.ChallengeCreatorRole
import com.example.domain.model.ChallengeMembership
import com.example.domain.model.CollegeCommunity
import com.example.domain.model.Competition
import com.example.domain.model.CompetitionScope
import com.example.domain.model.Friendship
import com.example.domain.model.ModerationReport
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.StudyGroup
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VerificationMode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class Engine3CommunityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    // --- CHALLENGES ---

    fun observePublicChallenges(): Flow<List<Challenge>> = flow {
        val path = "challenges"
        db.collection("challenges")
            .whereEqualTo("visibility", "PUBLIC")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                val remote = snap.toObjects(Challenge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val starters = PlatformCatalogs.starterChallenges.map { spec ->
                    Challenge(
                        id = spec.id,
                        creatorId = "platform",
                        creatorName = "HabitQuest Official",
                        creatorRole = ChallengeCreatorRole.PLATFORM.name,
                        title = spec.title,
                        description = spec.description,
                        category = spec.category,
                        targetValue = spec.targetValue,
                        unit = spec.unit,
                        durationDays = spec.durationDays,
                        visibility = "PUBLIC",
                        verificationMode = VerificationMode.SELF.name,
                        rulesSummary = spec.rulesSummary,
                        inviteCode = spec.id.uppercase(),
                        participantLimit = 10000,
                        participantCount = 42,
                        xpReward = spec.xpReward,
                        coinReward = spec.coinReward,
                        officialCollege = false,
                        moderationStatus = "APPROVED"
                    )
                }
                val combined = (remote.filter { it.moderationStatus != "REMOVED" } +
                    starters.filter { s -> remote.none { it.id == s.id } })
                emit(combined)
            }
    }

    fun observeMyChallengeMemberships(userId: String): Flow<List<ChallengeMembership>> = flow {
        val path = "users/$userId/challenge_memberships"
        db.collection("users").document(userId).collection("challenge_memberships")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(ChallengeMembership::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    suspend fun joinChallenge(challenge: Challenge): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/challenge_memberships/${challenge.id}"
        return try {
            val uid = requireUserId()
            val memRef = db.collection("users").document(uid)
                .collection("challenge_memberships").document(challenge.id)
            memRef.set(
                mapOf(
                    "userId" to uid,
                    "challengeId" to challenge.id,
                    "challengeTitle" to challenge.title.take(120),
                    "targetValue" to challenge.targetValue,
                    "unit" to challenge.unit.take(30),
                    "currentProgress" to 0L,
                    "status" to "ACTIVE",
                    "xpReward" to challenge.xpReward,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (challenge.creatorId != "platform") {
                runCatching {
                    db.collection("challenges").document(challenge.id)
                        .update(
                            mapOf(
                                "participantCount" to FieldValue.increment(1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveChallenge(challengeId: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/challenge_memberships/$challengeId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("challenge_memberships").document(challengeId)
                .update(
                    mapOf(
                        "status" to "LEFT",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createChallenge(
        profile: UserProfile,
        title: String,
        description: String,
        category: String,
        targetValue: Long,
        unit: String,
        durationDays: Long,
        visibility: String,
        verificationMode: VerificationMode,
        rulesSummary: String,
        officialCollegeRequested: Boolean
    ): Result<String> {
        val path = "challenges"
        return try {
            val uid = requireUserId()
            val role = UserRole.fromRaw(profile.role)
            // Rule 5: Regular students CANNOT create official college challenges
            val isOfficial = officialCollegeRequested && (role == UserRole.ORGANISER || role == UserRole.ADMIN)
            val creatorRole = when {
                role == UserRole.ADMIN -> ChallengeCreatorRole.ADMIN
                isOfficial -> ChallengeCreatorRole.ORGANISER
                else -> ChallengeCreatorRole.STUDENT
            }
            val code = UUID.randomUUID().toString().take(6).uppercase()
            val docRef = db.collection("challenges").document()
            docRef.set(
                mapOf(
                    "creatorId" to uid,
                    "creatorName" to profile.displayName.ifBlank { "Student" }.take(80),
                    "creatorRole" to creatorRole.name,
                    "title" to title.trim().take(120),
                    "description" to description.trim().take(600),
                    "category" to category.ifBlank { "Study" }.take(40),
                    "targetValue" to targetValue.coerceIn(1L, 100000L),
                    "unit" to unit.trim().ifBlank { "sessions" }.take(30),
                    "durationDays" to durationDays.coerceIn(1L, 365L),
                    "visibility" to if (visibility == "PRIVATE") "PRIVATE" else "PUBLIC",
                    "verificationMode" to verificationMode.name,
                    "rulesSummary" to rulesSummary.trim().ifBlank { "Self-check verified daily." }.take(400),
                    "inviteCode" to code,
                    "participantLimit" to 200L,
                    "participantCount" to 1L,
                    "collegeId" to profile.verifiedCollegeId.ifBlank { null },
                    "xpReward" to 120L,
                    "coinReward" to 25L,
                    "officialCollege" to isOfficial,
                    "moderationStatus" to "APPROVED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Section 13.1 Shared-System Flow:
     * Updates eligible active challenges from ONE verified habit check-in without creating duplicate records.
     * Returns list of newly completed ChallengeMemberships so Engine 4 can award completion XP once!
     */
    suspend fun applyEligibleActivityToChallenges(
        unit: String,
        deltaAmount: Long,
        dateKey: String,
        activeMemberships: List<ChallengeMembership>
    ): Result<List<ChallengeMembership>> {
        if (deltaAmount <= 0L) return Result.success(emptyList())
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/challenge_memberships"
        return try {
            val uid = requireUserId()
            val newlyCompleted = mutableListOf<ChallengeMembership>()
            for (mem in activeMemberships) {
                if (mem.status != "ACTIVE") continue
                val unitMatches = mem.unit.equals(unit, ignoreCase = true) || mem.unit.equals("sessions", ignoreCase = true)
                if (!unitMatches) continue
                val increment = if (mem.unit.equals("sessions", ignoreCase = true)) 1L else deltaAmount
                // Prevent session double-counting same day when unit is sessions
                if (mem.unit.equals("sessions", ignoreCase = true) && mem.lastContributedDateKey == dateKey) continue

                val nextProgress = (mem.currentProgress + increment).coerceAtMost(mem.targetValue)
                val nextStatus = if (nextProgress >= mem.targetValue) "COMPLETED" else "ACTIVE"
                db.collection("users").document(uid)
                    .collection("challenge_memberships").document(mem.challengeId)
                    .update(
                        mapOf(
                            "currentProgress" to nextProgress,
                            "status" to nextStatus,
                            "lastContributedDateKey" to dateKey,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                if (nextStatus == "COMPLETED") {
                    newlyCompleted.add(mem.copy(currentProgress = nextProgress, status = "COMPLETED"))
                }
            }
            Result.success(newlyCompleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- FRIENDSHIPS (SOC-01..04) ---

    fun observeFriendships(userId: String): Flow<List<Friendship>> = flow {
        val path = "friendships"
        db.collection("friendships")
            .whereArrayContains("userIds", userId)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(Friendship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    suspend fun sendFriendRequest(myProfile: UserProfile, target: UserProfile): Result<Unit> {
        val uid = requireUserId()
        val pair = listOf(uid, target.userId).sorted()
        val docId = "${pair[0]}_${pair[1]}"
        val path = "friendships/$docId"
        return try {
            db.collection("friendships").document(docId).set(
                mapOf(
                    "userIds" to pair,
                    "requesterId" to uid,
                    "recipientId" to target.userId,
                    "requesterName" to myProfile.displayName.ifBlank { myProfile.username }.take(80),
                    "recipientName" to target.displayName.ifBlank { target.username }.take(80),
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun respondFriendRequest(friendshipId: String, accept: Boolean): Result<Unit> {
        val path = "friendships/$friendshipId"
        return try {
            requireUserId()
            if (accept) {
                db.collection("friendships").document(friendshipId)
                    .update(mapOf("status" to "ACCEPTED", "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
            } else {
                db.collection("friendships").document(friendshipId).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PRIVATE GROUPS (SOC-09..16) ---

    fun observeMyGroups(userId: String): Flow<List<StudyGroup>> = flow {
        val path = "groups"
        db.collection("groups")
            .whereArrayContains("memberIds", userId)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(StudyGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    suspend fun createStudyGroup(
        name: String,
        description: String,
        goalTitle: String,
        goalTarget: Long,
        goalUnit: String
    ): Result<String> {
        val path = "groups"
        return try {
            val uid = requireUserId()
            val code = UUID.randomUUID().toString().take(6).uppercase()
            val docRef = db.collection("groups").document()
            docRef.set(
                mapOf(
                    "name" to name.trim().take(80),
                    "description" to description.trim().take(300),
                    "leaderId" to uid,
                    "memberIds" to listOf(uid),
                    "moderatorIds" to listOf(uid),
                    "privacy" to "PRIVATE",
                    "inviteCode" to code,
                    "sharedGoalTitle" to goalTitle.trim().take(120),
                    "sharedGoalTarget" to goalTarget.coerceIn(1L, 1000000L),
                    "sharedGoalProgress" to 0L,
                    "sharedGoalUnit" to goalUnit.trim().ifBlank { "sessions" }.take(30),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun contributeGroupGoal(groupId: String, amount: Long): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId)
                .update(
                    mapOf(
                        "sharedGoalProgress" to FieldValue.increment(amount.coerceAtLeast(1L)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- VERIFIED COLLEGES & COMPETITIONS (COM-01..14, CMP-01..16) ---

    fun observeVerifiedColleges(): Flow<List<CollegeCommunity>> = flow {
        val path = "colleges"
        db.collection("colleges")
            .whereEqualTo("verified", true)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                val remote = snap.toObjects(CollegeCommunity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val seeded = PlatformCatalogs.verifiedColleges.map { seed ->
                    CollegeCommunity(
                        id = seed.id,
                        name = seed.name,
                        city = seed.city,
                        verified = true,
                        memberCount = 128,
                        departments = seed.departments,
                        hostels = seed.hostels
                    )
                }
                emit(remote + seeded.filter { s -> remote.none { it.id == s.id } })
            }
    }

    fun observeCompetitions(): Flow<List<Competition>> = flow {
        val path = "competitions"
        db.collection("competitions")
            .whereEqualTo("visibility", "PUBLIC")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(Competition::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    suspend fun createCompetition(
        profile: UserProfile,
        title: String,
        description: String,
        scope: CompetitionScope,
        rulesSummary: String,
        targetUnit: String
    ): Result<String> {
        val path = "competitions"
        return try {
            val uid = requireUserId()
            val role = UserRole.fromRaw(profile.role)
            val safeScope = if (scope in listOf(CompetitionScope.HOSTEL, CompetitionScope.DEPARTMENT, CompetitionScope.COLLEGE) &&
                role != UserRole.ORGANISER && role != UserRole.ADMIN
            ) {
                CompetitionScope.FRIENDS
            } else scope

            val docRef = db.collection("competitions").document()
            docRef.set(
                mapOf(
                    "title" to title.trim().take(120),
                    "description" to description.trim().take(400),
                    "scope" to safeScope.name,
                    "visibility" to "PUBLIC",
                    "collegeId" to profile.verifiedCollegeId.ifBlank { null },
                    "organiserId" to uid,
                    "participantUids" to listOf(uid),
                    "rulesSummary" to rulesSummary.trim().ifBlank { "Highest verified XP wins." }.take(400),
                    "targetUnit" to targetUnit.trim().ifBlank { "XP" }.take(30),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinCompetition(competitionId: String): Result<Unit> {
        val path = "competitions/$competitionId"
        return try {
            val uid = requireUserId()
            db.collection("competitions").document(competitionId)
                .update(
                    mapOf(
                        "participantUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- REPORTS & APPEALS (VER-10, VER-11, SOC-15) ---

    suspend fun submitReportOrAppeal(
        targetType: String,
        targetId: String,
        reason: String,
        details: String
    ): Result<Unit> {
        val path = "reports"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("reports").document()
            docRef.set(
                mapOf(
                    "reporterId" to uid,
                    "targetType" to targetType,
                    "targetId" to targetId.take(128),
                    "reason" to reason.trim().take(120),
                    "details" to details.trim().take(600),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeMyReports(userId: String): Flow<List<ModerationReport>> = flow {
        val path = "reports"
        db.collection("reports")
            .whereEqualTo("reporterId", userId)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(ModerationReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }
}
