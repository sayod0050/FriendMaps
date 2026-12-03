package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FriendRequest
import com.example.data.model.FriendRequestStatus
import com.example.data.model.LiveLocation
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.AvatarBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FriendMapHeader
import com.example.ui.components.FriendMapQrDialog
import com.example.ui.components.GlassNavyCard
import com.example.ui.components.StatusChip
import com.example.ui.components.launchFriendMapQrScanner
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.FriendMapGradients
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavySurface
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletGlow
import com.example.ui.viewmodel.LookupState

@Composable
fun FriendsScreen(
    currentUserId: String,
    myProfileState: UiState<UserProfile?>,
    friendRequestsState: UiState<List<FriendRequest>>,
    friendProfiles: List<UserProfile>,
    friendLocationsState: UiState<List<LiveLocation>>,
    lookupState: LookupState,
    isBusy: Boolean,
    onSearch: (String) -> Unit,
    onClearLookup: () -> Unit,
    onSendRequest: (UserProfile) -> Unit,
    onRespondRequest: (requestId: String, accept: Boolean) -> Unit,
    onRemoveFriend: (requestId: String) -> Unit,
    onCopiedNotice: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var searchInput by remember { mutableStateOf("") }
    var confirmRemoveFriend by remember { mutableStateOf<FriendRequest?>(null) }
    var showMyQrDialog by remember { mutableStateOf(false) }

    val myProfile = (myProfileState as? UiState.Success)?.data
    val allRequests = (friendRequestsState as? UiState.Success)?.data.orEmpty()
    val liveLocByUid = ((friendLocationsState as? UiState.Success)?.data.orEmpty()).associateBy { it.userId }
    val profileByUid = friendProfiles.associateBy { it.userId }

    val incomingPending = allRequests.filter {
        it.parsedStatus == FriendRequestStatus.PENDING && it.receiverUid == currentUserId
    }
    val outgoingPending = allRequests.filter {
        it.parsedStatus == FriendRequestStatus.PENDING && it.senderUid == currentUserId
    }
    val accepted = allRequests.filter { it.parsedStatus == FriendRequestStatus.ACCEPTED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
            .statusBarsPadding()
    ) {
        FriendMapHeader(
            title = "Friends",
            subtitle = "${accepted.size} connected • ${incomingPending.size} pending",
            trailing = {
                if (myProfile != null) {
                    Surface(
                        onClick = {
                            clipboard.setText(AnnotatedString(myProfile.friendMapId))
                            onCopiedNotice("Copied ${myProfile.friendMapId}")
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = NavySurface,
                        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("copy_friendmap_id_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = myProfile.friendMapId,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy FriendMap ID",
                                tint = ElectricBlue,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Find Friend Card
            item {
                GlassNavyCard(borderColor = ElectricBlue.copy(alpha = 0.4f)) {
                    Text(
                        text = "Add Friend by @Username, ID, or QR",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Share your code (${myProfile?.friendMapId ?: "..."}) or scan a friend's QR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchInput,
                            onValueChange = {
                                searchInput = it
                                if (it.isBlank()) onClearLookup()
                            },
                            placeholder = { Text("@username or FM-XXXXXX", color = TextMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearch(searchInput) }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("friend_search_input"),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricBlue,
                                unfocusedBorderColor = NavyBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = NavyElevated,
                                unfocusedContainerColor = NavyElevated
                            )
                        )
                        Button(
                            onClick = { onSearch(searchInput) },
                            enabled = searchInput.isNotBlank() && lookupState !is LookupState.Searching,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("friend_search_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search friend"
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (myProfile != null) showMyQrDialog = true },
                            enabled = myProfile != null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("show_my_qr_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NavyBorder)
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("My QR", color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                launchFriendMapQrScanner(
                                    context = context,
                                    onScannedIdentifier = { scanned ->
                                        searchInput = scanned
                                        onSearch(scanned)
                                    },
                                    onError = onCopiedNotice
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scan_qr_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.55f))
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = VioletGlow, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan QR", color = TextPrimary)
                        }
                    }

                    AnimatedVisibility(visible = lookupState !is LookupState.Idle) {
                        Spacer(Modifier.height(12.dp))
                        when (lookupState) {
                            LookupState.Idle -> Unit
                            LookupState.Searching -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text("Searching FriendMap registry...", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                            }
                            is LookupState.NotFound -> {
                                Text(
                                    text = "No FriendMap user found matching \"${lookupState.query}\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberPending,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            is LookupState.Error -> {
                                Text(
                                    text = lookupState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RoseAlert,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            is LookupState.Found -> {
                                val found = lookupState.profile
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = NavyElevated,
                                    border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AvatarBadge(
                                            displayName = found.displayName,
                                            accentHex = found.avatarColorHex,
                                            online = found.online,
                                            size = 44.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = found.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "@${found.username} • ${found.friendMapId}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                        if (found.userId == currentUserId) {
                                            StatusChip(label = "YOU", color = CyanSignal)
                                        } else {
                                            Button(
                                                onClick = { onSendRequest(found) },
                                                enabled = !isBusy,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = VioletGlow),
                                                modifier = Modifier.testTag("send_friend_request_button")
                                            ) {
                                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Add")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Incoming Friend Requests
            if (incomingPending.isNotEmpty()) {
                item {
                    Text(
                        text = "Incoming Requests (${incomingPending.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = VioletGlow
                    )
                }
                items(incomingPending, key = { "in_${it.id}" }) { req ->
                    GlassNavyCard(borderColor = VioletGlow.copy(alpha = 0.45f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AvatarBadge(
                                displayName = req.senderDisplayName,
                                accentHex = "#8B5CF6",
                                online = true,
                                showStatusDot = false
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = req.senderDisplayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "@${req.senderUsername} • ${req.senderFriendMapId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onRespondRequest(req.id, false) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NavyBorder)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Decline", color = TextSecondary)
                            }
                            Button(
                                onClick = { onRespondRequest(req.id, true) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline)
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Accept", color = Color.White)
                            }
                        }
                    }
                }
            }

            // Outgoing Pending Requests
            if (outgoingPending.isNotEmpty()) {
                item {
                    Text(
                        text = "Sent Requests (${outgoingPending.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary
                    )
                }
                items(outgoingPending, key = { "out_${it.id}" }) { req ->
                    GlassNavyCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = req.receiverDisplayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "@${req.receiverUsername} • ${req.receiverFriendMapId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            StatusChip(label = "PENDING", color = AmberPending)
                        }
                    }
                }
            }

            // Accepted Friends
            item {
                Text(
                    text = "Accepted Friends (${accepted.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }

            when (friendRequestsState) {
                UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = ElectricBlue)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.People,
                            title = "Could not load friends",
                            message = friendRequestsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    if (accepted.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.People,
                                title = "No friends connected yet",
                                message = "Search by @username or share your FriendMap ID (${myProfile?.friendMapId ?: "..."}) to connect."
                            )
                        }
                    } else {
                        items(accepted, key = { "acc_${it.id}" }) { friendship ->
                            val friendUid = friendship.friendUidFor(currentUserId)
                            val liveProfile = profileByUid[friendUid]
                            val liveLoc = liveLocByUid[friendUid]
                            val displayName = liveProfile?.displayName ?: friendship.friendDisplayNameFor(currentUserId)
                            val username = liveProfile?.username ?: friendship.friendUsernameFor(currentUserId)
                            val code = liveProfile?.friendMapId ?: friendship.friendCodeFor(currentUserId)
                            val isOnline = liveProfile?.online == true
                            val isSharing = liveLoc?.sharingActive == true

                            GlassNavyCard(
                                borderColor = if (isOnline) EmeraldOnline.copy(alpha = 0.4f) else NavyBorder
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarBadge(
                                        displayName = displayName,
                                        accentHex = liveProfile?.avatarColorHex ?: "#3B82F6",
                                        online = isOnline,
                                        size = 48.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "@$username • $code",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StatusChip(
                                                label = if (isOnline) "ONLINE" else "OFFLINE",
                                                color = if (isOnline) EmeraldOnline else TextMuted
                                            )
                                            if (isSharing) {
                                                StatusChip(label = "SHARING LIVE", color = CyanSignal)
                                            }
                                        }
                                    }
                                    IconButton(onClick = { confirmRemoveFriend = friendship }) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Remove friend $displayName",
                                            tint = TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    confirmRemoveFriend?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmRemoveFriend = null },
            containerColor = NavySurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Remove Friend") },
            text = {
                Text("Remove ${target.friendDisplayNameFor(currentUserId)} (@${target.friendUsernameFor(currentUserId)}) from your FriendMap connections?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveFriend(target.id)
                        confirmRemoveFriend = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAlert)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveFriend = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showMyQrDialog && myProfile != null) {
        FriendMapQrDialog(
            profile = myProfile,
            onDismiss = { showMyQrDialog = false },
            onCopyCode = {
                clipboard.setText(AnnotatedString(myProfile.friendMapId))
                onCopiedNotice("Copied ${myProfile.friendMapId}")
            }
        )
    }
}
