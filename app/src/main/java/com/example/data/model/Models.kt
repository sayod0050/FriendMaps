package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val friendMapId: String = "",
    val bio: String = "",
    val avatarColorHex: String = "#3B82F6",
    val photoUrl: String? = null,
    val online: Boolean = false,
    val locationSharingEnabled: Boolean = false,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPrivateAccount(
    val userId: String = "",
    val email: String = "",
    val shareWithGroupsOnly: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveLocation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val friendMapId: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val sharingActive: Boolean = false,
    val statusNote: String = "",
    val allowedViewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class FriendRequestStatus {
    PENDING,
    ACCEPTED,
    DECLINED;

    companion object {
        fun fromRaw(raw: String?): FriendRequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderUsername: String = "",
    val senderDisplayName: String = "",
    val senderFriendMapId: String = "",
    val receiverUid: String = "",
    val receiverUsername: String = "",
    val receiverDisplayName: String = "",
    val receiverFriendMapId: String = "",
    val participantUids: List<String> = emptyList(),
    val status: String = FriendRequestStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: FriendRequestStatus
        get() = FriendRequestStatus.fromRaw(status)

    fun friendUidFor(myUid: String): String =
        if (senderUid == myUid) receiverUid else senderUid

    fun friendDisplayNameFor(myUid: String): String =
        if (senderUid == myUid) receiverDisplayName else senderDisplayName

    fun friendUsernameFor(myUid: String): String =
        if (senderUid == myUid) receiverUsername else senderUsername

    fun friendCodeFor(myUid: String): String =
        if (senderUid == myUid) receiverFriendMapId else senderFriendMapId
}

@Keep
@IgnoreExtraProperties
data class FriendGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val accentHex: String = "#6366F1",
    val locationSharingVisible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class MeetupStatus {
    UPCOMING,
    ACTIVE,
    ENDED;

    companion object {
        fun fromRaw(raw: String?): MeetupStatus =
            entries.firstOrNull { it.name == raw } ?: UPCOMING
    }
}

@Keep
@IgnoreExtraProperties
data class Meetup(
    @DocumentId val id: String = "",
    val title: String = "",
    val placeName: String = "",
    val notes: String = "",
    val hostUid: String = "",
    val hostDisplayName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val scheduledTimeText: String = "",
    val invitedUids: List<String> = emptyList(),
    val attendingUids: List<String> = emptyList(),
    val status: String = MeetupStatus.UPCOMING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: MeetupStatus
        get() = MeetupStatus.fromRaw(status)
}
