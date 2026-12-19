package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.core.DataExportFormatter
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.StatBadgeChip
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.pressScale
import com.example.ui.icons.filled.DeleteForever
import com.example.ui.icons.filled.Download
import com.example.ui.icons.filled.NotificationsOff
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.RedAlert
import com.example.ui.theme.RedSoft
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AccountDataSubScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    exportedJson: String?,
    isOnline: Boolean = true,
    isDeletingAccount: Boolean = false,
    onBack: () -> Unit
) {
    BackHandler(enabled = !isDeletingAccount, onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val currentlyDeactivated = data.privateSettings?.deactivated == true
    val accountEmail = remember { Firebase.auth.currentUser?.email.orEmpty() }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showClearRemindersDialog by remember { mutableStateOf(false) }
    var showPauseDialog by remember { mutableStateOf(false) }
    var deleteConfirmText by remember { mutableStateOf("") }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val payload = exportedJson ?: viewModel.buildFullBackupJsonSnapshot()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open selected file.")
                }
            }
            result.onSuccess {
                viewModel.showMessage("Saved full backup (${DataExportFormatter.formatByteSize(payload.toByteArray(Charsets.UTF_8).size)}).")
            }.onFailure { err ->
                viewModel.showMessage(err.localizedMessage ?: "Could not save backup file.")
            }
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val csv = viewModel.buildCheckInsCsvExport()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open selected file.")
                }
            }
            result.onSuccess {
                viewModel.showMessage("Saved habit history CSV (${data.checkIns.size} rows).")
            }.onFailure { err ->
                viewModel.showMessage(err.localizedMessage ?: "Could not save CSV file.")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Export & Account",
            onBack = { if (!isDeletingAccount) onBack() }
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Account Overview + Sync Status Card
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = BrandGreen)
                            Text("Account Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        StatBadgeChip(
                            icon = if (isOnline) Icons.Default.CheckCircle else Icons.Default.Warning,
                            label = if (isOnline) "Synced" else "Offline",
                            containerColor = if (isOnline) BrandGreenSoft else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (isOnline) BrandGreen else MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (accountEmail.isNotBlank()) {
                        Text(
                            text = accountEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "@${data.profile?.username ?: "student"} · Level ${data.profile?.level ?: 1} · ${data.profile?.xp ?: 0} XP",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${data.habits.size} habits · ${data.tasks.size} tasks · ${data.checkIns.size} check-ins · ${data.reminderSchedules.size} reminders",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isOnline) {
                        Text(
                            text = "Offline mode active. Changes sync automatically when you reconnect.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            // Full Data Backup & History Export Card
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Backup & Export", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Export your complete habits, tasks, check-ins, and reminders directly to your device with no extra permissions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val saveJsonInteraction = remember { MutableInteractionSource() }
                        Button(
                            enabled = !isDeletingAccount,
                            onClick = {
                                saveJsonLauncher.launch(DataExportFormatter.buildBackupFileName("json"))
                            },
                            interactionSource = saveJsonInteraction,
                            shape = ControlShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(saveJsonInteraction, enabled = !isDeletingAccount)
                                .testTag("save_backup_json_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save .json", fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        val saveCsvInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            enabled = !isDeletingAccount,
                            onClick = {
                                saveCsvLauncher.launch(DataExportFormatter.buildBackupFileName("csv"))
                            },
                            interactionSource = saveCsvInteraction,
                            shape = ControlShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(saveCsvInteraction, enabled = !isDeletingAccount)
                                .testTag("save_history_csv_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save .csv", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        enabled = !isDeletingAccount,
                        onClick = {
                            if (exportedJson != null) viewModel.dismissExportedJson() else viewModel.exportPersonalData()
                        },
                        shape = ControlShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_account_json_button")
                    ) {
                        Text(
                            text = if (exportedJson != null) "Hide Backup Preview" else "Preview JSON Backup",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    AnimatedVisibility(visible = exportedJson != null) {
                        if (exportedJson != null) {
                            val sizeLabel = remember(exportedJson) {
                                DataExportFormatter.formatByteSize(exportedJson.toByteArray(Charsets.UTF_8).size)
                            }
                            val previewText = remember(exportedJson) {
                                DataExportFormatter.previewLines(exportedJson, maxLines = 14)
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = ControlShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Preview · $sizeLabel",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold
                                        )
                                        TextButton(
                                            onClick = {
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, exportedJson)
                                                    putExtra(Intent.EXTRA_SUBJECT, "HabitQuest Full Backup")
                                                }
                                                context.startActivity(Intent.createChooser(sendIntent, "Share HabitQuest Backup"))
                                            },
                                            shape = ControlShape,
                                            modifier = Modifier.semantics {
                                                contentDescription = "Share JSON backup text"
                                            }
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Share")
                                        }
                                    }
                                    Text(
                                        text = previewText,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Local Device Controls Card
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Device & Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        enabled = !isDeletingAccount,
                        onClick = { showClearRemindersDialog = true },
                        shape = ControlShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_local_reminders_button")
                    ) {
                        Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Scheduled Reminders", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Account Status Card
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Account Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (currentlyDeactivated) "Paused" else "Active",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (currentlyDeactivated) MaterialTheme.colorScheme.secondary else BrandGreen
                    )
                    OutlinedButton(
                        enabled = !isDeletingAccount,
                        onClick = {
                            if (currentlyDeactivated) {
                                viewModel.setDeactivated(false)
                            } else {
                                showPauseDialog = true
                            }
                        },
                        shape = ControlShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pause_reactivate_account_button")
                    ) {
                        Text(
                            text = if (currentlyDeactivated) "Reactivate Account" else "Pause Account",
                            color = if (currentlyDeactivated) BrandGreen else MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Danger Zone: Permanent Delete Account Card
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = RedAlert)
                        Text(
                            text = "Delete Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = RedAlert
                        )
                    }
                    Text(
                        text = "Deletes your account and all saved data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isDeletingAccount) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = RedAlert
                            )
                            Text(
                                text = "Erasing account and cloud data…",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = RedAlert
                            )
                        }
                    }

                    Button(
                        enabled = !isDeletingAccount,
                        onClick = {
                            deleteConfirmText = ""
                            showDeleteDialog = true
                        },
                        shape = ControlShape,
                        border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RedSoft,
                            contentColor = RedAlert
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_account_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Delete Account Permanently", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showClearRemindersDialog) {
        AlertDialog(
            onDismissRequest = { showClearRemindersDialog = false },
            title = { Text("Clear Scheduled Reminders?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "This removes all ${data.reminderSchedules.size} local reminder schedule(s) from this device. Your habits and tasks stay untouched.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearRemindersDialog = false
                        viewModel.clearLocalRemindersAndCache()
                    },
                    shape = ControlShape,
                    modifier = Modifier.testTag("confirm_clear_reminders_button")
                ) {
                    Text("Clear All", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearRemindersDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPauseDialog) {
        AlertDialog(
            onDismissRequest = { showPauseDialog = false },
            title = { Text("Pause Account?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "You can reactivate anytime without losing your habits, streaks, or XP.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPauseDialog = false
                        viewModel.setDeactivated(true)
                    },
                    shape = ControlShape,
                    modifier = Modifier.testTag("confirm_pause_account_button")
                ) {
                    Text("Pause", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPauseDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteDialog) {
        val matchesDelete = deleteConfirmText.trim().equals("DELETE", ignoreCase = true)
        AlertDialog(
            onDismissRequest = {
                if (!isDeletingAccount) showDeleteDialog = false
            },
            title = {
                Text("Delete Account Permanently?", fontWeight = FontWeight.Bold, color = RedAlert)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Confirm with Google to delete your account and all data.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteConfirmText,
                        onValueChange = { deleteConfirmText = it },
                        label = { Text("Type DELETE to confirm") },
                        singleLine = true,
                        shape = ControlShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = matchesDelete && !isDeletingAccount,
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteAccountPermanently(context, credentialManager)
                    },
                    shape = ControlShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RedAlert,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("Delete Forever", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingAccount,
                    onClick = { showDeleteDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
