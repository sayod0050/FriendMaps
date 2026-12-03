package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.LiveLocation
import com.example.data.model.Meetup
import com.example.data.model.MeetupStatus
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.location.LocationTracker
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GlassNavyCard
import com.example.ui.components.LeafletMapView
import com.example.ui.components.MapCameraTarget
import com.example.ui.components.StatusChip
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.FriendMapGradients
import com.example.ui.theme.NavyBase
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavySurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletGlow
import kotlinx.coroutines.launch

@Composable
fun MapScreen(
    myProfileState: UiState<UserProfile?>,
    friendLocationsState: UiState<List<LiveLocation>>,
    myLiveLocation: LiveLocation?,
    friendProfiles: List<UserProfile>,
    meetupsState: UiState<List<Meetup>>,
    onToggleLocationSharing: (enabled: Boolean, lat: Double, lng: Double, accuracy: Double, note: String) -> Unit,
    onSyncLocationPing: (lat: Double, lng: Double, accuracy: Double) -> Unit,
    onOpenFriendsTab: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val locationTracker = remember(context) { LocationTracker(context) }

    val myProfile = (myProfileState as? UiState.Success)?.data
    val friendLocations = (friendLocationsState as? UiState.Success)?.data.orEmpty()
    val friendProfilesByUid = remember(friendProfiles) { friendProfiles.associateBy { it.userId } }
    val meetups = (meetupsState as? UiState.Success)?.data
        .orEmpty()
        .filter { it.parsedStatus != MeetupStatus.ENDED }

    var hasLocationPermission by remember {
        mutableStateOf(locationTracker.hasLocationPermission())
    }
    var hasFineLocationPermission by remember {
        mutableStateOf(locationTracker.hasFineLocationPermission())
    }
    var isLocationServiceEnabled by remember {
        mutableStateOf(locationTracker.isLocationEnabled())
    }
    var gpsRefreshTick by remember { mutableIntStateOf(0) }
    var hasAutoRequestedPermission by rememberSaveable { mutableStateOf(false) }
    var pendingEnableSharing by remember { mutableStateOf(false) }
    var hasCenteredOnSelf by rememberSaveable { mutableStateOf(false) }
    var centeredAccuracy by rememberSaveable { mutableDoubleStateOf(Double.MAX_VALUE) }
    var gpsNotice by remember { mutableStateOf<String?>(null) }

    val defaultLat = 37.7749
    val defaultLng = -122.4194

    var currentCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var currentAccuracy by remember { mutableDoubleStateOf(15.0) }
    var cameraTarget by remember { mutableStateOf<MapCameraTarget?>(null) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var statusNoteInput by remember(myLiveLocation?.statusNote) {
        mutableStateOf(myLiveLocation?.statusNote.orEmpty())
    }

    val isSharingEnabled by rememberUpdatedState(myProfile?.locationSharingEnabled == true)

    DisposableEffect(lifecycleOwner, locationTracker) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val perm = locationTracker.hasLocationPermission()
                val fine = locationTracker.hasFineLocationPermission()
                val enabled = locationTracker.isLocationEnabled()
                val changed = perm != hasLocationPermission || fine != hasFineLocationPermission || enabled != isLocationServiceEnabled
                hasLocationPermission = perm
                hasFineLocationPermission = fine
                isLocationServiceEnabled = enabled
                if (changed && perm) {
                    gpsRefreshTick++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val granted = fineGranted || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        hasFineLocationPermission = fineGranted || locationTracker.hasFineLocationPermission()
        isLocationServiceEnabled = locationTracker.isLocationEnabled()
        val shouldEnableSharing = pendingEnableSharing
        pendingEnableSharing = false

        if (granted) {
            gpsNotice = null
            gpsRefreshTick++
            scope.launch {
                val loc = locationTracker.getLastKnownOrCurrentLocation()
                if (loc != null) {
                    val lat = loc.latitude
                    val lng = loc.longitude
                    val acc = if (loc.hasAccuracy()) loc.accuracy.toDouble() else 25.0
                    currentCoords = lat to lng
                    currentAccuracy = acc
                    cameraTarget = MapCameraTarget(lat, lng, 15.0)
                    hasCenteredOnSelf = true
                    centeredAccuracy = acc
                    if (shouldEnableSharing && myProfile != null) {
                        onToggleLocationSharing(true, lat, lng, acc, statusNoteInput)
                    }
                } else if (!locationTracker.isLocationEnabled()) {
                    gpsNotice = "Turn on device Location (GPS) to show your real position."
                } else {
                    gpsNotice = "Waiting for GPS signal..."
                }
            }
        } else {
            gpsNotice = "Location permission denied. Enable it to show your real location."
        }
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission && !hasAutoRequestedPermission) {
            hasAutoRequestedPermission = true
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(hasLocationPermission, hasFineLocationPermission, gpsRefreshTick) {
        if (!hasLocationPermission) return@LaunchedEffect
        isLocationServiceEnabled = locationTracker.isLocationEnabled()
        if (!isLocationServiceEnabled) {
            gpsNotice = "Device Location (GPS) is turned off."
        } else {
            gpsNotice = null
        }

        val initial = locationTracker.getLastKnownOrCurrentLocation()
        if (initial != null) {
            val acc = if (initial.hasAccuracy()) initial.accuracy.toDouble() else 25.0
            currentCoords = initial.latitude to initial.longitude
            currentAccuracy = acc
            gpsNotice = null
            if (!hasCenteredOnSelf || (centeredAccuracy > 80.0 && acc <= 45.0)) {
                cameraTarget = MapCameraTarget(initial.latitude, initial.longitude, 15.0)
                hasCenteredOnSelf = true
                centeredAccuracy = acc
            }
            if (isSharingEnabled) {
                onSyncLocationPing(initial.latitude, initial.longitude, acc)
            }
        } else if (isLocationServiceEnabled) {
            gpsNotice = "Acquiring your GPS fix..."
        }

        locationTracker.observeLocationUpdates(5_000L).collect { loc ->
            val acc = if (loc.hasAccuracy()) loc.accuracy.toDouble() else 25.0
            if (currentCoords != null && currentAccuracy <= 45.0 && acc > 150.0) {
                return@collect
            }
            currentCoords = loc.latitude to loc.longitude
            currentAccuracy = acc
            gpsNotice = null
            if (!hasCenteredOnSelf || (centeredAccuracy > 80.0 && acc <= 45.0)) {
                cameraTarget = MapCameraTarget(loc.latitude, loc.longitude, 15.0)
                hasCenteredOnSelf = true
                centeredAccuracy = acc
            }
            if (isSharingEnabled) {
                onSyncLocationPing(loc.latitude, loc.longitude, acc)
            }
        }
    }

    val selfCoord = remember(currentCoords, myProfile?.locationSharingEnabled, myLiveLocation) {
        currentCoords ?: if (myProfile?.locationSharingEnabled == true && myLiveLocation != null) {
            myLiveLocation.latitude to myLiveLocation.longitude
        } else {
            null
        }
    }

    val onlineFriendsCount = friendProfiles.count { it.online }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
    ) {
        LeafletMapView(
            modifier = Modifier
                .fillMaxSize()
                .testTag("friendmap_leaflet_map"),
            initialLatitude = selfCoord?.first ?: friendLocations.firstOrNull()?.latitude ?: defaultLat,
            initialLongitude = selfCoord?.second ?: friendLocations.firstOrNull()?.longitude ?: defaultLng,
            initialZoom = 12.0,
            selfLocation = selfCoord,
            selfAccuracyMeters = if (currentCoords != null) currentAccuracy else null,
            myProfile = myProfile,
            myStatusNote = statusNoteInput,
            friendLocations = friendLocations,
            friendProfilesByUid = friendProfilesByUid,
            meetups = meetups,
            cameraTarget = cameraTarget
        )

        // Top floating control HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            GlassNavyCard(
                containerColor = NavyBase.copy(alpha = 0.92f),
                borderColor = if (myProfile?.locationSharingEnabled == true) ElectricBlue.copy(alpha = 0.65f) else NavyBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(FriendMapGradients.BluePurple),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (myProfile?.locationSharingEnabled == true) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = stringResource(R.string.cd_location_sharing_status),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "FriendMap Live",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (myProfile?.locationSharingEnabled == true) {
                                    "Sharing live • $onlineFriendsCount friends online"
                                } else {
                                    "Location paused • $onlineFriendsCount friends online"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (myProfile?.locationSharingEnabled == true) EmeraldOnline else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (myProfile?.locationSharingEnabled == true) {
                            IconButton(
                                onClick = { showNoteDialog = true },
                                modifier = Modifier.testTag("edit_status_note_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EditLocationAlt,
                                    contentDescription = "Edit live status note",
                                    tint = ElectricBlue
                                )
                            }
                        }
                        Switch(
                            checked = myProfile?.locationSharingEnabled == true,
                            modifier = Modifier.testTag("live_sharing_switch"),
                            onCheckedChange = { wantEnable ->
                                if (wantEnable) {
                                    if (!hasLocationPermission) {
                                        pendingEnableSharing = true
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    } else {
                                        scope.launch {
                                            val loc = locationTracker.getLastKnownOrCurrentLocation()
                                            val lat = loc?.latitude ?: currentCoords?.first
                                            val lng = loc?.longitude ?: currentCoords?.second
                                            val acc = loc?.accuracy?.toDouble() ?: currentAccuracy
                                            if (lat != null && lng != null) {
                                                currentCoords = lat to lng
                                                currentAccuracy = acc
                                                gpsNotice = null
                                                onToggleLocationSharing(true, lat, lng, acc, statusNoteInput)
                                                cameraTarget = MapCameraTarget(lat, lng, 15.0)
                                                hasCenteredOnSelf = true
                                            } else {
                                                gpsNotice = if (!locationTracker.isLocationEnabled()) {
                                                    "Turn on device Location (GPS) before sharing live."
                                                } else {
                                                    "Still acquiring GPS fix — try again in a moment."
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    val fallbackLat = currentCoords?.first ?: myLiveLocation?.latitude ?: defaultLat
                                    val fallbackLng = currentCoords?.second ?: myLiveLocation?.longitude ?: defaultLng
                                    onToggleLocationSharing(false, fallbackLat, fallbackLng, currentAccuracy, statusNoteInput)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ElectricBlue,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = NavyElevated
                            )
                        )
                    }
                }
            }

            if (!hasLocationPermission || !isLocationServiceEnabled || !hasFineLocationPermission || (gpsNotice != null && currentCoords == null)) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NavyBase.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, NavyBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                !hasLocationPermission -> "Allow Location permission to see your real position."
                                !isLocationServiceEnabled -> "Device GPS is off. Turn on Location to see yourself."
                                !hasFineLocationPermission -> "Approximate location is active (~km range). Enable Precise GPS."
                                else -> gpsNotice ?: "Acquiring GPS fix..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        if (!hasLocationPermission) {
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    pendingEnableSharing = false
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            ) {
                                Text("Allow", color = ElectricBlue)
                            }
                        } else if (!isLocationServiceEnabled) {
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                }
                            ) {
                                Text("Settings", color = ElectricBlue)
                            }
                        } else if (!hasFineLocationPermission) {
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    val intent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                    context.startActivity(intent)
                                }
                            ) {
                                Text("Precise", color = ElectricBlue)
                            }
                        }
                    }
                }
            }
        }

        // Recenter FAB & Bottom Live Friends / Meetups Carousel
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    onClick = {
                        if (!hasLocationPermission) {
                            pendingEnableSharing = false
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else if (!locationTracker.isLocationEnabled()) {
                            isLocationServiceEnabled = false
                            gpsNotice = "Device GPS is off. Turn on Location to center on yourself."
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        } else {
                            scope.launch {
                                val loc = locationTracker.getLastKnownOrCurrentLocation()
                                val targetLat = loc?.latitude ?: currentCoords?.first
                                val targetLng = loc?.longitude ?: currentCoords?.second
                                if (targetLat != null && targetLng != null) {
                                    currentCoords = targetLat to targetLng
                                    if (loc != null) currentAccuracy = loc.accuracy.toDouble()
                                    gpsNotice = null
                                    cameraTarget = MapCameraTarget(targetLat, targetLng, 15.0)
                                    hasCenteredOnSelf = true
                                } else {
                                    gpsNotice = "Waiting for GPS signal..."
                                    gpsRefreshTick++
                                }
                            }
                        }
                    },
                    shape = CircleShape,
                    color = NavyBase.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, NavyBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("recenter_map_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.MyLocation,
                            contentDescription = "Center map on my location",
                            tint = ElectricBlue
                        )
                    }
                }
            }

            if (friendLocations.isEmpty() && meetups.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = NavyBase.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, NavyBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.People,
                                contentDescription = null,
                                tint = VioletGlow,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "No friends sharing live yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Add friends by FriendMap ID, @username, or QR.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = onOpenFriendsTab) {
                            Text("Friends", color = ElectricBlue)
                        }
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(friendLocations, key = { it.userId }) { loc ->
                        val profile = friendProfilesByUid[loc.userId]
                        GlassNavyCard(
                            containerColor = NavyBase.copy(alpha = 0.94f),
                            borderColor = VioletGlow.copy(alpha = 0.45f),
                            modifier = Modifier.width(230.dp),
                            onClick = {
                                cameraTarget = MapCameraTarget(loc.latitude, loc.longitude, 15.5)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AvatarBadge(
                                    displayName = loc.displayName,
                                    accentHex = profile?.avatarColorHex ?: "#8B5CF6",
                                    online = profile?.online ?: true,
                                    size = 38.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = loc.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${loc.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1
                                    )
                                }
                                StatusChip(label = "LIVE", color = EmeraldOnline)
                            }
                            if (loc.statusNote.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = loc.statusNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanSignal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    items(meetups, key = { "meetup_${it.id}" }) { meetup ->
                        GlassNavyCard(
                            containerColor = NavyBase.copy(alpha = 0.94f),
                            borderColor = CyanSignal.copy(alpha = 0.45f),
                            modifier = Modifier.width(230.dp),
                            onClick = {
                                cameraTarget = MapCameraTarget(meetup.latitude, meetup.longitude, 15.5)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(CyanSignal.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.EventAvailable,
                                        contentDescription = meetup.title,
                                        tint = CyanSignal,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = meetup.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = meetup.placeName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "${meetup.scheduledTimeText} • ${meetup.attendingUids.size} going",
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricBlue,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            containerColor = NavySurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Live Status Note") },
            text = {
                Column {
                    Text(
                        text = "Share what you're up to with accepted friends viewing your live pin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = statusNoteInput,
                        onValueChange = { if (it.length <= 80) statusNoteInput = it },
                        label = { Text("Status note (max 80 chars)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val lat = currentCoords?.first ?: myLiveLocation?.latitude ?: defaultLat
                        val lng = currentCoords?.second ?: myLiveLocation?.longitude ?: defaultLng
                        onToggleLocationSharing(true, lat, lng, currentAccuracy, statusNoteInput)
                        showNoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                ) {
                    Text("Save Note")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
