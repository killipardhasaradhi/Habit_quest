package com.example.engines

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.OrganiserRequest
import com.example.domain.model.PrivateAcademicProfile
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

    /**
     * Trusted admin resolution based strictly on Firebase Auth custom claims
     * (`admin == true`) or server-managed `/admins/{uid}` registry entry.
     * Never relies on hardcoded email addresses on the client.
     */
    suspend fun isTrustedAdmin(firebaseUser: FirebaseUser? = auth.currentUser): Boolean {
        val user = firebaseUser ?: return false
        return try {
            val tokenResult = runCatching { user.getIdToken(false).await() }.getOrNull()
            if (tokenResult?.claims?.get("admin") == true) return true
            val adminSnap = runCatching {
                db.collection("admins").document(user.uid).get().await()
            }.getOrNull()
            adminSnap?.exists() == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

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
                val baseProfile = if (snap.exists()) {
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
                if (baseProfile != null && auth.currentUser?.uid == userId) {
                    val academic = runCatching {
                        db.collection("users").document(userId)
                            .collection("private").document("academic")
                            .get().await()
                            .toObject(PrivateAcademicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrNull()
                    if (academic != null) {
                        emit(
                            baseProfile.copy(
                                collegeName = academic.collegeName.ifBlank { baseProfile.collegeName },
                                department = academic.department.ifBlank { baseProfile.department },
                                hostel = academic.hostel.ifBlank { baseProfile.hostel },
                                academicYear = academic.academicYear.ifBlank { baseProfile.academicYear },
                                goals = if (academic.goals.isNotEmpty()) academic.goals else baseProfile.goals
                            )
                        )
                    } else {
                        emit(baseProfile)
                    }
                } else {
                    emit(baseProfile)
                }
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

                // Privacy-by-default: new accounts start PRIVATE, opted out of leaderboards,
                // STUDENT role only, and with zero academic/personal PII on the public profile doc.
                val profileMap = mapOf(
                    "userId" to uid,
                    "displayName" to rawName.take(60),
                    "username" to baseUsername.take(30),
                    "bio" to "Building daily consistency on HabitQuest",
                    "avatarColorHex" to "#0D9488",
                    "avatarIcon" to "shield",
                    "avatarPhotoBase64" to "",
                    "profileVisibility" to VisibilityScope.PRIVATE.name,
                    "leaderboardOptIn" to false,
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

            val academicRef = profileRef.collection("private").document("academic")
            val academicSnap = runCatching { academicRef.get().await() }.getOrNull()
            if (academicSnap != null && !academicSnap.exists()) {
                academicRef.set(
                    mapOf(
                        "userId" to uid,
                        "collegeName" to "",
                        "department" to "",
                        "hostel" to "",
                        "academicYear" to "",
                        "goals" to listOf("Study", "Reading", "Fitness"),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val privateRef = profileRef.collection("private").document("account")
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                // Informed opt-in: optional AI data sharing starts disabled until user consents.
                val privateMap = mapOf(
                    "userId" to uid,
                    "email" to (firebaseUser.email ?: ""),
                    "aiRecommendationsEnabled" to false,
                    "aiShareHabits" to false,
                    "aiShareStats" to false,
                    "aiConsentAccepted" to false,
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

            val userRef = db.collection("users").document(currentUid)
            // Store only non-academic display/privacy fields on the profile document.
            userRef.update(
                mapOf(
                    "displayName" to displayName.trim().take(60),
                    "username" to cleanUsername,
                    "bio" to bio.trim().take(200),
                    "profileVisibility" to visibility.name,
                    "leaderboardOptIn" to leaderboardOptIn,
                    "avatarColorHex" to avatarColorHex.take(20),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Isolate academic and personal goal info in owner/admin-only private/academic doc.
            val academicRef = userRef.collection("private").document("academic")
            val academicSnap = runCatching { academicRef.get().await() }.getOrNull()
            if (academicSnap != null && academicSnap.exists()) {
                academicRef.update(
                    mapOf(
                        "collegeName" to collegeName.trim().take(80),
                        "department" to department.trim().take(60),
                        "hostel" to hostel.trim().take(60),
                        "academicYear" to academicYear.trim().take(30),
                        "goals" to goals.take(10),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                academicRef.set(
                    mapOf(
                        "userId" to currentUid,
                        "collegeName" to collegeName.trim().take(80),
                        "department" to department.trim().take(60),
                        "hostel" to hostel.trim().take(60),
                        "academicYear" to academicYear.trim().take(30),
                        "goals" to goals.take(10),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAvatarPhoto(photoBase64: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val currentUid = requireUserId()
            require(photoBase64.length <= 135_000) { "Photo exceeds maximum avatar size." }
            db.collection("users").document(currentUid).update(
                mapOf(
                    "avatarPhotoBase64" to photoBase64,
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

    suspend fun loadAllUsersForAdmin(): Result<List<UserProfile>> {
        val path = "users"
        return try {
            requireUserId()
            val snap = db.collection("users").limit(80).get().await()
            val users = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.xp }
            Result.success(users)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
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
        quietEnd: Long,
        aiConsentAccepted: Boolean? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/private/account"
        return try {
            val currentUid = requireUserId()
            val updates = mutableMapOf<String, Any>(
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
            if (aiConsentAccepted != null) {
                updates["aiConsentAccepted"] = aiConsentAccepted
            }
            db.collection("users").document(currentUid)
                .collection("private").document("account")
                .update(updates).await()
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
                        it.displayName.lowercase().contains(q)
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

    suspend fun purgeUserAccountData(uid: String): Result<Unit> {
        val rootPath = "users/$uid"
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "Account mismatch during deletion." }
            val userRef = db.collection("users").document(uid)

            // Step 1: Mark private account deactivated so owner-delete rules unlock xp_ledger & redemptions
            val privateRef = userRef.collection("private").document("account")
            val privateSnap = runCatching { privateRef.get().await() }.getOrNull()
            if (privateSnap != null && privateSnap.exists()) {
                privateRef.update(
                    mapOf(
                        "deactivated" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Step 2: Clean up owned challenges + invites
            runCatching {
                val myChallenges = db.collection("challenges")
                    .whereEqualTo("creatorId", uid)
                    .get().await()
                for (doc in myChallenges.documents) {
                    val code = doc.getString("inviteCode").orEmpty().trim().uppercase()
                    if (code.length >= 4) {
                        runCatching { db.collection("challenge_invites").document(code).delete().await() }
                    }
                    runCatching { doc.reference.delete().await() }
                }
            }

            // Step 3: Clean up friendships involving this user
            runCatching {
                val friendships = db.collection("friendships")
                    .whereArrayContains("userIds", uid)
                    .get().await()
                for (doc in friendships.documents) {
                    runCatching { doc.reference.delete().await() }
                }
            }

            // Step 4: Clean up groups led by user or remove user from joined groups
            runCatching {
                val myGroups = db.collection("groups")
                    .whereArrayContains("memberIds", uid)
                    .get().await()
                for (doc in myGroups.documents) {
                    val leaderId = doc.getString("leaderId").orEmpty()
                    if (leaderId == uid) {
                        val subChallenges = runCatching { doc.reference.collection("challenges").get().await() }.getOrNull()
                        subChallenges?.documents?.forEach { sub ->
                            runCatching { sub.reference.delete().await() }
                        }
                        val code = doc.getString("inviteCode").orEmpty().trim().uppercase()
                        if (code.length >= 4) {
                            runCatching { db.collection("group_invites").document(code).delete().await() }
                        }
                        runCatching { doc.reference.delete().await() }
                    } else {
                        val members = (doc.get("memberIds") as? List<*>)
                            ?.mapNotNull { it as? String }
                            ?.filter { it != uid }
                            ?: emptyList()
                        val namesMap = (doc.get("memberNames") as? Map<*, *>)
                            ?.entries
                            ?.mapNotNull { (k, v) ->
                                val ks = k as? String
                                val vs = v as? String
                                if (ks != null && vs != null && ks != uid) ks to vs else null
                            }
                            ?.toMap()
                            ?: emptyMap()
                        if (members.isNotEmpty()) {
                            runCatching {
                                doc.reference.update(
                                    mapOf(
                                        "memberIds" to members,
                                        "memberNames" to namesMap,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                        }
                    }
                }
            }

            // Step 5: Clean up organiser requests, campus requests, reports, competitions
            runCatching {
                db.collection("organiser_requests").whereEqualTo("userId", uid).get().await()
                    .documents.forEach { runCatching { it.reference.delete().await() } }
            }
            runCatching {
                db.collection("campus_requests").whereEqualTo("requesterId", uid).get().await()
                    .documents.forEach { runCatching { it.reference.delete().await() } }
            }
            runCatching {
                db.collection("reports").whereEqualTo("reporterId", uid).get().await()
                    .documents.forEach { runCatching { it.reference.delete().await() } }
            }
            runCatching {
                db.collection("competitions").whereEqualTo("organiserId", uid).get().await()
                    .documents.forEach { runCatching { it.reference.delete().await() } }
            }

            // Step 6: Delete all user-owned subcollections (xp_ledger & redemptions BEFORE private/account)
            val subCollections = listOf(
                "xp_ledger",
                "redemptions",
                "tasks",
                "habits",
                "checkins",
                "notifications",
                "challenge_memberships"
            )
            for (sub in subCollections) {
                deleteCollectionDocs(userRef.collection(sub))
            }

            // Delete private/account and root profile last
            deleteCollectionDocs(userRef.collection("private"))
            userRef.delete().await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, rootPath)
            Result.failure(e)
        }
    }

    private suspend fun deleteCollectionDocs(collection: com.google.firebase.firestore.CollectionReference) {
        while (true) {
            val snap = collection.limit(200).get().await()
            if (snap.isEmpty) break
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            if (snap.size() < 200) break
        }
    }
}
