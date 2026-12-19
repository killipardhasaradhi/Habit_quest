package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.example.ui.icons.automirrored.filled.Logout
import com.example.ui.icons.filled.AdminPanelSettings
import com.example.ui.icons.filled.Bolt
import com.example.ui.icons.filled.BugReport
import com.example.ui.icons.filled.CameraAlt
import com.example.ui.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import com.example.ui.icons.filled.MonetizationOn
import com.example.ui.icons.filled.NotificationsActive
import com.example.ui.icons.filled.Palette
import com.example.ui.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.UiState
import com.example.ui.AdminConsoleData
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.widget.HabitQuestWidgetProvider
import com.example.ui.components.PermissionPromptBanner
import com.example.ui.components.StatBadgeChip
import com.example.ui.components.UserAvatar
import com.example.ui.components.bounceClick
import com.example.ui.components.formatUniversityName
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.RedAlert
import com.example.ui.theme.RedSoft
import java.util.Locale

private enum class ProfileDestination {
    HUB, EDIT_PROFILE, NOTIFICATIONS_PRIVACY, HOME_WIDGET, APPEARANCE, REPORT_ISSUE, ACCOUNT_DATA, ADMIN_CONSOLE
}

@Composable
fun ProfileAdminScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    adminConsoleState: UiState<AdminConsoleData>,
    exportedJson: String?,
    isOnline: Boolean = true,
    isUploadingPhoto: Boolean = false,
    isDeletingAccount: Boolean = false,
    onHideAppChrome: (Boolean) -> Unit = {},
    onSignOut: () -> Unit
) {
    var destination by remember { mutableStateOf(ProfileDestination.HUB) }

    LaunchedEffect(destination) {
        onHideAppChrome(destination != ProfileDestination.HUB)
    }

    LaunchedEffect(data.isAdmin) {
        if (data.isAdmin) {
            viewModel.loadAdminConsole()
        }
    }

    AnimatedContent(
        targetState = destination,
        transitionSpec = {
            if (targetState != ProfileDestination.HUB) {
                (slideInHorizontally(tween(150)) { it / 4 } + fadeIn(tween(150))) togetherWith
                    (slideOutHorizontally(tween(150)) { -it / 5 } + fadeOut(tween(150)))
            } else {
                (slideInHorizontally(tween(150)) { -it / 4 } + fadeIn(tween(150))) togetherWith
                    (slideOutHorizontally(tween(150)) { it / 5 } + fadeOut(tween(150)))
            }
        },
        label = "profileSubScreenAnim"
    ) { dest ->
        when (dest) {
            ProfileDestination.EDIT_PROFILE -> EditProfileSubScreen(
                data = data,
                viewModel = viewModel,
                isUploadingPhoto = isUploadingPhoto,
                onBack = { destination = ProfileDestination.HUB }
            )

            ProfileDestination.NOTIFICATIONS_PRIVACY -> NotificationsPrivacySubScreen(
                data = data,
                viewModel = viewModel,
                hasNotificationPermission = hasNotificationPermission,
                onRequestPermission = onRequestPermission,
                onOpenSystemSettings = onOpenSystemSettings,
                onBack = { destination = ProfileDestination.HUB }
            )

            ProfileDestination.HOME_WIDGET -> HomeWidgetSubScreen(
                data = data,
                onShowMessage = { viewModel.showMessage(it) },
                onBack = { destination = ProfileDestination.HUB }
            )

            ProfileDestination.APPEARANCE -> AppearanceSubScreen(
                data = data,
                viewModel = viewModel,
                onBack = { destination = ProfileDestination.HUB }
            )

            ProfileDestination.REPORT_ISSUE -> ReportIssueSubScreen(
                data = data,
                viewModel = viewModel,
                onBack = { destination = ProfileDestination.HUB }
            )

            ProfileDestination.ACCOUNT_DATA -> AccountDataSubScreen(
                data = data,
                viewModel = viewModel,
                exportedJson = exportedJson,
                isOnline = isOnline,
                isDeletingAccount = isDeletingAccount,
                onBack = { destination = ProfileDestination.HUB }
            )

            ProfileDestination.ADMIN_CONSOLE -> AdminConsoleScreen(
                adminConsoleState = adminConsoleState,
                viewModel = viewModel,
                onBack = { destination = ProfileDestination.HUB }
            )

            ProfileDestination.HUB -> ProfileHubBody(
                data = data,
                viewModel = viewModel,
                hasNotificationPermission = hasNotificationPermission,
                onRequestPermission = onRequestPermission,
                onOpenSystemSettings = onOpenSystemSettings,
                adminConsoleState = adminConsoleState,
                onOpenDestination = { destination = it },
                onSignOut = onSignOut
            )
        }
    }
}

