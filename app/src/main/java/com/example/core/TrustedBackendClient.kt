package com.example.core

import com.google.firebase.Firebase
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class BackendXpAwardResponse(
    val awarded: Boolean,
    val xpAdded: Long,
    val coinsAdded: Long,
    val newLevel: Long,
    val reason: String
)

data class BackendChallengeProgressResponse(
    val currentProgress: Long,
    val targetValue: Long,
    val status: String,
    val newlyCompleted: Boolean
)

/**
 * Abstraction for privileged operations enforced exclusively by deployed
 * Firebase Cloud Functions (no direct client-side Firestore mutations of
 * XP, coins, redemptions, challenge completions, or admin roles).
 */
interface TrustedBackendClient {
    suspend fun awardActivityXp(sourceType: String, sourceId: String): Result<BackendXpAwardResponse>
    suspend fun redeemReward(rewardId: String): Result<Long>
    suspend fun recordChallengeProgress(
        challengeId: String,
        delta: Long,
        dateKey: String,
        evidenceNote: String = ""
    ): Result<BackendChallengeProgressResponse>
    suspend fun setCollegeMembership(collegeId: String?): Result<String>
    suspend fun setUserRole(targetUid: String, role: String, collegeAdminId: String = ""): Result<Unit>
    suspend fun reviewOrganiserRequest(requestId: String, approve: Boolean): Result<String>
}

class FirebaseTrustedBackendClient(
    private val functionsProvider: () -> FirebaseFunctions = { Firebase.functions }
) : TrustedBackendClient {

    private fun mapError(e: Exception, fallback: String): Exception {
        if (e is FirebaseFunctionsException &&
            (e.code == FirebaseFunctionsException.Code.NOT_FOUND ||
                e.code == FirebaseFunctionsException.Code.UNAVAILABLE ||
                e.code == FirebaseFunctionsException.Code.UNIMPLEMENTED)
        ) {
            return IllegalStateException(
                "Trusted backend function is not deployed yet. Deploy Cloud Functions from /functions/ to enable this action."
            )
        }
        return IllegalStateException(e.localizedMessage ?: fallback)
    }

    override suspend fun awardActivityXp(
        sourceType: String,
        sourceId: String
    ): Result<BackendXpAwardResponse> = try {
        val data = hashMapOf(
            "sourceType" to sourceType,
            "sourceId" to sourceId
        )
        val result = functionsProvider()
            .getHttpsCallable("awardActivityXp")
            .call(data)
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()
        Result.success(
            BackendXpAwardResponse(
                awarded = map["awarded"] as? Boolean ?: false,
                xpAdded = (map["xpAdded"] as? Number)?.toLong() ?: 0L,
                coinsAdded = (map["coinsAdded"] as? Number)?.toLong() ?: 0L,
                newLevel = (map["newLevel"] as? Number)?.toLong() ?: 1L,
                reason = map["reason"] as? String ?: ""
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapError(e, "Could not verify XP award with backend."))
    }

    override suspend fun redeemReward(rewardId: String): Result<Long> = try {
        val result = functionsProvider()
            .getHttpsCallable("redeemReward")
            .call(hashMapOf("rewardId" to rewardId))
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()
        Result.success((map["coinsRemaining"] as? Number)?.toLong() ?: 0L)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapError(e, "Could not redeem reward with backend."))
    }

    override suspend fun recordChallengeProgress(
        challengeId: String,
        delta: Long,
        dateKey: String,
        evidenceNote: String
    ): Result<BackendChallengeProgressResponse> = try {
        val payload = hashMapOf<String, Any>(
            "challengeId" to challengeId,
            "delta" to delta,
            "dateKey" to dateKey
        )
        if (evidenceNote.isNotBlank()) {
            payload["evidenceNote"] = evidenceNote.trim().take(400)
        }
        val result = functionsProvider()
            .getHttpsCallable("recordChallengeProgress")
            .call(payload)
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()
        Result.success(
            BackendChallengeProgressResponse(
                currentProgress = (map["currentProgress"] as? Number)?.toLong() ?: 0L,
                targetValue = (map["targetValue"] as? Number)?.toLong() ?: 1L,
                status = map["status"] as? String ?: "ACTIVE",
                newlyCompleted = map["newlyCompleted"] as? Boolean ?: false
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapError(e, "Could not verify challenge progress with backend."))
    }

    override suspend fun setCollegeMembership(collegeId: String?): Result<String> = try {
        val payload = hashMapOf<String, Any?>(
            "collegeId" to collegeId?.trim()?.ifBlank { null }
        )
        val result = functionsProvider()
            .getHttpsCallable("setCollegeMembership")
            .call(payload)
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()
        Result.success(map["verifiedCollegeId"] as? String ?: "")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapError(e, "Could not update college membership."))
    }

    override suspend fun setUserRole(
        targetUid: String,
        role: String,
        collegeAdminId: String
    ): Result<Unit> = try {
        val payload = hashMapOf<String, Any>(
            "targetUid" to targetUid,
            "role" to role,
            "collegeAdminId" to collegeAdminId
        )
        functionsProvider()
            .getHttpsCallable("setUserRole")
            .call(payload)
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapError(e, "Could not update user role."))
    }

    override suspend fun reviewOrganiserRequest(
        requestId: String,
        approve: Boolean
    ): Result<String> = try {
        val result = functionsProvider()
            .getHttpsCallable("reviewOrganiserRequest")
            .call(hashMapOf("requestId" to requestId, "approve" to approve))
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?> ?: emptyMap()
        Result.success(map["status"] as? String ?: if (approve) "APPROVED" else "REJECTED")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapError(e, "Could not review organiser request."))
    }
}
