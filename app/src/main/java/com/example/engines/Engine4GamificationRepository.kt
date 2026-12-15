package com.example.engines

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.AuditLog
import com.example.domain.model.ModerationReport
import com.example.domain.model.NotificationItem
import com.example.domain.model.OrganiserRequest
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.RewardRedemption
import com.example.domain.model.UserProfile
import com.example.domain.model.VirtualRewardItem
import com.example.domain.model.VisibilityScope
import com.example.domain.model.XpLedgerEntry
import com.example.domain.model.XpSourceType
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

data class XpAwardResult(
    val awarded: Boolean,
    val xpAdded: Long,
    val coinsAdded: Long,
    val newLevel: Long,
    val reason: String
)

class Engine4GamificationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    fun observeXpLedger(userId: String): Flow<List<XpLedgerEntry>> = flow {
        val path = "users/$userId/xp_ledger"
        db.collection("users").document(userId).collection("xp_ledger")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(XpLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    fun observeRedemptions(userId: String): Flow<List<RewardRedemption>> = flow {
        val path = "users/$userId/redemptions"
        db.collection("users").document(userId).collection("redemptions")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(RewardRedemption::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    fun observeNotifications(userId: String): Flow<List<NotificationItem>> = flow {
        val path = "users/$userId/notifications"
        db.collection("users").document(userId).collection("notifications")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    fun observePublicLeaderboard(): Flow<List<UserProfile>> = flow {
        val path = "users"
        db.collection("users")
            .whereEqualTo("profileVisibility", VisibilityScope.PUBLIC.name)
            .limit(50)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                val ranked = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.leaderboardOptIn }
                    .sortedByDescending { it.xp }
                emit(ranked)
            }
    }

    /**
     * Rules 4 & 13 + GAM-17 & GAM-18:
     * Deterministic ledger doc ID `{sourceType}_{sourceId}` guarantees an activity awards XP ONLY ONCE,
     * even if it contributes to multiple challenges or syncs from offline cache.
     */
    suspend fun awardXpOnce(
        currentProfile: UserProfile,
        sourceType: XpSourceType,
        sourceId: String,
        description: String,
        requestedXp: Long,
        requestedCoins: Long,
        todayEarnedXp: Long
    ): Result<XpAwardResult> {
        val sanitizedSourceId = sourceId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val entryId = "${sourceType.name}_$sanitizedSourceId".take(120)
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/xp_ledger/$entryId"
        return try {
            val uid = requireUserId()
            val ledgerRef = db.collection("users").document(uid)
                .collection("xp_ledger").document(entryId)
            val existing = ledgerRef.get().await()
            if (existing.exists()) {
                return Result.success(
                    XpAwardResult(
                        awarded = false,
                        xpAdded = 0L,
                        coinsAdded = 0L,
                        newLevel = currentProfile.level,
                        reason = "Already rewarded for this activity (duplicate XP prevented)."
                    )
                )
            }

            val remainingCap = (PlatformCatalogs.DAILY_XP_CAP - todayEarnedXp).coerceAtLeast(0L)
            val xpToAward = requestedXp.coerceAtMost(remainingCap).coerceIn(0L, 500L)
            val coinsToAward = if (xpToAward > 0L) requestedCoins.coerceIn(0L, 500L) else 0L

            if (xpToAward == 0L && coinsToAward == 0L) {
                return Result.success(
                    XpAwardResult(
                        awarded = false,
                        xpAdded = 0L,
                        coinsAdded = 0L,
                        newLevel = currentProfile.level,
                        reason = "Daily XP cap (${PlatformCatalogs.DAILY_XP_CAP} XP) reached for today."
                    )
                )
            }

            ledgerRef.set(
                mapOf(
                    "userId" to uid,
                    "sourceType" to sourceType.name,
                    "sourceId" to sanitizedSourceId.take(160),
                    "description" to description.take(200),
                    "xpDelta" to xpToAward,
                    "coinDelta" to coinsToAward,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val userRef = db.collection("users").document(uid)
            val freshSnap = runCatching { userRef.get().await() }.getOrNull()
            val baseXp = (freshSnap?.getLong("xp") ?: currentProfile.xp).coerceAtLeast(currentProfile.xp)
            val baseLevel = (freshSnap?.getLong("level") ?: currentProfile.level).coerceAtLeast(currentProfile.level)
            val baseCoins = (freshSnap?.getLong("coins") ?: currentProfile.coins).coerceAtLeast(currentProfile.coins)

            val newXp = baseXp + xpToAward
            val newLevel = PlatformCatalogs.levelForXp(newXp)
            val newCoins = baseCoins + coinsToAward

            userRef.update(
                mapOf(
                    "xp" to newXp,
                    "level" to newLevel,
                    "coins" to newCoins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (newLevel > baseLevel) {
                addNotification(
                    title = "Level Up! Level $newLevel",
                    body = "You reached Level $newLevel with $newXp XP.",
                    type = "ACHIEVEMENT"
                )
            }

            Result.success(
                XpAwardResult(
                    awarded = true,
                    xpAdded = xpToAward,
                    coinsAdded = coinsToAward,
                    newLevel = newLevel,
                    reason = "+$xpToAward XP & +$coinsToAward Coins earned!"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun redeemVirtualReward(
        profile: UserProfile,
        reward: VirtualRewardItem
    ): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/redemptions"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val freshSnap = runCatching { userRef.get().await() }.getOrNull()
            val baseCoins = freshSnap?.getLong("coins") ?: profile.coins
            val remoteUnlocked = (freshSnap?.get("unlockedItems") as? List<*>)
                ?.filterIsInstance<String>()
                ?: profile.unlockedItems
            require(baseCoins >= reward.coinCost) { "Not enough virtual coins (${reward.coinCost} needed)." }
            require(!remoteUnlocked.contains(reward.id)) { "Item already unlocked." }

            val redemptionRef = userRef.collection("redemptions").document(reward.id)
            redemptionRef.set(
                mapOf(
                    "userId" to uid,
                    "rewardId" to reward.id,
                    "rewardTitle" to reward.title,
                    "coinCost" to reward.coinCost,
                    "fulfilmentStatus" to "CLAIMED",
                    "virtualOnly" to reward.virtualOnly,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val updatedUnlocked = (remoteUnlocked + reward.id).distinct().take(50)
            userRef.update(
                mapOf(
                    "coins" to (baseCoins - reward.coinCost).coerceAtLeast(0L),
                    "unlockedItems" to updatedUnlocked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addNotification(title: String, body: String, type: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/notifications"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("notifications").document().set(
                mapOf(
                    "userId" to uid,
                    "title" to title.take(120),
                    "body" to body.take(300),
                    "type" to type.take(40),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/notifications/$notifId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("notifications").document(notifId)
                .update("read", true)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ADMIN MODERATION & AUDIT LOGS (ADM-01..13) ---

    suspend fun loadAdminQueue(): Result<Pair<List<OrganiserRequest>, List<ModerationReport>>> {
        return try {
            requireUserId()
            val reqs = db.collection("organiser_requests").limit(30).get().await()
                .toObjects(OrganiserRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val reports = db.collection("reports").limit(30).get().await()
                .toObjects(ModerationReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(reqs to reports)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "organiser_requests|reports")
            Result.failure(e)
        }
    }

    suspend fun approveOrganiserRequest(req: OrganiserRequest, approve: Boolean): Result<Unit> {
        val path = "organiser_requests/${req.id}"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            val status = if (approve) "APPROVED" else "REJECTED"
            db.collection("organiser_requests").document(req.id)
                .update(
                    mapOf(
                        "status" to status,
                        "reviewedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (approve) {
                db.collection("users").document(req.userId)
                    .update(
                        mapOf(
                            "role" to "ORGANISER",
                            "verifiedCollegeId" to req.collegeId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to adminUid,
                    "actorEmail" to adminEmail,
                    "action" to "ORGANISER_$status",
                    "targetType" to "ORGANISER_REQUEST",
                    "targetId" to req.id,
                    "details" to "Set ${req.userName} for ${req.collegeName} to $status",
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

    suspend fun resolveReport(report: ModerationReport, status: String, note: String): Result<Unit> {
        val path = "reports/${report.id}"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            db.collection("reports").document(report.id)
                .update(
                    mapOf(
                        "status" to status,
                        "adminNote" to note.take(400),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to adminUid,
                    "actorEmail" to adminEmail,
                    "action" to "REPORT_$status",
                    "targetType" to "REPORT",
                    "targetId" to report.id,
                    "details" to "Marked report ${report.reason} as $status",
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

    suspend fun loadAuditLogs(): Result<List<AuditLog>> = try {
        requireUserId()
        val snap = db.collection("audit_logs").limit(40).get().await()
        Result.success(
            snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "audit_logs")
        Result.failure(e)
    }

    suspend fun adminUpdateUserRole(targetUser: UserProfile, newRole: String): Result<Unit> {
        val path = "users/${targetUser.userId}"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: "admin"
            db.collection("users").document(targetUser.userId)
                .update(
                    mapOf(
                        "role" to newRole,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to adminUid,
                    "actorEmail" to adminEmail,
                    "action" to "USER_ROLE_$newRole",
                    "targetType" to "USER",
                    "targetId" to targetUser.userId,
                    "details" to "Updated @${targetUser.username} role to $newRole",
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
}
