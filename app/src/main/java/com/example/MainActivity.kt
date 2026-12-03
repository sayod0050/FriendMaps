package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.performSignOut
import com.example.data.model.FriendRequestStatus
import com.example.data.model.UiState
import com.example.data.repository.SocialRepository
import com.example.data.repository.UserRepository
import com.example.ui.components.FriendMapBottomNavBar
import com.example.ui.components.FriendMapDestination
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.GroupsScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.MeetupsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.FriendMapTheme
import com.example.ui.theme.NavyDeep
import com.example.ui.viewmodel.FriendMapViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FriendMapTheme {
                FriendMapAppRoot()
            }
        }
    }
}

@Composable
fun FriendMapAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var attemptedSilentCheck by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!attemptedSilentCheck && Firebase.auth.currentUser == null) {
            attemptedSilentCheck = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            FriendMapMainShell(
                currentUser = user,
                credentialManager = credentialManager
            )
        }
    }
}

@Composable
fun FriendMapMainShell(
    currentUser: FirebaseUser,
    credentialManager: CredentialManager
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: FriendMapDestination.MAP.route

    val viewModel: FriendMapViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FriendMapViewModel(
                    userRepository = UserRepository(db),
                    socialRepository = SocialRepository(db),
                    currentUserId = currentUser.uid
                )
            }
        }
    )

    LaunchedEffect(currentUser.uid) {
        viewModel.initializeSession(currentUser)
    }

    // Track real app foreground/background online presence
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentUser.uid) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setOnlineStatus(true)
                Lifecycle.Event.ON_STOP -> viewModel.setOnlineStatus(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val myProfileState by viewModel.myProfile.collectAsStateWithLifecycle()
    val myPrivateState by viewModel.myPrivateAccount.collectAsStateWithLifecycle()
    val friendRequestsState by viewModel.friendRequests.collectAsStateWithLifecycle()
    val acceptedFriends by viewModel.acceptedFriends.collectAsStateWithLifecycle()
    val friendProfiles by viewModel.friendProfiles.collectAsStateWithLifecycle()
    val friendLocationsState by viewModel.friendLocations.collectAsStateWithLifecycle()
    val myLiveLocation by viewModel.myLiveLocation.collectAsStateWithLifecycle()
    val groupsState by viewModel.groups.collectAsStateWithLifecycle()
    val meetupsState by viewModel.meetups.collectAsStateWithLifecycle()
    val lookupState by viewModel.lookupState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    val pendingIncomingCount = (friendRequestsState as? UiState.Success)?.data?.count {
        it.parsedStatus == FriendRequestStatus.PENDING && it.receiverUid == currentUser.uid
    } ?: 0

    fun navigateToTab(destination: FriendMapDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = NavyDeep,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            FriendMapBottomNavBar(
                currentRoute = currentRoute,
                pendingRequestsCount = pendingIncomingCount,
                onNavigate = ::navigateToTab
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = FriendMapDestination.MAP.route
            ) {
                composable(FriendMapDestination.MAP.route) {
                    MapScreen(
                        myProfileState = myProfileState,
                        friendLocationsState = friendLocationsState,
                        myLiveLocation = myLiveLocation,
                        friendProfiles = friendProfiles,
                        meetupsState = meetupsState,
                        onToggleLocationSharing = viewModel::toggleLocationSharing,
                        onSyncLocationPing = viewModel::syncLocationPing,
                        onOpenFriendsTab = { navigateToTab(FriendMapDestination.FRIENDS) }
                    )
                }

                composable(FriendMapDestination.FRIENDS.route) {
                    FriendsScreen(
                        currentUserId = currentUser.uid,
                        myProfileState = myProfileState,
                        friendRequestsState = friendRequestsState,
                        friendProfiles = friendProfiles,
                        friendLocationsState = friendLocationsState,
                        lookupState = lookupState,
                        isBusy = isBusy,
                        onSearch = viewModel::searchFriend,
                        onClearLookup = viewModel::clearLookup,
                        onSendRequest = viewModel::sendFriendRequest,
                        onRespondRequest = viewModel::respondToRequest,
                        onRemoveFriend = viewModel::removeFriend,
                        onCopiedNotice = { text ->
                            scope.launch { snackbarHostState.showSnackbar(text) }
                        }
                    )
                }

                composable(FriendMapDestination.GROUPS.route) {
                    GroupsScreen(
                        currentUserId = currentUser.uid,
                        groupsState = groupsState,
                        acceptedFriends = acceptedFriends,
                        friendProfiles = friendProfiles,
                        isBusy = isBusy,
                        onCreateGroup = viewModel::createGroup,
                        onToggleGroupVisibility = viewModel::toggleGroupVisibility,
                        onLeaveOrDeleteGroup = viewModel::leaveOrDeleteGroup
                    )
                }

                composable(FriendMapDestination.MEETUPS.route) {
                    MeetupsScreen(
                        currentUserId = currentUser.uid,
                        meetupsState = meetupsState,
                        acceptedFriends = acceptedFriends,
                        myLiveLocation = myLiveLocation,
                        isBusy = isBusy,
                        onCreateMeetup = viewModel::createMeetup,
                        onToggleRsvp = viewModel::toggleMeetupRsvp,
                        onUpdateStatus = viewModel::updateMeetupStatus,
                        onDeleteMeetup = viewModel::deleteMeetup
                    )
                }

                composable(FriendMapDestination.PROFILE.route) {
                    ProfileScreen(
                        myProfileState = myProfileState,
                        myPrivateAccountState = myPrivateState,
                        friendsCount = acceptedFriends.size,
                        groupsCount = (groupsState as? UiState.Success)?.data?.size ?: 0,
                        isBusy = isBusy,
                        onSetOnlineStatus = viewModel::setOnlineStatus,
                        onUpdateProfileDetails = viewModel::updateProfileDetails,
                        onClaimUsername = viewModel::claimNewUsername,
                        onCopiedNotice = { text ->
                            scope.launch { snackbarHostState.showSnackbar(text) }
                        },
                        onSignOutClick = {
                            performSignOut(
                                credentialManager = credentialManager,
                                scope = scope,
                                onBeforeSignOut = { viewModel.prepareSignOutCleanup() }
                            )
                        }
                    )
                }
            }
        }
    }
}
