package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.ThemeMode
import com.example.core.UiState
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.VisibilityScope
import com.example.ui.AdminConsoleData
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.ReportAppealDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.parseSafeColor
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseAlert

@Composable
fun ProfileAdminScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    adminConsoleState: UiState<AdminConsoleData>,
    exportedJson: String?,
    onSignOut: () -> Unit
) {
    val profile = data.profile
    val settings = data.privateSettings

    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "") }
    var username by remember(profile?.username) { mutableStateOf(profile?.username ?: "") }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio ?: "") }
    var collegeName by remember(profile?.collegeName) { mutableStateOf(profile?.collegeName ?: "") }
    var department by remember(profile?.department) { mutableStateOf(profile?.department ?: "") }
    var hostel by remember(profile?.hostel) { mutableStateOf(profile?.hostel ?: "") }
    var academicYear by remember(profile?.academicYear) { mutableStateOf(profile?.academicYear ?: "") }
    var visibility by remember(profile?.profileVisibility) {
        mutableStateOf(VisibilityScope.fromRaw(profile?.profileVisibility))
    }
    var leaderboardOptIn by remember(profile?.leaderboardOptIn) {
        mutableStateOf(profile?.leaderboardOptIn ?: true)
    }
    var avatarColor by remember(profile?.avatarColorHex) {
        mutableStateOf(profile?.avatarColorHex ?: "#0D9488")
    }

    var aiEnabled by remember(settings?.aiRecommendationsEnabled) { mutableStateOf(settings?.aiRecommendationsEnabled ?: true) }
    var aiShareHabits by remember(settings?.aiShareHabits) { mutableStateOf(settings?.aiShareHabits ?: true) }
    var aiShareStats by remember(settings?.aiShareStats) { mutableStateOf(settings?.aiShareStats ?: true) }
    var habitReminders by remember(settings?.habitRemindersEnabled) { mutableStateOf(settings?.habitRemindersEnabled ?: true) }
    var taskReminders by remember(settings?.taskRemindersEnabled) { mutableStateOf(settings?.taskRemindersEnabled ?: true) }
    var socialNotifs by remember(settings?.socialNotificationsEnabled) { mutableStateOf(settings?.socialNotificationsEnabled ?: true) }

    var showReportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(data.isAdmin) {
        if (data.isAdmin) {
            viewModel.loadAdminConsole()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Profile Header
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(parseSafeColor(avatarColor)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile?.displayName?.ifBlank { "Student" } ?: "Student", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "@${profile?.username ?: "student"} · Role: ${profile?.role ?: "STUDENT"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (data.isAdmin) {
                            Surface(color = EmeraldSoft, shape = MaterialTheme.shapes.extraSmall) {
                                Text(
                                    "Platform Administrator",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Profile & Academic Form (ACC-04..ACC-09)
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Identity & Academic Profile", style = MaterialTheme.typography.titleMedium)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("#0D9488", "#4F46E5", "#EA580C", "#7C3AED", "#059669").forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(parseSafeColor(hex))
                                    .clickable { avatarColor = hex }
                            )
                        }
                    }

                    OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = collegeName, onValueChange = { collegeName = it }, label = { Text("College") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = academicYear, onValueChange = { academicYear = it }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(0.6f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = department, onValueChange = { department = it }, label = { Text("Department") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = hostel, onValueChange = { hostel = it }, label = { Text("Hostel") }, singleLine = true, modifier = Modifier.weight(1f))
                    }

                    Text("Profile Visibility", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VisibilityScope.entries.forEach { v ->
                            FilterChip(selected = visibility == v, onClick = { visibility = v }, label = { Text(v.name) })
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Appear on Public Leaderboards", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = leaderboardOptIn, onCheckedChange = { leaderboardOptIn = it })
                    }

                    Button(
                        onClick = {
                            viewModel.updateProfile(
                                displayName = displayName,
                                username = username,
                                bio = bio,
                                collegeName = collegeName,
                                department = department,
                                hostel = hostel,
                                academicYear = academicYear,
                                goals = profile?.goals ?: PlatformCatalogs.categories.take(3),
                                visibility = visibility,
                                leaderboardOptIn = leaderboardOptIn,
                                avatarColorHex = avatarColor
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_profile_button")
                    ) {
                        Text("Save Profile")
                    }
                }
            }
        }

        // Accessibility & Display (ACC-14)
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Accessibility & Appearance", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Text size scale: ${String.format("%.2fx", data.accessibilityPrefs.textScale)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = data.accessibilityPrefs.textScale,
                        onValueChange = { viewModel.setTextScale(it) },
                        valueRange = 0.85f..1.35f
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = data.accessibilityPrefs.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.name) }
                            )
                        }
                    }
                }
            }
        }

        // Privacy, AI Consent & Notification Preferences (NOT-11, NOT-12, ANA-15)
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Privacy, AI & Notifications", style = MaterialTheme.typography.titleMedium)
                    }
                    ToggleRow("AI Habit Recommendations", aiEnabled) { aiEnabled = it }
                    ToggleRow("Share active habits with AI Coach", aiShareHabits) { aiShareHabits = it }
                    ToggleRow("Share completion stats with AI Coach", aiShareStats) { aiShareStats = it }
                    ToggleRow("Habit Reminders", habitReminders) { habitReminders = it }
                    ToggleRow("Task Deadline Alerts", taskReminders) { taskReminders = it }
                    ToggleRow("Social & Challenge Notifications", socialNotifs) { socialNotifs = it }

                    Text(
                        "Quiet Hours active: ${settings?.quietHoursStart ?: 23}:00 – ${settings?.quietHoursEnd ?: 7}:00",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            viewModel.updatePrivateSettings(
                                aiEnabled, aiShareHabits, aiShareStats,
                                habitReminders, taskReminders, socialNotifs,
                                settings?.quietHoursStart ?: 23L, settings?.quietHoursEnd ?: 7L
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Privacy & Notification Settings")
                    }
                }
            }
        }

        // Data Export, Safety Report, Deactivate & Sign Out (ACC-10, ACC-13, VER-10)
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Account Controls & Safety", style = MaterialTheme.typography.titleMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.exportPersonalData() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export Data")
                        }
                        OutlinedButton(
                            onClick = { showReportDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Report / Appeal")
                        }
                    }

                    val currentlyDeactivated = settings?.deactivated == true
                    OutlinedButton(
                        onClick = { viewModel.setDeactivated(!currentlyDeactivated) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (currentlyDeactivated) "Reactivate Account" else "Temporarily Deactivate Account")
                    }

                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = RoseAlert, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        // Admin & Moderation Console (ADM-01..ADM-13)
        if (data.isAdmin) {
            item {
                SectionHeader(
                    title = "Admin & Moderation Console",
                    subtitle = "All actions are permanently written to Audit Logs (ADM-13)",
                    actionLabel = "Refresh",
                    onAction = { viewModel.loadAdminConsole() }
                )
            }

            item {
                when (adminConsoleState) {
                    is UiState.Loading -> CircularProgressIndicator()
                    is UiState.Error -> Text(adminConsoleState.message, color = RoseAlert)
                    is UiState.Success -> {
                        val console = adminConsoleState.data
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("Organiser Requests (${console.organiserRequests.size})", style = MaterialTheme.typography.titleSmall)
                                    }
                                    if (console.organiserRequests.isEmpty()) {
                                        Text("No pending requests.", style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        console.organiserRequests.forEach { req ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${req.userName} · ${req.collegeName}", style = MaterialTheme.typography.bodyMedium)
                                                    Text("${req.status}: ${req.roleReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                if (req.status == "PENDING") {
                                                    Row {
                                                        TextButton(onClick = { viewModel.reviewOrganiserRequest(req, false) }) { Text("Reject") }
                                                        Button(onClick = { viewModel.reviewOrganiserRequest(req, true) }) { Text("Approve") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Reports & Appeals (${console.reports.size})", style = MaterialTheme.typography.titleSmall)
                                    if (console.reports.isEmpty()) {
                                        Text("No reports filed.", style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        console.reports.forEach { rep ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${rep.targetType} · ${rep.reason} (${rep.status})", style = MaterialTheme.typography.bodyMedium)
                                                    Text(rep.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                if (rep.status == "OPEN") {
                                                    Row {
                                                        TextButton(onClick = { viewModel.resolveReport(rep, "DISMISSED", "Reviewed") }) { Text("Dismiss") }
                                                        Button(onClick = { viewModel.resolveReport(rep, "RESOLVED", "Action taken") }) { Text("Resolve") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (console.auditLogs.isNotEmpty()) {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Audit Log (${console.auditLogs.size})", style = MaterialTheme.typography.titleSmall)
                                        console.auditLogs.take(6).forEach { log ->
                                            Text(
                                                "• ${log.action}: ${log.details}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showReportDialog) {
        ReportAppealDialog(
            onDismiss = { showReportDialog = false },
            onSubmit = { type, id, reason, details ->
                viewModel.submitReportOrAppeal(type, id, reason, details)
                showReportDialog = false
            }
        )
    }

    exportedJson?.let { json ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissExportedJson() },
            title = { Text("Personal Data Export (ACC-13)") },
            text = {
                Text(
                    text = json,
                    style = MaterialTheme.typography.labelSmall
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissExportedJson() }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