@Composable
private fun ProfileHubBody(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    adminConsoleState: UiState<AdminConsoleData>,
    onOpenDestination: (ProfileDestination) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val profile = data.profile
    val placedWidgetCount = remember(data.userId) {
        HabitQuestWidgetProvider.installedWidgetCount(context)
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadProfilePhoto(uri)
        }
    }

    val openReportsCount = (adminConsoleState as? UiState.Success)?.data?.reports?.count { it.status == "OPEN" } ?: 0
    val pendingOrganisersCount = (adminConsoleState as? UiState.Success)?.data?.organiserRequests?.count { it.status == "PENDING" } ?: 0
    val myRepliedReportsCount = data.myReports.count { it.adminNote.isNotBlank() || it.status != "OPEN" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "profile_hero") {
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        UserAvatar(
                            photoBase64 = profile?.avatarPhotoBase64,
                            avatarColorHex = profile?.avatarColorHex ?: "#22C55E",
                            displayName = profile?.displayName ?: "Student",
                            size = 64.dp,
                            showCameraBadge = true,
                            borderColor = BrandGreen,
                            modifier = Modifier
                                .bounceClick(pressedScale = 0.97f) {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("profile_hero_avatar_upload")
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = profile?.displayName?.ifBlank { "Student" } ?: "Student",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "@${profile?.username ?: "student"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val campusLabel = listOfNotNull(
                                profile?.collegeName?.takeIf { it.isNotBlank() }?.let { formatUniversityName(it) },
                                profile?.department?.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                            if (campusLabel.isNotBlank()) {
                                Text(
                                    text = campusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatBadgeChip(
                            icon = Icons.Default.Bolt,
                            label = "LV ${profile?.level ?: 1} · ${profile?.xp ?: 0} XP",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.secondary
                        )
                        StatBadgeChip(
                            icon = Icons.Default.MonetizationOn,
                            label = "${profile?.coins ?: 0}",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.secondary
                        )
                        if (data.isAdmin) {
                            StatBadgeChip(
                                icon = Icons.Default.AdminPanelSettings,
                                label = "Admin",
                                containerColor = BrandGreenSoft,
                                contentColor = BrandGreen
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val photoInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            interactionSource = photoInteraction,
                            shape = ControlShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(photoInteraction)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Photo", maxLines = 1, softWrap = false)
                        }
                        val editInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = { onOpenDestination(ProfileDestination.EDIT_PROFILE) },
                            interactionSource = editInteraction,
                            shape = ControlShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(editInteraction)
                                .testTag("open_edit_profile_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit Profile", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        if (!hasNotificationPermission) {
            item(key = "profile_perm_banner") {
                PermissionPromptBanner(
                    onGrantPermission = onRequestPermission,
                    onOpenSettings = onOpenSystemSettings
                )
            }
        }

        if (data.isAdmin) {
            item(key = "admin_entry_card") {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BrandGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(ControlShape)
                                .background(BrandGreenSoft)
                                .border(1.dp, BrandGreen.copy(alpha = 0.5f), ControlShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = BrandGreen)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Admin Console", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$openReportsCount open · $pendingOrganisersCount pending",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val openAdminInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = { onOpenDestination(ProfileDestination.ADMIN_CONSOLE) },
                            interactionSource = openAdminInteraction,
                            shape = ControlShape,
                            modifier = Modifier
                                .height(48.dp)
                                .pressScale(openAdminInteraction)
                                .testTag("open_admin_console_button")
                        ) {
                            Text("Open", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        item(key = "settings_group_prefs") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PREFERENCES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsNavRow(
                            icon = Icons.Default.NotificationsActive,
                            iconBg = BrandGreenSoft,
                            iconTint = BrandGreen,
                            title = "Reminders & Privacy",
                            subtitle = if (hasNotificationPermission) "Active" else "Paused",
                            onClick = { onOpenDestination(ProfileDestination.NOTIFICATIONS_PRIVACY) },
                            testTag = "settings_notifications_row"
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                        SettingsNavRow(
                            icon = Icons.Default.Widgets,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = "Home Screen Widget",
                            subtitle = if (placedWidgetCount > 0) "$placedWidgetCount placed" else "Preview & pin",
                            onClick = { onOpenDestination(ProfileDestination.HOME_WIDGET) },
                            testTag = "settings_home_widget_row"
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                        SettingsNavRow(
                            icon = Icons.Default.Palette,
                            iconBg = MaterialTheme.colorScheme.surfaceVariant,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            title = "Appearance & Text",
                            subtitle = "${
                                data.accessibilityPrefs.themeMode.name.lowercase().replaceFirstChar { it.uppercase() }
                            } · ${String.format(Locale.US, "%.1fx", data.accessibilityPrefs.textScale)}",
                            onClick = { onOpenDestination(ProfileDestination.APPEARANCE) },
                            testTag = "settings_appearance_row"
                        )
                    }
                }
            }
        }

        item(key = "settings_group_support") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SUPPORT & DATA",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsNavRow(
                            icon = Icons.Default.BugReport,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            title = "Report Issue",
                            subtitle = if (data.myReports.isEmpty()) "0 submitted" else "${data.myReports.size} submitted",
                            badgeCount = if (myRepliedReportsCount > 0) myRepliedReportsCount else null,
                            onClick = { onOpenDestination(ProfileDestination.REPORT_ISSUE) },
                            testTag = "settings_report_issue_row"
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                        SettingsNavRow(
                            icon = Icons.Default.Download,
                            iconBg = MaterialTheme.colorScheme.surfaceVariant,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            title = "Export & Account",
                            subtitle = "Export, pause, delete",
                            onClick = { onOpenDestination(ProfileDestination.ACCOUNT_DATA) },
                            testTag = "settings_account_data_row"
                        )
                    }
                }
            }
        }

        item(key = "sign_out_card") {
            val signOutInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = onSignOut,
                interactionSource = signOutInteraction,
                shape = ControlShape,
                border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.5f)),
                colors = ButtonDefaults.buttonColors(containerColor = RedSoft, contentColor = RedAlert),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(signOutInteraction)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeCount: Int? = null,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bounceClick(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(ControlShape)
                .background(iconBg)
                .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badgeCount != null && badgeCount > 0) {
            Surface(
                color = BrandGreenSoft,
                contentColor = BrandGreen,
                shape = ControlShape,
                border = BorderStroke(1.dp, BrandGreen.copy(alpha = 0.5f))
            ) {
                Text(
                    text = "$badgeCount",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
