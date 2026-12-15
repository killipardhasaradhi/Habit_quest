package com.example.engines

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.CampusVerificationRequest
import com.example.domain.model.Challenge
import com.example.domain.model.ChallengeCreatorRole
import com.example.domain.model.ChallengeMembership
import com.example.domain.model.CollegeCommunity
import com.example.domain.model.Competition
import com.example.domain.model.CompetitionScope
import com.example.domain.model.Friendship
import com.example.domain.model.GroupChallenge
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
            val existing = runCatching { memRef.get().await() }.getOrNull()
            val existingStatus = existing?.getString("status")
            if (existing != null && existing.exists() && existingStatus != "LEFT") {
                return Result.success(Unit)
            }

            if (challenge.creatorId != "platform") {
                val remoteSnap = runCatching {
                    db.collection("challenges").document(challenge.id).get().await()
                }.getOrNull()
                if (remoteSnap != null && remoteSnap.exists()) {
                    val count = remoteSnap.getLong("participantCount") ?: challenge.participantCount
                    val limit = remoteSnap.getLong("participantLimit") ?: challenge.participantLimit
                    if (count >= limit) {
                        return Result.failure(IllegalStateException("This challenge has reached its participant limit."))
                    }
                }
            }

            if (existing != null && existing.exists()) {
                memRef.update(
                    mapOf(
                        "currentProgress" to 0L,
                        "status" to "ACTIVE",
                        "lastContributedDateKey" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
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
                        "lastContributedDateKey" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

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

    suspend fun leaveChallenge(challengeId: String, creatorId: String = ""): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/challenge_memberships/$challengeId"
        return try {
            val uid = requireUserId()
            val memRef = db.collection("users").document(uid)
                .collection("challenge_memberships").document(challengeId)
            val snap = runCatching { memRef.get().await() }.getOrNull()
            val wasActive = snap?.getString("status") == "ACTIVE"
            memRef.update(
                mapOf(
                    "status" to "LEFT",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (wasActive && creatorId != "platform") {
                runCatching {
                    val chRef = db.collection("challenges").document(challengeId)
                    val chSnap = chRef.get().await()
                    val count = chSnap.getLong("participantCount") ?: 0L
                    if (chSnap.exists() && count > 0L) {
                        chRef.update(
                            mapOf(
                                "participantCount" to FieldValue.increment(-1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChallenge(challengeId: String, inviteCode: String = ""): Result<Unit> {
        val path = "challenges/$challengeId"
        return try {
            requireUserId()
            db.collection("challenges").document(challengeId).delete().await()
            val cleanCode = inviteCode.trim().uppercase()
            if (cleanCode.length >= 4) {
                runCatching {
                    db.collection("challenge_invites").document(cleanCode).delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun joinChallengeByInviteCode(rawCode: String): Result<Challenge> {
        val code = rawCode.trim().uppercase()
        val path = "challenge_invites/$code"
        return try {
            requireUserId()
            require(code.length >= 4) { "Enter a valid invite code (at least 4 characters)." }
            val starterMatch = starterChallengeObjects().firstOrNull { it.inviteCode.equals(code, ignoreCase = true) }
            val challenge: Challenge = if (starterMatch != null) {
                starterMatch
            } else {
                val publicMatch = runCatching {
                    db.collection("challenges")
                        .whereEqualTo("visibility", "PUBLIC")
                        .whereEqualTo("inviteCode", code)
                        .limit(1)
                        .get().await()
                        .toObjects(Challenge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }.getOrNull()

                if (publicMatch != null) {
                    publicMatch
                } else {
                    val inviteSnap = db.collection("challenge_invites").document(code).get().await()
                    if (!inviteSnap.exists()) {
                        return Result.failure(IllegalArgumentException("No challenge found for code $code."))
                    }
                    val challengeId = inviteSnap.getString("challengeId").orEmpty()
                    if (challengeId.isBlank()) {
                        return Result.failure(IllegalArgumentException("Invalid challenge invite code."))
                    }
                    val chSnap = db.collection("challenges").document(challengeId).get().await()
                    chSnap.toObject(Challenge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return Result.failure(IllegalArgumentException("Challenge no longer exists."))
                }
            }
            joinChallenge(challenge).getOrThrow()
            Result.success(challenge)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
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
            val cleanTitle = title.trim().take(120)
            docRef.set(
                mapOf(
                    "creatorId" to uid,
                    "creatorName" to profile.displayName.ifBlank { "Student" }.take(80),
                    "creatorRole" to creatorRole.name,
                    "title" to cleanTitle,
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
            runCatching {
                db.collection("challenge_invites").document(code).set(
                    mapOf(
                        "challengeId" to docRef.id,
                        "creatorId" to uid,
                        "title" to cleanTitle,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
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

    suspend fun logChallengeProgress(
        challenge: Challenge,
        currentMembership: ChallengeMembership,
        delta: Long,
        markComplete: Boolean = false
    ): Result<ChallengeMembership?> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/challenge_memberships/${challenge.id}"
        return try {
            val uid = requireUserId()
            val wasCompleted = currentMembership.status == "COMPLETED"
            val nextProgress = if (markComplete) {
                challenge.targetValue
            } else {
                (currentMembership.currentProgress + delta.coerceAtLeast(1L)).coerceAtMost(challenge.targetValue)
            }
            val nextStatus = if (markComplete || nextProgress >= challenge.targetValue) "COMPLETED" else "ACTIVE"
            val todayKey = Engine2TrackingRepository.todayDateKey()

            db.collection("users").document(uid)
                .collection("challenge_memberships").document(challenge.id)
                .update(
                    mapOf(
                        "currentProgress" to nextProgress,
                        "status" to nextStatus,
                        "lastContributedDateKey" to todayKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            val newlyCompleted = if (!wasCompleted && nextStatus == "COMPLETED") {
                currentMembership.copy(currentProgress = nextProgress, status = "COMPLETED")
            } else null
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

    suspend fun removeOrCancelFriendship(friendshipId: String): Result<Unit> {
        val path = "friendships/$friendshipId"
        return try {
            requireUserId()
            db.collection("friendships").document(friendshipId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- WHATSAPP-STYLE CHALLENGE GROUPS ---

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
        creatorName: String,
        name: String,
        description: String,
        friends: List<Pair<String, String>> = emptyList(),
        goalTitle: String = "",
        goalTarget: Long = 10L,
        goalUnit: String = "sessions"
    ): Result<String> {
        val path = "groups"
        return try {
            val uid = requireUserId()
            val code = UUID.randomUUID().toString().take(6).uppercase()
            val memberIds = (listOf(uid) + friends.map { it.first }).distinct().take(50)
            val memberNames = buildMap {
                put(uid, creatorName.ifBlank { "Leader" }.take(60))
                friends.forEach { (id, friendName) ->
                    put(id, friendName.ifBlank { "Friend" }.take(60))
                }
            }
            val docRef = db.collection("groups").document()
            val cleanName = name.trim().take(80)
            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(300),
                    "leaderId" to uid,
                    "memberIds" to memberIds,
                    "memberNames" to memberNames,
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
            runCatching {
                db.collection("group_invites").document(code).set(
                    mapOf(
                        "groupId" to docRef.id,
                        "groupName" to cleanName,
                        "leaderId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureGroupInviteIndexed(group: StudyGroup) {
        val code = group.inviteCode.trim().uppercase()
        if (code.length < 4 || group.id.isBlank()) return
        runCatching {
            val ref = db.collection("group_invites").document(code)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "groupId" to group.id,
                        "groupName" to group.name.ifBlank { "Study Group" }.take(80),
                        "leaderId" to group.leaderId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun joinGroupByInviteCode(rawCode: String, myName: String): Result<String> {
        val code = rawCode.trim().uppercase()
        val path = "group_invites/$code"
        return try {
            val uid = requireUserId()
            require(code.length >= 4) { "Enter a valid group invite code (4+ characters)." }
            val inviteSnap = db.collection("group_invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No group found for code $code. Ask a member to share the latest code."))
            }
            val groupId = inviteSnap.getString("groupId").orEmpty()
            val groupName = inviteSnap.getString("groupName").orEmpty().ifBlank { "Study Group" }
            if (groupId.isBlank()) {
                return Result.failure(IllegalArgumentException("Invalid group invite."))
            }
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = groupRef.get().await()
            val group = groupSnap.toObject(StudyGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("Study group no longer exists."))

            if (uid in group.memberIds) {
                return Result.success(group.name.ifBlank { groupName })
            }
            if (group.memberIds.size >= 50) {
                return Result.failure(IllegalStateException("This group is already full (50 members)."))
            }
            val nextMemberIds = (group.memberIds + uid).distinct()
            val nextMemberNames = group.memberNames.toMutableMap().apply {
                put(uid, myName.ifBlank { "Member" }.take(60))
            }
            groupRef.update(
                mapOf(
                    "memberIds" to nextMemberIds,
                    "memberNames" to nextMemberNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(group.name.ifBlank { groupName })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(group: StudyGroup): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            if (group.leaderId == uid) {
                return Result.failure(IllegalStateException("Group leaders cannot leave directly — delete the group instead."))
            }
            val nextMemberIds = group.memberIds.filterNot { it == uid }
            val nextMemberNames = group.memberNames.toMutableMap().apply { remove(uid) }
            db.collection("groups").document(group.id)
                .update(
                    mapOf(
                        "memberIds" to nextMemberIds,
                        "memberNames" to nextMemberNames,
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

    suspend fun deleteGroup(group: StudyGroup): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            requireUserId()
            db.collection("groups").document(group.id).delete().await()
            val code = group.inviteCode.trim().uppercase()
            if (code.length >= 4) {
                runCatching {
                    db.collection("group_invites").document(code).delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addFriendsToGroup(
        group: StudyGroup,
        friends: List<Pair<String, String>>
    ): Result<Unit> {
        if (friends.isEmpty()) return Result.success(Unit)
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            val nextMemberIds = (group.memberIds + friends.map { it.first }).distinct().take(50)
            val nextMemberNames = group.memberNames.toMutableMap().apply {
                friends.forEach { (id, name) ->
                    put(id, name.ifBlank { "Friend" }.take(60))
                }
            }
            db.collection("groups").document(group.id)
                .update(
                    mapOf(
                        "memberIds" to nextMemberIds,
                        "memberNames" to nextMemberNames,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            ensureGroupInviteIndexed(group)

            val existingChallenges = runCatching {
                db.collection("groups").document(group.id).collection("challenges")
                    .get().await()
            }.getOrNull()

            if (existingChallenges != null && !existingChallenges.isEmpty) {
                val batch = db.batch()
                existingChallenges.documents.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "memberIds" to nextMemberIds,
                            "memberNames" to nextMemberNames,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeGroupChallenges(groupId: String, userId: String): Flow<List<GroupChallenge>> = flow {
        val path = "groups/$groupId/challenges"
        db.collection("groups").document(groupId).collection("challenges")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                val items = snap.toObjects(GroupChallenge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                emit(items)
            }
    }

    suspend fun createGroupChallenge(
        group: StudyGroup,
        creatorName: String,
        title: String,
        description: String,
        targetValue: Long,
        unit: String
    ): Result<String> {
        val path = "groups/${group.id}/challenges"
        return try {
            val uid = requireUserId()
            require(title.trim().length >= 2) { "Challenge title must be at least 2 characters." }
            val mergedMembers = (group.memberIds + uid).distinct().take(50)
            val mergedNames = group.memberNames.toMutableMap().apply {
                put(uid, creatorName.ifBlank { "Member" }.take(60))
            }
            val docRef = db.collection("groups").document(group.id).collection("challenges").document()
            docRef.set(
                mapOf(
                    "groupId" to group.id,
                    "groupLeaderId" to group.leaderId,
                    "creatorId" to uid,
                    "creatorName" to creatorName.ifBlank { "Member" }.take(80),
                    "title" to title.trim().take(120),
                    "description" to description.trim().take(400),
                    "targetValue" to targetValue.coerceIn(1L, 100000L),
                    "unit" to unit.trim().ifBlank { "sessions" }.take(30),
                    "memberIds" to mergedMembers,
                    "progressByUser" to mapOf(uid to 0L),
                    "memberNames" to mergedNames,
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

    suspend fun logGroupChallengeProgress(
        groupId: String,
        challenge: GroupChallenge,
        memberName: String,
        delta: Long,
        markComplete: Boolean = false
    ): Result<Boolean> {
        val path = "groups/$groupId/challenges/${challenge.id}"
        return try {
            val uid = requireUserId()
            val prev = challenge.progressByUser[uid] ?: 0L
            val next = if (markComplete) {
                challenge.targetValue
            } else {
                (prev + delta.coerceAtLeast(1L)).coerceIn(0L, challenge.targetValue)
            }
            val updatedProgress = challenge.progressByUser.toMutableMap().apply {
                put(uid, next)
            }
            val updatedNames = challenge.memberNames.toMutableMap().apply {
                put(uid, memberName.ifBlank { "Member" }.take(60))
            }
            db.collection("groups").document(groupId)
                .collection("challenges").document(challenge.id)
                .update(
                    mapOf(
                        "progressByUser" to updatedProgress,
                        "memberNames" to updatedNames,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(prev < challenge.targetValue && next >= challenge.targetValue)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGroupChallenge(groupId: String, challengeId: String): Result<Unit> {
        val path = "groups/$groupId/challenges/$challengeId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId)
                .collection("challenges").document(challengeId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- VERIFIED COLLEGES (EMPTY UNTIL ADMIN VERIFIES) & COMPETITIONS ---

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
                emit(snap.toObjects(CollegeCommunity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    fun observeMyCampusRequests(userId: String): Flow<List<CampusVerificationRequest>> = flow {
        val path = "campus_requests"
        db.collection("campus_requests")
            .whereEqualTo("requesterId", userId)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(CampusVerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    suspend fun submitCampusVerificationRequest(
        requesterName: String,
        collegeName: String,
        city: String,
        departments: List<String>,
        hostels: List<String>,
        reason: String
    ): Result<String> {
        val path = "campus_requests"
        return try {
            val uid = requireUserId()
            require(collegeName.trim().length >= 2) { "College name must be at least 2 characters." }
            require(city.trim().length >= 2) { "City must be at least 2 characters." }
            require(reason.trim().length >= 5) { "Please provide a brief verification note (5+ chars)." }
            val docRef = db.collection("campus_requests").document()
            docRef.set(
                mapOf(
                    "requesterId" to uid,
                    "requesterName" to requesterName.ifBlank { "Student" }.take(80),
                    "collegeName" to collegeName.trim().take(120),
                    "city" to city.trim().take(80),
                    "departments" to departments.map { it.trim() }.filter { it.isNotBlank() }.take(30),
                    "hostels" to hostels.map { it.trim() }.filter { it.isNotBlank() }.take(30),
                    "reason" to reason.trim().take(500),
                    "status" to "PENDING",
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

    suspend fun joinVerifiedCollege(profile: UserProfile, college: CollegeCommunity): Result<Unit> {
        val path = "colleges/${college.id}"
        return try {
            val uid = requireUserId()
            if (profile.verifiedCollegeId == college.id) return Result.success(Unit)
            val prevCollegeId = profile.verifiedCollegeId
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "verifiedCollegeId" to college.id,
                        "collegeName" to college.name.take(80),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (prevCollegeId.isNotBlank()) {
                runCatching {
                    val prevRef = db.collection("colleges").document(prevCollegeId)
                    val prevSnap = prevRef.get().await()
                    val prevCount = prevSnap.getLong("memberCount") ?: 0L
                    if (prevSnap.exists() && prevCount > 0L) {
                        prevRef.update(
                            mapOf(
                                "memberCount" to FieldValue.increment(-1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            db.collection("colleges").document(college.id)
                .update(
                    mapOf(
                        "memberCount" to FieldValue.increment(1L),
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

    suspend fun leaveVerifiedCollege(profile: UserProfile): Result<Unit> {
        val prevCollegeId = profile.verifiedCollegeId
        val path = "colleges/$prevCollegeId"
        return try {
            val uid = requireUserId()
            if (prevCollegeId.isBlank()) return Result.success(Unit)
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "verifiedCollegeId" to "",
                        "collegeName" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            runCatching {
                val prevRef = db.collection("colleges").document(prevCollegeId)
                val prevSnap = prevRef.get().await()
                val prevCount = prevSnap.getLong("memberCount") ?: 0L
                if (prevSnap.exists() && prevCount > 0L) {
                    prevRef.update(
                        mapOf(
                            "memberCount" to FieldValue.increment(-1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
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

    suspend fun leaveCompetition(competitionId: String): Result<Unit> {
        val path = "competitions/$competitionId"
        return try {
            val uid = requireUserId()
            db.collection("competitions").document(competitionId)
                .update(
                    mapOf(
                        "participantUids" to FieldValue.arrayRemove(uid),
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

    suspend fun updateCompetitionStatus(
        competitionId: String,
        nextStatus: String,
        winnerName: String? = null
    ): Result<Unit> {
        val path = "competitions/$competitionId"
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "status" to nextStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!winnerName.isNullOrBlank()) {
                payload["winnerName"] = winnerName.trim().take(80)
            }
            db.collection("competitions").document(competitionId)
                .update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCompetition(competitionId: String): Result<Unit> {
        val path = "competitions/$competitionId"
        return try {
            requireUserId()
            db.collection("competitions").document(competitionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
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

    // --- ADMIN PLATFORM CHALLENGE & CAMPUS CONTROLS ---

    private fun starterChallengeObjects(): List<Challenge> = PlatformCatalogs.starterChallenges.map { spec ->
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

    suspend fun loadAllChallengesForAdmin(): Result<List<Challenge>> {
        val path = "challenges"
        return try {
            requireUserId()
            val snap = db.collection("challenges").limit(100).get().await()
            val remote = snap.toObjects(Challenge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val combined = remote + starterChallengeObjects().filter { s -> remote.none { it.id == s.id } }
            Result.success(combined.sortedByDescending { it.creatorRole == ChallengeCreatorRole.PLATFORM.name })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun adminCreatePlatformChallenge(
        title: String,
        description: String,
        category: String,
        targetValue: Long,
        unit: String,
        durationDays: Long,
        xpReward: Long,
        coinReward: Long,
        rulesSummary: String,
        officialCollege: Boolean
    ): Result<String> {
        val path = "challenges"
        return try {
            val uid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            val code = UUID.randomUUID().toString().take(6).uppercase()
            val docRef = db.collection("challenges").document()
            docRef.set(
                mapOf(
                    "creatorId" to uid,
                    "creatorName" to "HabitQuest Official",
                    "creatorRole" to ChallengeCreatorRole.PLATFORM.name,
                    "title" to title.trim().take(120),
                    "description" to description.trim().take(600),
                    "category" to category.ifBlank { "Study" }.take(40),
                    "targetValue" to targetValue.coerceIn(1L, 100000L),
                    "unit" to unit.trim().ifBlank { "sessions" }.take(30),
                    "durationDays" to durationDays.coerceIn(1L, 365L),
                    "visibility" to "PUBLIC",
                    "verificationMode" to VerificationMode.SELF.name,
                    "rulesSummary" to rulesSummary.trim().ifBlank { "Verified daily check-in." }.take(400),
                    "inviteCode" to code,
                    "participantLimit" to 10000L,
                    "participantCount" to 1L,
                    "xpReward" to xpReward.coerceIn(10L, 1000L),
                    "coinReward" to coinReward.coerceIn(0L, 500L),
                    "officialCollege" to officialCollege,
                    "moderationStatus" to "APPROVED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to uid,
                    "actorEmail" to adminEmail,
                    "action" to "CREATE_PLATFORM_CHALLENGE",
                    "targetType" to "CHALLENGE",
                    "targetId" to docRef.id,
                    "details" to "Published Platform Challenge: ${title.trim().take(80)}",
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun adminSetChallengePlatformStatus(challenge: Challenge, makePlatform: Boolean): Result<Unit> {
        val path = "challenges/${challenge.id}"
        return try {
            val uid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            val docRef = db.collection("challenges").document(challenge.id)
            val snap = docRef.get().await()
            val nextRole = if (makePlatform) ChallengeCreatorRole.PLATFORM.name else ChallengeCreatorRole.STUDENT.name
            val nextCreatorName = if (makePlatform) "HabitQuest Official" else challenge.creatorName.ifBlank { "Community Member" }

            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "creatorRole" to nextRole,
                        "creatorName" to nextCreatorName.take(80),
                        "moderationStatus" to "APPROVED",
                        "visibility" to "PUBLIC",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "creatorId" to uid,
                        "creatorName" to nextCreatorName.take(80),
                        "creatorRole" to nextRole,
                        "title" to challenge.title.take(120),
                        "description" to challenge.description.take(600),
                        "category" to challenge.category.take(40),
                        "targetValue" to challenge.targetValue.coerceIn(1L, 100000L),
                        "unit" to challenge.unit.take(30),
                        "durationDays" to challenge.durationDays.coerceIn(1L, 365L),
                        "visibility" to "PUBLIC",
                        "verificationMode" to challenge.verificationMode,
                        "rulesSummary" to challenge.rulesSummary.ifBlank { "Daily progress logged." }.take(400),
                        "inviteCode" to challenge.inviteCode.ifBlank { challenge.id.uppercase().take(12) },
                        "participantLimit" to challenge.participantLimit.coerceIn(1L, 100000L),
                        "participantCount" to challenge.participantCount.coerceIn(0L, 100000L),
                        "xpReward" to challenge.xpReward.coerceIn(10L, 1000L),
                        "coinReward" to challenge.coinReward.coerceIn(0L, 500L),
                        "officialCollege" to challenge.officialCollege,
                        "moderationStatus" to "APPROVED",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to uid,
                    "actorEmail" to adminEmail,
                    "action" to if (makePlatform) "PROMOTE_PLATFORM_CHALLENGE" else "DEMOTE_PLATFORM_CHALLENGE",
                    "targetType" to "CHALLENGE",
                    "targetId" to challenge.id,
                    "details" to "${if (makePlatform) "Promoted" else "Set standard"}: ${challenge.title}",
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun adminUpdateChallengeModeration(
        challenge: Challenge,
        moderationStatus: String,
        visibility: String
    ): Result<Unit> {
        val path = "challenges/${challenge.id}"
        return try {
            val uid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            val docRef = db.collection("challenges").document(challenge.id)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "moderationStatus" to moderationStatus,
                        "visibility" to visibility,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "creatorId" to uid,
                        "creatorName" to challenge.creatorName.ifBlank { "HabitQuest Official" }.take(80),
                        "creatorRole" to challenge.creatorRole,
                        "title" to challenge.title.take(120),
                        "description" to challenge.description.take(600),
                        "category" to challenge.category.take(40),
                        "targetValue" to challenge.targetValue.coerceIn(1L, 100000L),
                        "unit" to challenge.unit.take(30),
                        "durationDays" to challenge.durationDays.coerceIn(1L, 365L),
                        "visibility" to visibility,
                        "verificationMode" to challenge.verificationMode,
                        "rulesSummary" to challenge.rulesSummary.ifBlank { "Daily progress logged." }.take(400),
                        "inviteCode" to challenge.inviteCode.ifBlank { challenge.id.uppercase().take(12) },
                        "participantLimit" to challenge.participantLimit.coerceIn(1L, 100000L),
                        "participantCount" to challenge.participantCount.coerceIn(0L, 100000L),
                        "xpReward" to challenge.xpReward.coerceIn(10L, 1000L),
                        "coinReward" to challenge.coinReward.coerceIn(0L, 500L),
                        "officialCollege" to challenge.officialCollege,
                        "moderationStatus" to moderationStatus,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to uid,
                    "actorEmail" to adminEmail,
                    "action" to "CHALLENGE_$moderationStatus",
                    "targetType" to "CHALLENGE",
                    "targetId" to challenge.id,
                    "details" to "Set \"${challenge.title}\" to $moderationStatus ($visibility)",
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun adminCreateVerifiedCollege(
        name: String,
        city: String,
        departments: List<String>,
        hostels: List<String>
    ): Result<String> {
        val path = "colleges"
        return try {
            val uid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            val docRef = db.collection("colleges").document()
            docRef.set(
                mapOf(
                    "name" to name.trim().take(120),
                    "city" to city.trim().take(80),
                    "verified" to true,
                    "memberCount" to 1L,
                    "departments" to departments.filter { it.isNotBlank() }.take(30),
                    "hostels" to hostels.filter { it.isNotBlank() }.take(30),
                    "organiserUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to uid,
                    "actorEmail" to adminEmail,
                    "action" to "CREATE_COLLEGE",
                    "targetType" to "COLLEGE",
                    "targetId" to docRef.id,
                    "details" to "Added verified campus: ${name.trim()} (${city.trim()})",
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun loadCampusRequestsForAdmin(): Result<List<CampusVerificationRequest>> {
        val path = "campus_requests"
        return try {
            requireUserId()
            val snap = db.collection("campus_requests").limit(50).get().await()
            Result.success(snap.toObjects(CampusVerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun loadVerifiedCollegesForAdmin(): Result<List<CollegeCommunity>> {
        val path = "colleges"
        return try {
            requireUserId()
            val snap = db.collection("colleges").limit(50).get().await()
            Result.success(snap.toObjects(CollegeCommunity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun adminReviewCampusRequest(req: CampusVerificationRequest, approve: Boolean): Result<Unit> {
        val path = "campus_requests/${req.id}"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            val nextStatus = if (approve) "APPROVED" else "REJECTED"
            db.collection("campus_requests").document(req.id)
                .update(
                    mapOf(
                        "status" to nextStatus,
                        "reviewedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            var createdCollegeId = ""
            if (approve) {
                val collegeRef = db.collection("colleges").document()
                createdCollegeId = collegeRef.id
                collegeRef.set(
                    mapOf(
                        "name" to req.collegeName.trim().take(120),
                        "city" to req.city.trim().take(80),
                        "verified" to true,
                        "memberCount" to 1L,
                        "departments" to req.departments.filter { it.isNotBlank() }.take(30),
                        "hostels" to req.hostels.filter { it.isNotBlank() }.take(30),
                        "organiserUids" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                runCatching {
                    db.collection("users").document(req.requesterId)
                        .update(
                            mapOf(
                                "verifiedCollegeId" to createdCollegeId,
                                "collegeName" to req.collegeName.trim().take(80),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }

            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to adminUid,
                    "actorEmail" to adminEmail,
                    "action" to "CAMPUS_VERIFICATION_$nextStatus",
                    "targetType" to "CAMPUS_REQUEST",
                    "targetId" to (createdCollegeId.ifBlank { req.id }),
                    "details" to "${if (approve) "Verified & published" else "Rejected"} campus: ${req.collegeName} (${req.city})",
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun adminDeleteVerifiedCollege(collegeId: String, collegeName: String): Result<Unit> {
        val path = "colleges/$collegeId"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            db.collection("colleges").document(collegeId).delete().await()
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to adminUid,
                    "actorEmail" to adminEmail,
                    "action" to "REMOVE_COLLEGE",
                    "targetType" to "COLLEGE",
                    "targetId" to collegeId,
                    "details" to "Removed campus: $collegeName",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
