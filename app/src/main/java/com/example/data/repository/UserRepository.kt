package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreThrowable
import com.example.data.model.UserPrivateAccount
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class UserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreThrowable(error)
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(unwrapped, OperationType.GET, path)
                    }
                    throw unwrapped
                }
        )
    }

    fun observeMyPrivateAccount(uid: String): Flow<UserPrivateAccount?> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$uid/private/account"
        emitAll(
            db.collection("users").document(uid)
                .collection("private").document("account")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserPrivateAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreThrowable(error)
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(unwrapped, OperationType.GET, path)
                    }
                    throw unwrapped
                }
        )
    }

    fun observeFriendProfiles(myUid: String, friendUids: List<String>): Flow<List<UserProfile>> {
        val uniqueUids = friendUids.filter { it.isNotBlank() && it != myUid }.distinct()
        if (uniqueUids.isEmpty()) return flowOf(emptyList())
        val flows = uniqueUids.map { friendUid ->
            db.collection("users").document(friendUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreThrowable(error)
                    if (auth.currentUser?.uid == myUid) {
                        handleFirestoreError(unwrapped, OperationType.GET, "users/$friendUid")
                    }
                    emit(null)
                }
        }
        return combine(flows) { profiles -> profiles.filterNotNull() }
    }

    suspend fun ensureProfileInitialized(firebaseUser: FirebaseUser): Result<Unit> {
        val uid = firebaseUser.uid
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }

            val userRef = db.collection("users").document(uid)
            val existingSnap = userRef.get().await()
            if (existingSnap.exists()) {
                userRef.update(
                    mapOf(
                        "online" to true,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(Unit)
            }

            val displayName = (firebaseUser.displayName?.trim()?.take(50))
                ?.takeIf { it.isNotEmpty() }
                ?: firebaseUser.email?.substringBefore("@")?.take(50)?.takeIf { it.isNotEmpty() }
                ?: "FriendMap Explorer"

            val username = generateUniqueUsername(
                seed = firebaseUser.email?.substringBefore("@") ?: displayName
            )
            val friendMapId = generateUniqueFriendMapId()
            val avatarHex = AVATAR_COLORS[Random.nextInt(AVATAR_COLORS.size)]
            val photoUrl = firebaseUser.photoUrl?.toString()?.take(500)

            val batch = db.batch()
            val userPayload = buildMap<String, Any> {
                put("userId", uid)
                put("username", username)
                put("displayName", displayName)
                put("friendMapId", friendMapId)
                put("bio", "Exploring with FriendMap")
                put("avatarColorHex", avatarHex)
                if (!photoUrl.isNullOrBlank()) put("photoUrl", photoUrl)
                put("online", true)
                put("locationSharingEnabled", false)
                put("lastSeenAt", FieldValue.serverTimestamp())
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(userRef, userPayload)

            val privateRef = userRef.collection("private").document("account")
            batch.set(
                privateRef,
                mapOf(
                    "userId" to uid,
                    "email" to (firebaseUser.email ?: ""),
                    "shareWithGroupsOnly" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val usernameRef = db.collection("usernames").document(username)
            batch.set(
                usernameRef,
                mapOf(
                    "userId" to uid,
                    "friendMapId" to friendMapId,
                    "displayName" to displayName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val friendCodeRef = db.collection("friend_codes").document(friendMapId)
            batch.set(
                friendCodeRef,
                mapOf(
                    "userId" to uid,
                    "username" to username,
                    "displayName" to displayName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(uid: String, online: Boolean): Result<Unit> {
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            db.collection("users").document(uid).update(
                mapOf(
                    "online" to online,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateProfileDetails(
        uid: String,
        displayName: String,
        bio: String,
        avatarColorHex: String,
        shareWithGroupsOnly: Boolean,
        currentProfile: UserProfile
    ): Result<Unit> {
        val cleanName = displayName.trim()
        val cleanBio = bio.trim()
        if (cleanName.isEmpty() || cleanName.length > 50) {
            return Result.failure(IllegalArgumentException("Display name must be between 1 and 50 characters."))
        }
        if (cleanBio.length > 160) {
            return Result.failure(IllegalArgumentException("Bio must be 160 characters or fewer."))
        }
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }

            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            batch.update(
                userRef,
                mapOf(
                    "displayName" to cleanName,
                    "bio" to cleanBio,
                    "avatarColorHex" to avatarColorHex,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val privateRef = userRef.collection("private").document("account")
            batch.update(
                privateRef,
                mapOf(
                    "shareWithGroupsOnly" to shareWithGroupsOnly,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (currentProfile.username.isNotBlank()) {
                batch.update(
                    db.collection("usernames").document(currentProfile.username),
                    mapOf("displayName" to cleanName)
                )
            }
            if (currentProfile.friendMapId.isNotBlank()) {
                batch.update(
                    db.collection("friend_codes").document(currentProfile.friendMapId),
                    mapOf("displayName" to cleanName)
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateUsername(
        uid: String,
        rawNewUsername: String,
        currentProfile: UserProfile
    ): Result<String> {
        val candidate = rawNewUsername.trim().lowercase()
        if (!USERNAME_REGEX.matches(candidate)) {
            return Result.failure(
                IllegalArgumentException("Username must be 3–24 characters using lowercase letters, numbers, or underscores.")
            )
        }
        if (candidate == currentProfile.username) {
            return Result.success(candidate)
        }
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }

            val newClaimRef = db.collection("usernames").document(candidate)
            val existingClaim = newClaimRef.get().await()
            if (existingClaim.exists()) {
                return Result.failure(IllegalArgumentException("Username @$candidate is already taken."))
            }

            val batch = db.batch()
            batch.set(
                newClaimRef,
                mapOf(
                    "userId" to uid,
                    "friendMapId" to currentProfile.friendMapId,
                    "displayName" to currentProfile.displayName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (currentProfile.username.isNotBlank()) {
                batch.delete(db.collection("usernames").document(currentProfile.username))
            }
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "username" to candidate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (currentProfile.friendMapId.isNotBlank()) {
                batch.update(
                    db.collection("friend_codes").document(currentProfile.friendMapId),
                    mapOf("username" to candidate)
                )
            }
            batch.commit().await()
            Result.success(candidate)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "usernames/$candidate")
            Result.failure(e)
        }
    }

    suspend fun lookupUserByUsernameOrCode(rawQuery: String): Result<UserProfile?> {
        val trimmed = rawQuery.trim().removePrefix("@")
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a username or FriendMap ID."))
        }
        return try {
            requireUserId()
            val upper = trimmed.uppercase()
            val lower = trimmed.lowercase()

            val targetUid: String? = when {
                FRIEND_CODE_REGEX.matches(upper) -> {
                    val codeSnap = db.collection("friend_codes").document(upper).get().await()
                    codeSnap.getString("userId")
                }
                USERNAME_REGEX.matches(lower) -> {
                    val usernameSnap = db.collection("usernames").document(lower).get().await()
                    usernameSnap.getString("userId")
                }
                else -> return Result.failure(
                    IllegalArgumentException("Enter a valid username (3–24 chars) or FriendMap ID (e.g. FM-8K2P9Q).")
                )
            }

            if (targetUid.isNullOrBlank()) {
                return Result.success(null)
            }

            val userSnap = db.collection("users").document(targetUid).get().await()
            val profile = userSnap.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "lookup/$trimmed")
            Result.failure(e)
        }
    }

    private suspend fun generateUniqueUsername(seed: String): String {
        val sanitized = seed.lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(16)
            .let { if (it.length < 3) "friend" else it }

        repeat(6) { attempt ->
            val suffix = if (attempt == 0) "" else "_${Random.nextInt(100, 9999)}"
            val candidate = (sanitized + suffix).take(24)
            val snap = db.collection("usernames").document(candidate).get().await()
            if (!snap.exists()) return candidate
        }
        return "fm_${System.currentTimeMillis().toString().takeLast(8)}"
    }

    private suspend fun generateUniqueFriendMapId(): String {
        repeat(8) {
            val code = buildString {
                append("FM-")
                repeat(6) {
                    append(CODE_ALPHABET[Random.nextInt(CODE_ALPHABET.length)])
                }
            }
            val snap = db.collection("friend_codes").document(code).get().await()
            if (!snap.exists()) return code
        }
        return "FM-${System.currentTimeMillis().toString(36).uppercase().takeLast(6)}"
    }

    companion object {
        val USERNAME_REGEX = Regex("^[a-z0-9_]{3,24}$")
        val FRIEND_CODE_REGEX = Regex("^FM-[A-Z0-9]{4,10}$")
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val AVATAR_COLORS = listOf(
            "#3B82F6", "#6366F1", "#8B5CF6", "#06B6D4", "#10B981", "#F59E0B"
        )
    }
}
