package com.example.engines

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.OrganiserRequest
import com.example.domain.model.PrivateAccountSettings
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VisibilityScope
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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
import org.json.JSONArray
import org.json.JSONObject

class Engine1IdentityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId"
        db.collection("users").document(userId)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(fsError ?: error, OperationType.GET, path)
                }
                throw error
            }
            .collect { snap ->
                emit(
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                )
            }
    }

    fun observePrivateSettings(userId: String): Flow<PrivateAccountSettings?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/private/account"
        db.collection("users").document(userId).collection("private").document("account")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(fsError ?: error, OperationType.GET, path)
                }
                throw error
            }
            .collect { snap ->
                emit(
                    if (snap.exists()) {
                        snap.toObject(PrivateAccountSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                )
            }
    }

    suspend fun ensureAccountInitialized(firebaseUser: FirebaseUser): Result<Unit> {
        val uid = firebaseUser.uid
        val profilePath = "users/$uid"
        return try {
            val profileRef = db.collection("users").document(uid)
            val snap = profileRef.get().await()
            if (!snap.exists()) {
                val rawName = firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Student"
                val baseUsername = rawName.lowercase()
                    .replace(Regex("[^a-z0-9]"), "_")
                    .trim('_')
                    .ifBlank { "student" }
                    .take(18) + "_" + uid.take(4).lowercase()

                val profileMap = mapOf(
                    "userId" to uid,
                    "displayName" to rawName.take(60),
                    "username" to baseUsername.take(30),
                    "bio" to "Building daily consistency on HabitQuest",
                    "avatarColorHex" to "#0D9488",
                    "avatarIcon" to "shield",
                    "collegeName" to "",
                    "department" to "",
                    "hostel" to "",
                    "academicYear" to "",
                    "goals" to listOf("Study", "Reading", "Fitness"),
                    "profileVisibility" to VisibilityScope.PUBLIC.name,
                    "leaderboardOptIn" to true,
                    "xp" to 0L,
                    "level" to 1L,
                    "coins" to 0L,
                    "unlockedItems" to emptyList<String>(),
                    "role" to UserRole.STUDENT.name,
                    "verifiedCollegeId" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                profileRef.set(profileMap).await()
            }

            val privateRef = profileRef.collection("private").document("account")
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                val privateMap = mapOf(
                    "userId" to uid,
                    "email" to (firebaseUser.email ?: ""),
                    "aiRecommendationsEnabled" to true,
                    "aiShareHabits" to true,
                    "aiShareStats" to true,
                    "habitRemindersEnabled" to true,
                    "taskRemindersEnabled" to true,
                    "socialNotificationsEnabled" to true,
                    "quietHoursStart" to 23L,
                    "quietHoursEnd" to 7L,
                    "deactivated" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                privateRef.set(privateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profilePath)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        collegeName: String,
        department: String,
        hostel: String,
        academicYear: String,
        goals: List<String>,
        visibility: VisibilityScope,
        leaderboardOptIn: Boolean,
        avatarColorHex: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val currentUid = requireUserId()
            val cleanUsername = username.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_")
            require(cleanUsername.length in 3..30) { "Username must be 3-30 letters, numbers, or underscores." }
            require(displayName.trim().length in 1..60) { "Display name must be 1-60 characters." }

            db.collection("users").document(currentUid).update(
                mapOf(
                    "displayName" to displayName.trim().take(60),
                    "username" to cleanUsername,
                    "bio" to bio.trim().take(200),
                    "collegeName" to collegeName.trim().take(80),
                    "department" to department.trim().take(60),
                    "hostel" to hostel.trim().take(60),
                    "academicYear" to academicYear.trim().take(30),
                    "goals" to goals.take(10),
                    "profileVisibility" to visibility.name,
                    "leaderboardOptIn" to leaderboardOptIn,
                    "avatarColorHex" to avatarColorHex.take(20),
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

    suspend fun updatePrivateSettings(
        aiEnabled: Boolean,
        aiShareHabits: Boolean,
        aiShareStats: Boolean,
        habitReminders: Boolean,
        taskReminders: Boolean,
        socialNotifs: Boolean,
        quietStart: Long,
        quietEnd: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/private/account"
        return try {
            val currentUid = requireUserId()
            db.collection("users").document(currentUid)
                .collection("private").document("account")
                .update(
                    mapOf(
                        "aiRecommendationsEnabled" to aiEnabled,
                        "aiShareHabits" to aiShareHabits,
                        "aiShareStats" to aiShareStats,
                        "habitRemindersEnabled" to habitReminders,
                        "taskRemindersEnabled" to taskReminders,
                        "socialNotificationsEnabled" to socialNotifs,
                        "quietHoursStart" to quietStart.coerceIn(0L, 23L),
                        "quietHoursEnd" to quietEnd.coerceIn(0L, 23L),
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

    suspend fun setDeactivated(deactivated: Boolean): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/private/account"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("private").document("account")
                .update(
                    mapOf(
                        "deactivated" to deactivated,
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

    suspend fun searchPublicStudents(query: String): Result<List<UserProfile>> {
        val path = "users"
        return try {
            val uid = requireUserId()
            val snap = db.collection("users")
                .whereEqualTo("profileVisibility", VisibilityScope.PUBLIC.name)
                .limit(50)
                .get()
                .await()
            val q = query.trim().lowercase()
            val results = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.userId != uid }
                .filter {
                    q.isBlank() ||
                        it.username.lowercase().contains(q) ||
                        it.displayName.lowercase().contains(q) ||
                        it.collegeName.lowercase().contains(q)
                }
            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun submitOrganiserRequest(
        userName: String,
        collegeId: String,
        collegeName: String,
        reason: String
    ): Result<Unit> {
        val path = "organiser_requests"
        return try {
            val uid = requireUserId()
            require(reason.trim().length >= 5) { "Please provide a brief reason (5+ characters)." }
            val docRef = db.collection("organiser_requests").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "userName" to userName.ifBlank { "Student" }.take(80),
                    "collegeId" to collegeId.take(128),
                    "collegeName" to collegeName.take(120),
                    "roleReason" to reason.trim().take(500),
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

    fun observeMyOrganiserRequests(userId: String): Flow<List<OrganiserRequest>> = flow {
        val path = "organiser_requests"
        db.collection("organiser_requests")
            .whereEqualTo("userId", userId)
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(OrganiserRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    suspend fun exportPersonalDataJson(
        profile: UserProfile?,
        taskCount: Int,
        habitCount: Int,
        checkInCount: Int
    ): Result<String> = try {
        val uid = requireUserId()
        val json = JSONObject().apply {
            put("userId", uid)
            put("displayName", profile?.displayName ?: "")
            put("username", profile?.username ?: "")
            put("collegeName", profile?.collegeName ?: "")
            put("department", profile?.department ?: "")
            put("role", profile?.role ?: "STUDENT")
            put("xp", profile?.xp ?: 0L)
            put("level", profile?.level ?: 1L)
            put("coins", profile?.coins ?: 0L)
            put("summary", JSONObject().apply {
                put("tasksRecorded", taskCount)
                put("habitsTracked", habitCount)
                put("checkInsLogged", checkInCount)
            })
        }
        Result.success(json.toString(2))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
