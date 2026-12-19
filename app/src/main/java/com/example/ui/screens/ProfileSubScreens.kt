package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.ui.icons.filled.BugReport
import com.example.ui.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.DeleteOutline
import com.example.ui.icons.filled.Flag
import com.example.ui.icons.filled.NotificationsActive
import com.example.ui.icons.filled.Security
import androidx.compose.material3.Button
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ThemeMode
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.VisibilityScope
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.BatteryOptimizationBannerCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PermissionPromptBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatUniversityName
import com.example.ui.components.parseSafeColor
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import java.util.Locale

@Composable
fun EditProfileSubScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    isUploadingPhoto: Boolean,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val profile = data.profile

    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "") }
    var username by remember(profile?.username) { mutableStateOf(profile?.username ?: "") }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio ?: "") }
    var collegeName by remember(profile?.collegeName) { mutableStateOf(formatUniversityName(profile?.collegeName ?: "")) }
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
        mutableStateOf(profile?.avatarColorHex ?: "#22C55E")
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadProfilePhoto(uri)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Edit Profile",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        UserAvatar(
                            photoBase64 = profile?.avatarPhotoBase64,
                            avatarColorHex = avatarColor,
                            displayName = displayName.ifBlank { "Student" },
                            size = 84.dp,
                            showCameraBadge = true,
                            borderColor = BrandGreen,
                            modifier = Modifier
                                .semantics {
                                    contentDescription = "Change profile photo"
                                    role = Role.Button
                                }
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                        )
                        if (isUploadingPhoto) {
                            CircularProgressIndicator(modifier = Modifier.size(34.dp))
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val uploadInteraction = remember { MutableInteractionSource() }
                        Button(
                            enabled = !isUploadingPhoto,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            interactionSource = uploadInteraction,
                            shape = ControlShape,
                            modifier = Modifier
                                .height(48.dp)
                                .pressScale(uploadInteraction, enabled = !isUploadingPhoto)
                                .testTag("upload_profile_photo_button")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (profile?.avatarPhotoBase64.isNullOrBlank()) "Upload Photo" else "Change Photo",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (!profile?.avatarPhotoBase64.isNullOrBlank()) {
                            OutlinedButton(
                                enabled = !isUploadingPhoto,
                                onClick = { viewModel.removeProfilePhoto() },
                                shape = ControlShape,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("remove_profile_photo_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Remove")
                            }
                        }
                    }

                    Text(
                        text = "Badge Color",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            "#22C55E" to "Green",
                            "#EAB308" to "Gold",
                            "#F97316" to "Orange",
                            "#3B82F6" to "Blue",
                            "#16A34A" to "Emerald"
                        ).forEach { (hex, colorName) ->
                            val isSelected = avatarColor.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { avatarColor = hex }
                                    .semantics {
                                        contentDescription = "Badge color $colorName"
                                        selected = isSelected
                                        role = Role.RadioButton
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(parseSafeColor(hex))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Identity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display name") },
                        singleLine = true,
                        shape = ControlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        shape = ControlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("Bio") },
                        minLines = 2,
                        shape = ControlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = collegeName,
                            onValueChange = { collegeName = it },
                            label = { Text("University") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = academicYear,
                            onValueChange = { academicYear = it },
                            label = { Text("Year") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = department,
                            onValueChange = { department = it },
                            label = { Text("Department") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = hostel,
                            onValueChange = { hostel = it },
                            label = { Text("Hostel") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Visibility", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VisibilityScope.entries.forEach { v ->
                            FilterChip(
                                selected = visibility == v,
                                onClick = { visibility = v },
                                shape = ControlShape,
                                label = { Text(v.name.lowercase().replaceFirstChar { it.uppercase() }, maxLines = 1) }
                            )
                        }
                    }
                    SettingSwitchRow("Public Leaderboard", leaderboardOptIn) { leaderboardOptIn = it }
                }
            }

            val saveInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    val formattedCollege = formatUniversityName(collegeName)
                    collegeName = formattedCollege
                    viewModel.updateProfile(
                        displayName = displayName,
                        username = username,
                        bio = bio,
                        collegeName = formattedCollege,
                        department = department,
                        hostel = hostel,
                        academicYear = academicYear,
                        goals = profile?.goals ?: PlatformCatalogs.categories.take(3),
                        visibility = visibility,
                        leaderboardOptIn = leaderboardOptIn,
                        avatarColorHex = avatarColor
                    )
                    onBack()
                },
                interactionSource = saveInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(saveInteraction)
                    .testTag("save_profile_button")
            ) {
                Text("Save Profile", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun NotificationsPrivacySubScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val settings = data.privateSettings

    var aiEnabled by remember(settings?.aiRecommendationsEnabled) { mutableStateOf(settings?.aiRecommendationsEnabled ?: false) }
    var aiShareHabits by remember(settings?.aiShareHabits) { mutableStateOf(settings?.aiShareHabits ?: false) }
    var aiShareStats by remember(settings?.aiShareStats) { mutableStateOf(settings?.aiShareStats ?: false) }
    var habitReminders by remember(settings?.habitRemindersEnabled) { mutableStateOf(settings?.habitRemindersEnabled ?: true) }
    var taskReminders by remember(settings?.taskRemindersEnabled) { mutableStateOf(settings?.taskRemindersEnabled ?: true) }
    var socialNotifs by remember(settings?.socialNotificationsEnabled) { mutableStateOf(settings?.socialNotificationsEnabled ?: true) }
    var quietStart by remember(settings?.quietHoursStart) { mutableLongStateOf(settings?.quietHoursStart ?: 23L) }
    var quietEnd by remember(settings?.quietHoursEnd) { mutableLongStateOf(settings?.quietHoursEnd ?: 7L) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Reminders & Privacy",
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!hasNotificationPermission) {
                PermissionPromptBanner(
                    onGrantPermission = onRequestPermission,
                    onOpenSettings = onOpenSystemSettings
                )
            }

            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = BrandGreen)
                            Text("Alerts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { viewModel.sendTestReminder() },
                            shape = ControlShape
                        ) {
                            Text("Send Test", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    SettingSwitchRow("Habit Alerts", habitReminders) { habitReminders = it }
                    SettingSwitchRow("Task Alerts", taskReminders) { taskReminders = it }
                    SettingSwitchRow("Arena Updates", socialNotifs) { socialNotifs = it }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = ControlShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Quiet Hours", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                com.example.ui.components.ClockTimeChip(
                                    label = "Starts",
                                    hour = quietStart.toInt().coerceIn(0, 23),
                                    minute = 0,
                                    dialogTitle = "Quiet Hours Start",
                                    onTimePicked = { h, _ -> quietStart = h.toLong() },
                                    modifier = Modifier.weight(1f)
                                )
                                com.example.ui.components.ClockTimeChip(
                                    label = "Ends",
                                    hour = quietEnd.toInt().coerceIn(0, 23),
                                    minute = 0,
                                    dialogTitle = "Quiet Hours End",
                                    onTimePicked = { h, _ -> quietEnd = h.toLong() },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            BatteryOptimizationBannerCard()

            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = BrandGreen)
                        Text("Habit Coach", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Emails, college details, passwords, and login tokens are never sent to AI. Turning suggestions off stops all AI data sharing immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingSwitchRow("Enable Suggestions", aiEnabled) { aiEnabled = it }
                    SettingSwitchRow("Include Active Habits", aiShareHabits) { aiShareHabits = it }
                    SettingSwitchRow("Include Stats", aiShareStats) { aiShareStats = it }
                }
            }

            val saveInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    val consentAccepted = if (aiEnabled) {
                        settings?.aiConsentAccepted == true || aiEnabled
                    } else {
                        false
                    }
                    viewModel.updatePrivateSettings(
                        aiEnabled = aiEnabled,
                        aiShareHabits = aiShareHabits,
                        aiShareStats = aiShareStats,
                        habitReminders = habitReminders,
                        taskReminders = taskReminders,
                        socialNotifs = socialNotifs,
                        quietStart = quietStart,
                        quietEnd = quietEnd,
                        aiConsentAccepted = consentAccepted
                    )
                    onBack()
                },
                interactionSource = saveInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(saveInteraction)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AppearanceSubScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Appearance & Text",
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Theme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = data.accessibilityPrefs.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = ControlShape,
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                }
            }

            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Text Scale", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = String.format(Locale.US, "%.2fx", data.accessibilityPrefs.textScale),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = BrandGreen
                        )
                    }
                    Slider(
                        value = data.accessibilityPrefs.textScale,
                        onValueChange = { viewModel.setTextScale(it) },
                        valueRange = 0.85f..1.35f
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = ControlShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Preview text size",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReportIssueSubScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var category by remember { mutableStateOf("ISSUE") }
    var targetRef by remember { mutableStateOf("General") }
    var reason by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    val screenOptions = remember {
        listOf("General", "Today", "Track", "Arena", "Insights", "Profile")
    }

    val sortedReports = remember(data.myReports) {
        data.myReports.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Report Issue",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "issue_form") {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("New Report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ISSUE" to "Issue",
                                "BUG" to "Bug",
                                "FEATURE" to "Idea",
                                "APPEAL" to "Appeal",
                                "CHALLENGE" to "Challenge",
                                "USER" to "User"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = category == key,
                                    onClick = { category = key },
                                    shape = ControlShape,
                                    label = { Text(label) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Summary") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("issue_reason_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Screen",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                screenOptions.forEach { screenLabel ->
                                    FilterChip(
                                        selected = targetRef == screenLabel,
                                        onClick = { targetRef = screenLabel },
                                        shape = ControlShape,
                                        label = { Text(screenLabel, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = details,
                            onValueChange = { details = it },
                            label = { Text("Details") },
                            minLines = 3,
                            shape = ControlShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("issue_details_input")
                        )

                        val submitInteraction = remember { MutableInteractionSource() }
                        Button(
                            enabled = reason.trim().length >= 2,
                            onClick = {
                                viewModel.submitReportOrAppeal(
                                    targetType = category,
                                    targetId = targetRef.trim().ifBlank { "General" },
                                    reason = reason,
                                    details = details
                                )
                                reason = ""
                                details = ""
                            },
                            interactionSource = submitInteraction,
                            shape = ControlShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .pressScale(submitInteraction, enabled = reason.trim().length >= 2)
                                .testTag("submit_issue_report_button")
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Submit", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item(key = "my_reports_header") {
                SectionHeader(title = "Submitted (${sortedReports.size})")
            }

            if (sortedReports.isEmpty()) {
                item(key = "my_reports_empty") {
                    EmptyStateCard(
                        icon = Icons.Default.CheckCircle,
                        title = "No reports"
                    )
                }
            } else {
                items(sortedReports, key = { it.id }) { rep ->
                    val statusColors = when (rep.status) {
                        "RESOLVED" -> BrandGreenSoft to BrandGreen
                        "REVIEWED" -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
                        "DISMISSED" -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
                    }
                    Surface(
                        shape = CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = rep.reason,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = statusColors.first,
                                    contentColor = statusColors.second,
                                    shape = ControlShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Text(
                                        text = rep.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            val formattedTarget = if (rep.targetId == "app_general") "General" else rep.targetId
                            Text(
                                text = "${rep.targetType} · $formattedTarget",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandGreen
                            )
                            if (rep.details.isNotBlank()) {
                                Text(
                                    text = rep.details,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (rep.adminNote.isNotBlank()) {
                                Surface(
                                    color = BrandGreenSoft,
                                    shape = ControlShape,
                                    border = BorderStroke(1.dp, BrandGreen.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Admin: ${rep.adminNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrandGreen,
                                        modifier = Modifier.padding(10.dp)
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

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(ControlShape)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}
