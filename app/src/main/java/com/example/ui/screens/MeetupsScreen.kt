package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.FriendRequest
import com.example.data.model.LiveLocation
import com.example.data.model.Meetup
import com.example.data.model.MeetupStatus
import com.example.data.model.UiState
import com.example.location.LocationTracker
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FriendMapHeader
import com.example.ui.components.GlassNavyCard
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavySurface
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletGlow
import kotlinx.coroutines.launch

@Composable
fun MeetupsScreen(
    currentUserId: String,
    meetupsState: UiState<List<Meetup>>,
    acceptedFriends: List<FriendRequest>,
    myLiveLocation: LiveLocation?,
    isBusy: Boolean,
    onCreateMeetup: (
        title: String,
        placeName: String,
        notes: String,
        lat: Double,
        lng: Double,
        scheduledTimeText: String,
        invitedFriendUids: List<String>
    ) -> Unit,
    onToggleRsvp: (Meetup) -> Unit,
    onUpdateStatus: (meetupId: String, MeetupStatus) -> Unit,
    onDeleteMeetup: (meetupId: String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            val activeCount = (meetupsState as? UiState.Success)?.data
                ?.count { it.parsedStatus != MeetupStatus.ENDED } ?: 0
            FriendMapHeader(
                title = "Meetups",
                subtitle = "$activeCount active or upcoming plans"
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (meetupsState) {
                    UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = ElectricBlue)
                            }
                        }
                    }
                    is UiState.Error -> {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.EventAvailable,
                                title = "Could not load meetups",
                                message = meetupsState.message
                            )
                        }
                    }
                    is UiState.Success -> {
                        if (meetupsState.data.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Filled.EventAvailable,
                                    title = "No meetups scheduled",
                                    message = "Drop a meetup pin and invite accepted friends to hang out.",
                                    actionLabel = "Plan Meetup",
                                    onAction = { showCreateDialog = true }
                                )
                            }
                        } else {
                            items(meetupsState.data, key = { it.id }) { meetup ->
                                val status = meetup.parsedStatus
                                val isHost = meetup.hostUid == currentUserId
                                val isGoing = currentUserId in meetup.attendingUids
                                val statusColor = when (status) {
                                    MeetupStatus.UPCOMING -> ElectricBlue
                                    MeetupStatus.ACTIVE -> EmeraldOnline
                                    MeetupStatus.ENDED -> TextMuted
                                }

                                GlassNavyCard(
                                    borderColor = if (status == MeetupStatus.ACTIVE) EmeraldOnline.copy(alpha = 0.55f) else NavyBorder
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = meetup.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Hosted by ${if (isHost) "You" else meetup.hostDisplayName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                        StatusChip(label = status.name, color = statusColor)
                                    }

                                    Spacer(Modifier.height(10.dp))

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.LocationOn,
                                            contentDescription = null,
                                            tint = CyanSignal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = meetup.placeName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Schedule,
                                            contentDescription = null,
                                            tint = VioletGlow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "${meetup.scheduledTimeText} • ${meetup.attendingUids.size}/${meetup.invitedUids.size} going",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }

                                    if (meetup.notes.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = meetup.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }

                                    if (status != MeetupStatus.ENDED || isHost) {
                                        Spacer(Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (status != MeetupStatus.ENDED) {
                                                Button(
                                                    onClick = { onToggleRsvp(meetup) },
                                                    enabled = !isBusy,
                                                    modifier = Modifier.weight(1f),
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = if (isGoing) EmeraldOnline.copy(alpha = 0.22f) else ElectricBlue
                                                    )
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = null,
                                                        tint = if (isGoing) EmeraldOnline else Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = if (isGoing) "Going" else "RSVP Going",
                                                        color = if (isGoing) EmeraldOnline else Color.White
                                                    )
                                                }
                                            }

                                            if (isHost && status == MeetupStatus.UPCOMING) {
                                                OutlinedButton(
                                                    onClick = { onUpdateStatus(meetup.id, MeetupStatus.ACTIVE) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.6f))
                                                ) {
                                                    Text("Start", color = EmeraldOnline)
                                                }
                                            }
                                            if (isHost && status == MeetupStatus.ACTIVE) {
                                                OutlinedButton(
                                                    onClick = { onUpdateStatus(meetup.id, MeetupStatus.ENDED) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(1.dp, AmberPending.copy(alpha = 0.6f))
                                                ) {
                                                    Text("End", color = AmberPending)
                                                }
                                            }
                                            if (isHost) {
                                                IconButton(onClick = { onDeleteMeetup(meetup.id) }) {
                                                    Icon(
                                                        imageVector = Icons.Filled.DeleteOutline,
                                                        contentDescription = "Delete meetup",
                                                        tint = RoseAlert
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = VioletGlow,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("create_meetup_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Plan new meetup")
        }
    }

    if (showCreateDialog) {
        CreateMeetupDialog(
            currentUserId = currentUserId,
            acceptedFriends = acceptedFriends,
            myLiveLocation = myLiveLocation,
            onDismiss = { showCreateDialog = false },
            onCreate = { title, place, notes, lat, lng, timeText, invited ->
                onCreateMeetup(title, place, notes, lat, lng, timeText, invited)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun CreateMeetupDialog(
    currentUserId: String,
    acceptedFriends: List<FriendRequest>,
    myLiveLocation: LiveLocation?,
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        placeName: String,
        notes: String,
        lat: Double,
        lng: Double,
        scheduledTimeText: String,
        invitedFriendUids: List<String>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tracker = remember(context) { LocationTracker(context) }

    var title by remember { mutableStateOf("") }
    var placeName by remember { mutableStateOf("") }
    var timeText by remember { mutableStateOf("Tonight, 8:00 PM") }
    var notes by remember { mutableStateOf("") }
    var lat by remember { mutableDoubleStateOf(myLiveLocation?.latitude ?: 37.7749) }
    var lng by remember { mutableDoubleStateOf(myLiveLocation?.longitude ?: -122.4194) }
    var coordLabel by remember { mutableStateOf("Using default map pin") }
    val selectedFriendUids = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurface,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Plan a Meetup") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 60) title = it },
                    label = { Text("Meetup Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = placeName,
                    onValueChange = { if (it.length <= 80) placeName = it },
                    label = { Text("Place / Spot") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeText,
                    onValueChange = { if (it.length <= 40) timeText = it },
                    label = { Text("When") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 200) notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = coordLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanSignal,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED ||
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                scope.launch {
                                    val loc = tracker.getLastKnownOrCurrentLocation()
                                    if (loc != null) {
                                        lat = loc.latitude
                                        lng = loc.longitude
                                        coordLabel = "Pin set to current GPS"
                                    } else {
                                        coordLabel = "GPS unavailable; using map pin"
                                    }
                                }
                            } else {
                                coordLabel = "Grant GPS on Map tab first"
                            }
                        }
                    ) {
                        Text("Use My GPS", color = ElectricBlue)
                    }
                }

                if (acceptedFriends.isNotEmpty()) {
                    Text("Invite Friends", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    acceptedFriends.forEach { friend ->
                        val uid = friend.friendUidFor(currentUserId)
                        val checked = uid in selectedFriendUids
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (checked) selectedFriendUids.remove(uid)
                                    else selectedFriendUids.add(uid)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedFriendUids.add(uid) else selectedFriendUids.remove(uid)
                                },
                                colors = CheckboxDefaults.colors(checkedColor = VioletGlow)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${friend.friendDisplayNameFor(currentUserId)} (@${friend.friendUsernameFor(currentUserId)})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(title, placeName, notes, lat, lng, timeText, selectedFriendUids.toList())
                },
                enabled = title.trim().isNotEmpty() && placeName.trim().isNotEmpty() && timeText.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = VioletGlow)
            ) {
                Text("Create Meetup")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
