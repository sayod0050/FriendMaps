package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreThrowable
import com.example.data.model.FriendGroup
import com.example.data.model.FriendRequest
import com.example.data.model.FriendRequestStatus
import com.example.data.model.LiveLocation
import com.example.data.model.Meetup
import com.example.data.model.MeetupStatus
import com.example.data.model.UiState
import com.example.data.model.UserPrivateAccount
import com.example.data.model.UserProfile
import com.example.data.repository.SocialRepository
import com.example.data.repository.UserRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LookupState {
    data object Idle : LookupState
    data object Searching : LookupState
    data class Found(val profile: UserProfile) : LookupState
    data class NotFound(val query: String) : LookupState
    data class Error(val message: String) : LookupState
}

class FriendMapViewModel(
    private val userRepository: UserRepository,
    private val socialRepository: SocialRepository,
    val currentUserId: String
) : ViewModel() {

    val myProfile: StateFlow<UiState<UserProfile?>> = userRepository.observeMyProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreThrowable(error)
            Log.w(TAG, "Error observing profile", root)
            emit(UiState.Error(root.message ?: "Unable to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val myPrivateAccount: StateFlow<UiState<UserPrivateAccount?>> =
        userRepository.observeMyPrivateAccount(currentUserId)
            .map<UserPrivateAccount?, UiState<UserPrivateAccount?>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreThrowable(error)
                Log.w(TAG, "Error observing private account", root)
                emit(UiState.Error(root.message ?: "Unable to load account settings"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val friendRequests: StateFlow<UiState<List<FriendRequest>>> =
        socialRepository.observeFriendRequests(currentUserId)
            .map<List<FriendRequest>, UiState<List<FriendRequest>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreThrowable(error)
                Log.w(TAG, "Error observing friend requests", root)
                emit(UiState.Error(root.message ?: "Unable to load friends"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val acceptedFriends: StateFlow<List<FriendRequest>> = friendRequests
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.filter { it.parsedStatus == FriendRequestStatus.ACCEPTED }
                else -> emptyList()
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val friendProfiles: StateFlow<List<UserProfile>> = acceptedFriends
        .map { list -> list.map { it.friendUidFor(currentUserId) }.distinct() }
        .flatMapLatest { friendUids ->
            userRepository.observeFriendProfiles(currentUserId, friendUids)
        }
        .catch { error ->
            val root = unwrapFirestoreThrowable(error)
            Log.w(TAG, "Error observing friend profiles", root)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val friendLocations: StateFlow<UiState<List<LiveLocation>>> =
        socialRepository.observeAcceptedFriendLocations(currentUserId)
            .map<List<LiveLocation>, UiState<List<LiveLocation>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreThrowable(error)
                Log.w(TAG, "Error observing live locations", root)
                emit(UiState.Error(root.message ?: "Unable to load live locations"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val myLiveLocation: StateFlow<LiveLocation?> =
        socialRepository.observeMyLiveLocation(currentUserId)
            .catch { error ->
                val root = unwrapFirestoreThrowable(error)
                Log.w(TAG, "Error observing my live location", root)
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )

    val groups: StateFlow<UiState<List<FriendGroup>>> =
        socialRepository.observeGroups(currentUserId)
            .map<List<FriendGroup>, UiState<List<FriendGroup>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreThrowable(error)
                Log.w(TAG, "Error observing groups", root)
                emit(UiState.Error(root.message ?: "Unable to load groups"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val meetups: StateFlow<UiState<List<Meetup>>> =
        socialRepository.observeMeetups(currentUserId)
            .map<List<Meetup>, UiState<List<Meetup>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreThrowable(error)
                Log.w(TAG, "Error observing meetups", root)
                emit(UiState.Error(root.message ?: "Unable to load meetups"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _lookupState = MutableStateFlow<LookupState>(LookupState.Idle)
    val lookupState: StateFlow<LookupState> = _lookupState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearLookup() {
        _lookupState.value = LookupState.Idle
    }

    fun initializeSession(firebaseUser: FirebaseUser) {
        viewModelScope.launch {
            userRepository.ensureProfileInitialized(firebaseUser)
                .onFailure { e ->
                    _feedbackMessage.value = e.localizedMessage ?: "Failed to sync FriendMap profile."
                }
        }
    }

    fun setOnlineStatus(online: Boolean) {
        viewModelScope.launch {
            userRepository.setOnlineStatus(currentUserId, online)
        }
    }

    fun toggleLocationSharing(
        enabled: Boolean,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        statusNote: String
    ) {
        val profile = (myProfile.value as? UiState.Success)?.data ?: return
        val allowedViewers = acceptedFriends.value.map { it.friendUidFor(currentUserId) }
        viewModelScope.launch {
            _isBusy.value = true
            socialRepository.updateLiveLocationSharing(
                profile = profile,
                sharingActive = enabled,
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                statusNote = statusNote,
                allowedViewerUids = allowedViewers
            ).onSuccess {
                _feedbackMessage.value = if (enabled) {
                    "Live location sharing enabled for accepted friends."
                } else {
                    "Live location sharing paused."
                }
            }.onFailure { e ->
                _feedbackMessage.value = e.localizedMessage ?: "Failed to update location sharing."
            }
            _isBusy.value = false
        }
    }

    fun syncLocationPing(latitude: Double, longitude: Double, accuracyMeters: Double) {
        val profile = (myProfile.value as? UiState.Success)?.data ?: return
        if (!profile.locationSharingEnabled) return
        val allowedViewers = acceptedFriends.value.map { it.friendUidFor(currentUserId) }
        val note = myLiveLocation.value?.statusNote.orEmpty()
        viewModelScope.launch {
            socialRepository.updateLiveLocationSharing(
                profile = profile,
                sharingActive = true,
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                statusNote = note,
                allowedViewerUids = allowedViewers
            )
        }
    }

    fun searchFriend(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            _lookupState.value = LookupState.Idle
            return
        }
        viewModelScope.launch {
            _lookupState.value = LookupState.Searching
            userRepository.lookupUserByUsernameOrCode(clean)
                .onSuccess { profile ->
                    _lookupState.value = if (profile == null) {
                        LookupState.NotFound(clean)
                    } else {
                        LookupState.Found(profile)
                    }
                }
                .onFailure { e ->
                    _lookupState.value = LookupState.Error(e.localizedMessage ?: "Search failed.")
                }
        }
    }

    fun sendFriendRequest(targetProfile: UserProfile) {
        val myProf = (myProfile.value as? UiState.Success)?.data
        if (myProf == null) {
            _feedbackMessage.value = "Profile is still loading. Please try again."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            socialRepository.sendFriendRequest(myProf, targetProfile)
                .onSuccess {
                    _feedbackMessage.value = "Friend request sent to @${targetProfile.username}."
                    _lookupState.value = LookupState.Idle
                }
                .onFailure { e ->
                    _feedbackMessage.value = e.localizedMessage ?: "Could not send friend request."
                }
            _isBusy.value = false
        }
    }

    fun respondToRequest(requestId: String, accept: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            socialRepository.respondToFriendRequest(requestId, accept)
                .onSuccess {
                    _feedbackMessage.value = if (accept) "Friend added!" else "Request declined."
                }
                .onFailure { e ->
                    _feedbackMessage.value = e.localizedMessage ?: "Failed to update request."
                }
            _isBusy.value = false
        }
    }

    fun removeFriend(requestId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            socialRepository.removeFriendship(requestId)
                .onSuccess { _feedbackMessage.value = "Connection removed." }
                .onFailure { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to remove friend." }
            _isBusy.value = false
        }
    }

    fun createGroup(
        name: String,
        description: String,
        memberUids: List<String>,
        accentHex: String,
        locationSharingVisible: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            socialRepository.createGroup(
                ownerUid = currentUserId,
                name = name,
                description = description,
                memberUids = memberUids,
                accentHex = accentHex,
                locationSharingVisible = locationSharingVisible
            ).onSuccess {
                _feedbackMessage.value = "Group \"$name\" created."
            }.onFailure { e ->
                _feedbackMessage.value = e.localizedMessage ?: "Could not create group."
            }
            _isBusy.value = false
        }
    }

    fun toggleGroupVisibility(groupId: String, visible: Boolean) {
        viewModelScope.launch {
            socialRepository.updateGroupVisibility(groupId, visible)
                .onFailure { e ->
                    _feedbackMessage.value = e.localizedMessage ?: "Could not update group."
                }
        }
    }

    fun leaveOrDeleteGroup(group: FriendGroup) {
        viewModelScope.launch {
            _isBusy.value = true
            socialRepository.leaveGroup(group, currentUserId)
                .onSuccess {
                    _feedbackMessage.value = if (group.ownerUid == currentUserId) {
                        "Group \"${group.name}\" deleted."
                    } else {
                        "Left \"${group.name}\"."
                    }
                }
                .onFailure { e ->
                    _feedbackMessage.value = e.localizedMessage ?: "Failed to update group."
                }
            _isBusy.value = false
        }
    }

    fun createMeetup(
        title: String,
        placeName: String,
        notes: String,
        latitude: Double,
        longitude: Double,
        scheduledTimeText: String,
        invitedFriendUids: List<String>
    ) {
        val myProf = (myProfile.value as? UiState.Success)?.data
        if (myProf == null) {
            _feedbackMessage.value = "Profile is still loading."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            socialRepository.createMeetup(
                hostProfile = myProf,
                title = title,
                placeName = placeName,
                notes = notes,
                latitude = latitude,
                longitude = longitude,
                scheduledTimeText = scheduledTimeText,
                invitedFriendUids = invitedFriendUids
            ).onSuccess {
                _feedbackMessage.value = "Meetup \"$title\" created."
            }.onFailure { e ->
                _feedbackMessage.value = e.localizedMessage ?: "Failed to create meetup."
            }
            _isBusy.value = false
        }
    }

    fun toggleMeetupRsvp(meetup: Meetup) {
        viewModelScope.launch {
            socialRepository.toggleMeetupRsvp(meetup, currentUserId)
                .onFailure { e ->
                    _feedbackMessage.value = e.localizedMessage ?: "Failed to update RSVP."
                }
        }
    }

    fun updateMeetupStatus(meetupId: String, status: MeetupStatus) {
        viewModelScope.launch {
            socialRepository.updateMeetupStatus(meetupId, status)
                .onSuccess { _feedbackMessage.value = "Meetup marked ${status.name.lowercase()}." }
                .onFailure { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to update status." }
        }
    }

    fun deleteMeetup(meetupId: String) {
        viewModelScope.launch {
            socialRepository.deleteMeetup(meetupId)
                .onSuccess { _feedbackMessage.value = "Meetup deleted." }
                .onFailure { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to delete meetup." }
        }
    }

    fun updateProfileDetails(
        displayName: String,
        bio: String,
        avatarColorHex: String,
        shareWithGroupsOnly: Boolean
    ) {
        val current = (myProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            userRepository.updateProfileDetails(
                uid = currentUserId,
                displayName = displayName,
                bio = bio,
                avatarColorHex = avatarColorHex,
                shareWithGroupsOnly = shareWithGroupsOnly,
                currentProfile = current
            ).onSuccess {
                _feedbackMessage.value = "Profile updated."
            }.onFailure { e ->
                _feedbackMessage.value = e.localizedMessage ?: "Failed to update profile."
            }
            _isBusy.value = false
        }
    }

    fun claimNewUsername(newUsername: String) {
        val current = (myProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            userRepository.updateUsername(currentUserId, newUsername, current)
                .onSuccess { claimed ->
                    _feedbackMessage.value = "Username updated to @$claimed."
                }
                .onFailure { e ->
                    _feedbackMessage.value = e.localizedMessage ?: "Could not claim username."
                }
            _isBusy.value = false
        }
    }

    suspend fun prepareSignOutCleanup() {
        userRepository.setOnlineStatus(currentUserId, false)
    }

    private companion object {
        const val TAG = "FriendMapVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
