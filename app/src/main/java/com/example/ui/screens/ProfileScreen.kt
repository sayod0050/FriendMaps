package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.UiState
import com.example.data.model.UserPrivateAccount
import com.example.data.model.UserProfile
import com.example.data.repository.UserRepository
import com.example.ui.components.AvatarBadge
import com.example.ui.components.FriendMapHeader
import com.example.ui.components.FriendMapQrDialog
import com.example.ui.components.GlassNavyCard
import com.example.ui.components.StatusChip
import com.example.ui.components.parseHexColor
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

@Composable
fun ProfileScreen(
    myProfileState: UiState<UserProfile?>,
    myPrivateAccountState: UiState<UserPrivateAccount?>,
    friendsCount: Int,
    groupsCount: Int,
    isBusy: Boolean,
    onSetOnlineStatus: (Boolean) -> Unit,
    onUpdateProfileDetails: (displayName: String, bio: String, avatarColorHex: String, shareWithGroupsOnly: Boolean) -> Unit,
    onClaimUsername: (String) -> Unit,
    onCopiedNotice: (String) -> Unit,
    onSignOutClick: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val profile = (myProfileState as? UiState.Success)?.data
    val privateAccount = (myPrivateAccountState as? UiState.Success)?.data

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showUsernameDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
            .statusBarsPadding()
    ) {
        FriendMapHeader(
            title = "Profile",
            subtitle = "Identity, FriendMap ID & privacy"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (myProfileState is UiState.Loading) {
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
            } else if (profile != null) {
                item {
                    GlassNavyCard(borderColor = ElectricBlue.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarBadge(
                                displayName = profile.displayName,
                                accentHex = profile.avatarColorHex,
                                online = profile.online,
                                size = 64.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "@${profile.username}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ElectricBlue
                                )
                                if (privateAccount?.email?.isNotBlank() == true) {
                                    Text(
                                        text = privateAccount.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        if (profile.bio.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = profile.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        // Unique FriendMap ID badge
                        Surface(
                            onClick = {
                                clipboard.setText(AnnotatedString(profile.friendMapId))
                                onCopiedNotice("Copied ${profile.friendMapId}")
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = NavyDeep,
                            border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_copy_id_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "UNIQUE FRIENDMAP ID",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextMuted
                                    )
                                    Text(
                                        text = profile.friendMapId,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = VioletGlow
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { showQrDialog = true }) {
                                        Icon(
                                            imageVector = Icons.Filled.QrCode2,
                                            contentDescription = "Show FriendMap QR code",
                                            tint = ElectricBlue
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copy FriendMap ID",
                                        tint = VioletGlow
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showEditProfileDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("edit_profile_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NavyBorder)
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Edit Profile", color = TextPrimary)
                            }
                            OutlinedButton(
                                onClick = { showUsernameDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("change_username_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NavyBorder)
                            ) {
                                Icon(Icons.Filled.AlternateEmail, contentDescription = null, tint = VioletGlow, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Username", color = TextPrimary)
                            }
                        }
                    }
                }

                // Quick Stats
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassNavyCard(modifier = Modifier.weight(1f)) {
                            Text("FRIENDS", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                            Spacer(Modifier.height(4.dp))
                            Text("$friendsCount", style = MaterialTheme.typography.headlineMedium, color = ElectricBlue)
                        }
                        GlassNavyCard(modifier = Modifier.weight(1f)) {
                            Text("GROUPS", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                            Spacer(Modifier.height(4.dp))
                            Text("$groupsCount", style = MaterialTheme.typography.headlineMedium, color = VioletGlow)
                        }
                    }
                }

                // Presence & Privacy Controls
                item {
                    GlassNavyCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Online Status", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    text = if (profile.online) "Friends see you as online" else "Appear offline to friends",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = profile.online,
                                onCheckedChange = onSetOnlineStatus,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = EmeraldOnline
                                )
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = CyanSignal, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Live Map Sharing", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            }
                            StatusChip(
                                label = if (profile.locationSharingEnabled) "ACTIVE" else "PAUSED",
                                color = if (profile.locationSharingEnabled) EmeraldOnline else TextMuted
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, tint = VioletGlow, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Groups-Only Mode", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            }
                            Switch(
                                checked = privateAccount?.shareWithGroupsOnly == true,
                                onCheckedChange = { checked ->
                                    onUpdateProfileDetails(
                                        profile.displayName,
                                        profile.bio,
                                        profile.avatarColorHex,
                                        checked
                                    )
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = VioletGlow
                                )
                            )
                        }
                    }
                }
            }

            // Sign Out & S&S Branding Footer
            item {
                OutlinedButton(
                    onClick = onSignOutClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = RoseAlert,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", color = RoseAlert, style = MaterialTheme.typography.titleSmall)
                }

                Spacer(Modifier.height(18.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.app_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricBlue,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.app_developer_credit),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showEditProfileDialog && profile != null) {
        var nameInput by remember { mutableStateOf(profile.displayName) }
        var bioInput by remember { mutableStateOf(profile.bio) }
        var colorInput by remember { mutableStateOf(profile.avatarColorHex) }

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = NavySurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 50) nameInput = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bioInput,
                        onValueChange = { if (it.length <= 160) bioInput = it },
                        label = { Text("Bio") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Avatar Ring Color", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        UserRepository.AVATAR_COLORS.forEach { hex ->
                            Surface(
                                onClick = { colorInput = hex },
                                shape = CircleShape,
                                color = parseHexColor(hex),
                                border = if (colorInput == hex) BorderStroke(2.5.dp, Color.White) else null,
                                modifier = Modifier.size(30.dp)
                            ) {}
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfileDetails(
                            nameInput,
                            bioInput,
                            colorInput,
                            privateAccount?.shareWithGroupsOnly == true
                        )
                        showEditProfileDialog = false
                    },
                    enabled = nameInput.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showUsernameDialog && profile != null) {
        var usernameInput by remember { mutableStateOf(profile.username) }
        val isValid = UserRepository.USERNAME_REGEX.matches(usernameInput.trim().lowercase())

        AlertDialog(
            onDismissRequest = { showUsernameDialog = false },
            containerColor = NavySurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Claim Unique Username") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "3–24 characters using lowercase letters, numbers, or underscores.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it.lowercase() },
                        label = { Text("Username") },
                        prefix = { Text("@") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClaimUsername(usernameInput)
                        showUsernameDialog = false
                    },
                    enabled = isValid,
                    colors = ButtonDefaults.buttonColors(containerColor = VioletGlow)
                ) {
                    Text("Claim")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUsernameDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showQrDialog && profile != null) {
        FriendMapQrDialog(
            profile = profile,
            onDismiss = { showQrDialog = false },
            onCopyCode = {
                clipboard.setText(AnnotatedString(profile.friendMapId))
                onCopiedNotice("Copied ${profile.friendMapId}")
            }
        )
    }
}
