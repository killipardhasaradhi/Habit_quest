package com.example.engines

import com.example.core.FirebaseTrustedBackendClient
import com.example.core.OperationType
import com.example.core.TrustedBackendClient
import com.example.core.handleFirestoreError
import com.example.domain.model.AuditLog
import com.example.domain.model.LeaderboardEntry
import com.example.domain.model.ModerationReport
import com.example.domain.model.NotificationItem
import com.example.domain.model.OrganiserRequest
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
    private val auth: FirebaseAuth = Firebase.auth,
    private val trustedBackend: TrustedBackendClient = FirebaseTrustedBackendClient()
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

    /**
     * Reads strictly from the server-written non-PII `/leaderboards` projection
     * so private academic details, goals, and habit history are never exposed.
     */
    fun observePublicLeaderboard(): Flow<List<UserProfile>> = flow {
        val path = "leaderboards"
        db.collection("leaderboards")
            .whereEqualTo("profileVisibility", VisibilityScope.PUBLIC.name)
            .whereEqualTo("leaderboardOptIn", true)
            .limit(50)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                val ranked = snap.toObjects(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.xp }
                    .map { entry ->
                        UserProfile(
                            id = entry.id.ifBlank { entry.userId },
                            userId = entry.userId,
                            displayName = entry.displayName,
                            username = entry.username,
                            avatarColorHex = entry.avatarColorHex,
                            avatarIcon = entry.avatarIcon,
                            profileVisibility = entry.profileVisibility,
                            leaderboardOptIn = entry.leaderboardOptIn,
                            xp = entry.xp,
                            level = entry.level
                        )
                    }
                emit(ranked)
            }
    }

    /**
     * Delegates XP & coin awards exclusively to the trusted `awardActivityXp` Cloud Function.
     * Client-supplied `requestedXp`, `requestedCoins`, `description`, and `todayEarnedXp` are
     * intentionally ignored; the server computes authoritative rewards transactionally.
     */
    @Suppress("UNUSED_PARAMETER")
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
        return try {
            requireUserId()
            val response = trustedBackend.awardActivityXp(
                sourceType = sourceType.name,
                sourceId = sanitizedSourceId
            ).getOrThrow()
            if (response.awarded && response.newLevel > currentProfile.level) {
                addNotification(
                    title = "Level Up! Level ${response.newLevel}",
                    body = "You reached Level ${response.newLevel}.",
                    type = "ACHIEVEMENT"
                )
            }
            Result.success(
                XpAwardResult(
                    awarded = response.awarded,
                    xpAdded = response.xpAdded,
                    coinsAdded = response.coinsAdded,
                    newLevel = response.newLevel,
                    reason = response.reason
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Delegates virtual reward redemption exclusively to the trusted `redeemReward` Cloud Function.
     * Never trusts client-submitted coin costs or mutates coin balances directly.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun redeemVirtualReward(
        profile: UserProfile,
        reward: VirtualRewardItem
    ): Result<Unit> = try {
        requireUserId()
        trustedBackend.redeemReward(reward.id).getOrThrow()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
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

    suspend fun approveOrganiserRequest(req: OrganiserRequest, approve: Boolean): Result<Unit> = try {
        requireUserId()
        trustedBackend.reviewOrganiserRequest(req.id, approve).getOrThrow()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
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

    suspend fun adminUpdateUserRole(targetUser: UserProfile, newRole: String): Result<Unit> = try {
        requireUserId()
        trustedBackend.setUserRole(
            targetUid = targetUser.userId,
            role = newRole,
            collegeAdminId = targetUser.verifiedCollegeId
        ).getOrThrow()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
