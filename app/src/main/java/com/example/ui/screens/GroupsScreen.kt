package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Groups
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FriendGroup
import com.example.data.model.FriendRequest
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FriendMapHeader
import com.example.ui.components.GlassNavyCard
import com.example.ui.components.StatusChip
import com.example.ui.components.parseHexColor
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavySurface
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletGlow

@Composable
fun GroupsScreen(
    currentUserId: String,
    groupsState: UiState<List<FriendGroup>>,
    acceptedFriends: List<FriendRequest>,
    friendProfiles: List<UserProfile>,
    isBusy: Boolean,
    onCreateGroup: (name: String, desc: String, memberUids: List<String>, accentHex: String, visible: Boolean) -> Unit,
    onToggleGroupVisibility: (groupId: String, visible: Boolean) -> Unit,
    onLeaveOrDeleteGroup: (FriendGroup) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    val profileByUid = friendProfiles.associateBy { it.userId }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            val count = (groupsState as? UiState.Success)?.data?.size ?: 0
            FriendMapHeader(
                title = "Groups",
                subtitle = "$count private friend circles"
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (groupsState) {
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
                                icon = Icons.Filled.Groups,
                                title = "Unable to load groups",
                                message = groupsState.message
                            )
                        }
                    }
                    is UiState.Success -> {
                        if (groupsState.data.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Filled.Groups,
                                    title = "No friend groups yet",
                                    message = "Create a circle for your close crew, classmates, or weekend squad.",
                                    actionLabel = "Create Group",
                                    onAction = { showCreateDialog = true }
                                )
                            }
                        } else {
                            items(groupsState.data, key = { it.id }) { group ->
                                val accent = parseHexColor(group.accentHex, VioletGlow)
                                val isOwner = group.ownerUid == currentUserId
                                val onlineCount = group.memberUids.count { uid ->
                                    uid == currentUserId || profileByUid[uid]?.online == true
                                }

                                GlassNavyCard(borderColor = accent.copy(alpha = 0.5f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(accent.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Groups,
                                                contentDescription = group.name,
                                                tint = accent
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = group.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (group.description.isNotBlank()) {
                                                Text(
                                                    text = group.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onLeaveOrDeleteGroup(group) },
                                            enabled = !isBusy
                                        ) {
                                            Icon(
                                                imageVector = if (isOwner) Icons.Filled.DeleteOutline else Icons.Filled.ExitToApp,
                                                contentDescription = if (isOwner) "Delete group" else "Leave group",
                                                tint = if (isOwner) RoseAlert else TextSecondary
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(12.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            StatusChip(
                                                label = "${group.memberUids.size} MEMBERS",
                                                color = accent
                                            )
                                            StatusChip(
                                                label = "$onlineCount ONLINE",
                                                color = EmeraldOnline
                                            )
                                        }

                                        if (isOwner) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "Map",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = TextSecondary
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Switch(
                                                    checked = group.locationSharingVisible,
                                                    onCheckedChange = { onToggleGroupVisibility(group.id, it) },
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = Color.White,
                                                        checkedTrackColor = accent
                                                    )
                                                )
                                            }
                                        } else {
                                            StatusChip(
                                                label = if (group.locationSharingVisible) "MAP ON" else "MAP OFF",
                                                color = if (group.locationSharingVisible) CyanSignal else TextMuted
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

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = ElectricBlue,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("create_group_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Create new group")
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            currentUserId = currentUserId,
            acceptedFriends = acceptedFriends,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, desc, members, accentHex, visible ->
                onCreateGroup(name, desc, members, accentHex, visible)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun CreateGroupDialog(
    currentUserId: String,
    acceptedFriends: List<FriendRequest>,
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String, memberUids: List<String>, accentHex: String, visible: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(true) }
    val palette = listOf("#3B82F6", "#6366F1", "#8B5CF6", "#06B6D4", "#10B981")
    var selectedHex by remember { mutableStateOf(palette.first()) }
    val selectedFriendUids = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurface,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Create Friend Group") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 50) name = it },
                    label = { Text("Group Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 160) description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Accent Color", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    palette.forEach { hex ->
                        val color = parseHexColor(hex)
                        Surface(
                            onClick = { selectedHex = hex },
                            shape = CircleShape,
                            color = color,
                            border = if (selectedHex == hex) BorderStroke(2.5.dp, Color.White) else null,
                            modifier = Modifier.size(30.dp)
                        ) {}
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Visible on shared map", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Switch(
                        checked = visible,
                        onCheckedChange = { visible = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricBlue)
                    )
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
                                colors = CheckboxDefaults.colors(checkedColor = ElectricBlue)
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
                    onCreate(name, description, selectedFriendUids.toList(), selectedHex, visible)
                },
                enabled = name.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
