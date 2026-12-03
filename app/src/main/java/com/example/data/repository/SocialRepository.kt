package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreThrowable
import com.example.data.model.FriendGroup
import com.example.data.model.FriendRequest
import com.example.data.model.FriendRequestStatus
import com.example.data.model.LiveLocation
import com.example.data.model.Meetup
import com.example.data.model.MeetupStatus
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SocialRepository(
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

    // --- Live Locations ---

    fun observeAcceptedFriendLocations(uid: String): Flow<List<LiveLocation>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "live_locations"
        emitAll(
            db.collection(path)
                .whereArrayContains("allowedViewerUids", uid)
                .whereEqualTo("sharingActive", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LiveLocation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreThrowable(error)
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw unwrapped
                }
        )
    }

    fun observeMyLiveLocation(uid: String): Flow<LiveLocation?> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "live_locations/$uid"
        emitAll(
            db.collection("live_locations").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        LiveLocation::class.java,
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

    suspend fun updateLiveLocationSharing(
        profile: UserProfile,
        sharingActive: Boolean,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        statusNote: String,
        allowedViewerUids: List<String>
    ): Result<Unit> {
        val uid = profile.userId
        val cleanNote = statusNote.trim().take(80)
        val cleanViewers = allowedViewerUids.filter { it.isNotBlank() && it != uid }.distinct().take(100)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }

            val userRef = db.collection("users").document(uid)
            val locRef = db.collection("live_locations").document(uid)
            val existingLoc = locRef.get().await()

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "locationSharingEnabled" to sharingActive,
                    "online" to true,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (existingLoc.exists()) {
                batch.update(
                    locRef,
                    mapOf(
                        "displayName" to profile.displayName,
                        "username" to profile.username,
                        "latitude" to latitude.coerceIn(-90.0, 90.0),
                        "longitude" to longitude.coerceIn(-180.0, 180.0),
                        "accuracyMeters" to accuracyMeters.coerceIn(0.0, 100000.0),
                        "sharingActive" to sharingActive,
                        "statusNote" to cleanNote,
                        "allowedViewerUids" to cleanViewers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    locRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to profile.displayName,
                        "username" to profile.username,
                        "friendMapId" to profile.friendMapId,
                        "latitude" to latitude.coerceIn(-90.0, 90.0),
                        "longitude" to longitude.coerceIn(-180.0, 180.0),
                        "accuracyMeters" to accuracyMeters.coerceIn(0.0, 100000.0),
                        "sharingActive" to sharingActive,
                        "statusNote" to cleanNote,
                        "allowedViewerUids" to cleanViewers,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "live_locations/$uid")
            Result.failure(e)
        }
    }

    // --- Friend Requests & Connections ---

    fun observeFriendRequests(uid: String): Flow<List<FriendRequest>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "friend_requests"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FriendRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreThrowable(error)
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw unwrapped
                }
        )
    }

    suspend fun sendFriendRequest(
        senderProfile: UserProfile,
        receiverProfile: UserProfile
    ): Result<Unit> {
        if (senderProfile.userId == receiverProfile.userId) {
            return Result.failure(IllegalArgumentException("You cannot add yourself as a friend."))
        }
        val pair = listOf(senderProfile.userId, receiverProfile.userId).sorted()
        val docId = "${pair[0]}_${pair[1]}"
        val path = "friend_requests/$docId"
        return try {
            val uid = requireUserId()
            check(uid == senderProfile.userId) { "Signed-in user mismatch." }

            val docRef = db.collection("friend_requests").document(docId)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existingStatus = FriendRequestStatus.fromRaw(existingSnap.getString("status"))
                when (existingStatus) {
                    FriendRequestStatus.ACCEPTED -> {
                        return Result.failure(IllegalStateException("You are already connected with @${receiverProfile.username}."))
                    }
                    FriendRequestStatus.PENDING -> {
                        return Result.failure(IllegalStateException("A friend request is already pending with @${receiverProfile.username}."))
                    }
                    FriendRequestStatus.DECLINED -> {
                        // Clean up old declined record so a fresh request can be sent
                        docRef.delete().await()
                    }
                }
            }

            docRef.set(
                mapOf(
                    "senderUid" to senderProfile.userId,
                    "senderUsername" to senderProfile.username,
                    "senderDisplayName" to senderProfile.displayName,
                    "senderFriendMapId" to senderProfile.friendMapId,
                    "receiverUid" to receiverProfile.userId,
                    "receiverUsername" to receiverProfile.username,
                    "receiverDisplayName" to receiverProfile.displayName,
                    "receiverFriendMapId" to receiverProfile.friendMapId,
                    "participantUids" to listOf(senderProfile.userId, receiverProfile.userId),
                    "status" to FriendRequestStatus.PENDING.name,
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

    suspend fun respondToFriendRequest(requestId: String, accept: Boolean): Result<Unit> {
        val path = "friend_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Request ID must not be blank." }
            val nextStatus = if (accept) FriendRequestStatus.ACCEPTED.name else FriendRequestStatus.DECLINED.name
            db.collection("friend_requests").document(requestId).update(
                mapOf(
                    "status" to nextStatus,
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

    suspend fun removeFriendship(requestId: String): Result<Unit> {
        val path = "friend_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Request ID must not be blank." }
            db.collection("friend_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Groups ---

    fun observeGroups(uid: String): Flow<List<FriendGroup>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "groups"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FriendGroup::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreThrowable(error)
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw unwrapped
                }
        )
    }

    suspend fun createGroup(
        ownerUid: String,
        name: String,
        description: String,
        memberUids: List<String>,
        accentHex: String,
        locationSharingVisible: Boolean
    ): Result<Unit> {
        val cleanName = name.trim()
        val cleanDesc = description.trim()
        if (cleanName.isEmpty() || cleanName.length > 50) {
            return Result.failure(IllegalArgumentException("Group name must be 1–50 characters."))
        }
        if (cleanDesc.length > 160) {
            return Result.failure(IllegalArgumentException("Description must be 160 characters or fewer."))
        }
        val cleanMembers = (listOf(ownerUid) + memberUids).filter { it.isNotBlank() }.distinct().take(50)
        val docRef = db.collection("groups").document()
        return try {
            val uid = requireUserId()
            check(uid == ownerUid) { "Signed-in user mismatch." }
            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "description" to cleanDesc,
                    "ownerUid" to ownerUid,
                    "memberUids" to cleanMembers,
                    "accentHex" to accentHex,
                    "locationSharingVisible" to locationSharingVisible,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupVisibility(groupId: String, visible: Boolean): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId).update(
                mapOf(
                    "locationSharingVisible" to visible,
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

    suspend fun leaveGroup(group: FriendGroup, myUid: String): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            check(uid == myUid) { "Signed-in user mismatch." }
            if (group.ownerUid == myUid) {
                db.collection("groups").document(group.id).delete().await()
            } else {
                val updated = group.memberUids.filter { it != myUid }
                db.collection("groups").document(group.id).update(
                    mapOf(
                        "memberUids" to updated,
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

    // --- Meetups ---

    fun observeMeetups(uid: String): Flow<List<Meetup>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank." }
        val path = "meetups"
        emitAll(
            db.collection(path)
                .whereArrayContains("invitedUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Meetup::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreThrowable(error)
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(unwrapped, OperationType.LIST, path)
                    }
                    throw unwrapped
                }
        )
    }

    suspend fun createMeetup(
        hostProfile: UserProfile,
        title: String,
        placeName: String,
        notes: String,
        latitude: Double,
        longitude: Double,
        scheduledTimeText: String,
        invitedFriendUids: List<String>
    ): Result<Unit> {
        val cleanTitle = title.trim()
        val cleanPlace = placeName.trim()
        val cleanNotes = notes.trim()
        val cleanTime = scheduledTimeText.trim()
        if (cleanTitle.isEmpty() || cleanTitle.length > 60) {
            return Result.failure(IllegalArgumentException("Title must be 1–60 characters."))
        }
        if (cleanPlace.isEmpty() || cleanPlace.length > 80) {
            return Result.failure(IllegalArgumentException("Place name must be 1–80 characters."))
        }
        if (cleanTime.isEmpty() || cleanTime.length > 40) {
            return Result.failure(IllegalArgumentException("Time label must be 1–40 characters."))
        }
        if (cleanNotes.length > 200) {
            return Result.failure(IllegalArgumentException("Notes must be 200 characters or fewer."))
        }

        val invited = (listOf(hostProfile.userId) + invitedFriendUids)
            .filter { it.isNotBlank() }
            .distinct()
            .take(50)

        val docRef = db.collection("meetups").document()
        return try {
            val uid = requireUserId()
            check(uid == hostProfile.userId) { "Signed-in user mismatch." }
            docRef.set(
                mapOf(
                    "title" to cleanTitle,
                    "placeName" to cleanPlace,
                    "notes" to cleanNotes,
                    "hostUid" to hostProfile.userId,
                    "hostDisplayName" to hostProfile.displayName,
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "scheduledTimeText" to cleanTime,
                    "invitedUids" to invited,
                    "attendingUids" to listOf(hostProfile.userId),
                    "status" to MeetupStatus.UPCOMING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleMeetupRsvp(meetup: Meetup, myUid: String): Result<Unit> {
        val path = "meetups/${meetup.id}"
        return try {
            val uid = requireUserId()
            check(uid == myUid) { "Signed-in user mismatch." }
            val updated = if (myUid in meetup.attendingUids) {
                meetup.attendingUids.filter { it != myUid }
            } else {
                (meetup.attendingUids + myUid).distinct().take(50)
            }
            db.collection("meetups").document(meetup.id).update(
                mapOf(
                    "attendingUids" to updated,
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

    suspend fun updateMeetupStatus(meetupId: String, status: MeetupStatus): Result<Unit> {
        val path = "meetups/$meetupId"
        return try {
            requireUserId()
            db.collection("meetups").document(meetupId).update(
                mapOf(
                    "status" to status.name,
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

    suspend fun deleteMeetup(meetupId: String): Result<Unit> {
        val path = "meetups/$meetupId"
        return try {
            requireUserId()
            db.collection("meetups").document(meetupId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
