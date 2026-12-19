package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import com.example.ui.icons.filled.AdminPanelSettings
import com.example.ui.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.EmojiEvents
import com.example.ui.icons.filled.Flag
import com.example.ui.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.icons.filled.School
import com.example.ui.icons.filled.Stars
import com.example.ui.icons.filled.Verified
import com.example.ui.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.UiState
import com.example.domain.model.Challenge
import com.example.domain.model.ChallengeCreatorRole
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.UserRole
import com.example.ui.AdminConsoleData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedPillTabs
import com.example.ui.components.StatBadgeChip
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatUniversityName
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.RedAlert
import com.example.ui.theme.RedSoft

@Composable
fun AdminConsoleScreen(
    adminConsoleState: UiState<AdminConsoleData>,
    viewModel: HabitQuestViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var adminTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.loadAdminConsole()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Admin Console",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.loadAdminConsole() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh admin console")
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }
        }

        SegmentedPillTabs(
            tabs = listOf("Challenges", "Issues", "Users", "Audit"),
            selectedIndex = adminTab,
            onSelect = { adminTab = it }
        )

        when (adminConsoleState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        icon = Icons.Default.AdminPanelSettings,
                        title = "Load Failed",
                        message = adminConsoleState.message,
                        actionLabel = "Retry",
                        onAction = { viewModel.loadAdminConsole() }
                    )
                }
            }

            is UiState.Success -> {
                val console = adminConsoleState.data
                AnimatedContent(
                    targetState = adminTab,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    label = "adminTabAnim"
                ) { tab ->
                    when (tab) {
                        0 -> AdminChallengesTab(console = console, viewModel = viewModel)
                        1 -> AdminIssuesReportsTab(console = console, viewModel = viewModel)
                        2 -> AdminUsersCampusTab(console = console, viewModel = viewModel)
                        else -> AdminAuditTab(console = console)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminChallengesTab(
    console: AdminConsoleData,
    viewModel: HabitQuestViewModel
) {
    var showCreateForm by remember { mutableStateOf(false) }
    var filterMode by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }

    var newTitle by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("Study") }
    var newTarget by remember { mutableStateOf("14") }
    var newUnit by remember { mutableStateOf("sessions") }
    var newDays by remember { mutableStateOf("14") }
    var newXp by remember { mutableStateOf("250") }
    var newCoins by remember { mutableStateOf("60") }
    var newRules by remember { mutableStateOf("Log verified daily progress.") }
    var newOfficialCampus by remember { mutableStateOf(false) }

    val platformCount = console.allChallenges.count { it.creatorRole == ChallengeCreatorRole.PLATFORM.name }
    val filtered = remember(console.allChallenges, filterMode, search) {
        val q = search.trim().lowercase()
        console.allChallenges.filter { ch ->
            val matchesFilter = when (filterMode) {
                "PLATFORM" -> ch.creatorRole == ChallengeCreatorRole.PLATFORM.name
                "COMMUNITY" -> ch.creatorRole != ChallengeCreatorRole.PLATFORM.name && ch.moderationStatus == "APPROVED"
                "MODERATED" -> ch.moderationStatus != "APPROVED" || ch.visibility != "PUBLIC"
                else -> true
            }
            val matchesSearch = q.isBlank() || ch.title.lowercase().contains(q) || ch.category.lowercase().contains(q)
            matchesFilter && matchesSearch
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "admin_chl_summary") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminStatPill(
                    label = "Total",
                    value = "${console.allChallenges.size}",
                    modifier = Modifier.weight(1f)
                )
                AdminStatPill(
                    label = "Official",
                    value = "$platformCount",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "admin_create_toggle") {
            val createInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = { showCreateForm = !showCreateForm },
                interactionSource = createInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(createInteraction)
                    .testTag("admin_new_platform_challenge_button")
            ) {
                Icon(if (showCreateForm) Icons.Default.Close else Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (showCreateForm) "Close Form" else "New Platform Challenge",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        item(key = "admin_create_form") {
            AnimatedVisibility(
                visible = showCreateForm,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BrandGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Publish Challenge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            label = { Text("Title (3+ chars)") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newDesc,
                            onValueChange = { newDesc = it },
                            label = { Text("Description (3+ chars)") },
                            minLines = 2,
                            shape = ControlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newTarget,
                                onValueChange = { newTarget = it.filter { c -> c.isDigit() }.take(5) },
                                label = { Text("Target") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = ControlShape,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newUnit,
                                onValueChange = { newUnit = it },
                                label = { Text("Unit") },
                                singleLine = true,
                                shape = ControlShape,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newDays,
                                onValueChange = { newDays = it.filter { c -> c.isDigit() }.take(3) },
                                label = { Text("Days") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = ControlShape,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newXp,
                                onValueChange = { newXp = it.filter { c -> c.isDigit() }.take(4) },
                                label = { Text("XP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = ControlShape,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newCoins,
                                onValueChange = { newCoins = it.filter { c -> c.isDigit() }.take(3) },
                                label = { Text("Coins") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = ControlShape,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PlatformCatalogs.categories.take(6).forEach { cat ->
                                FilterChip(
                                    selected = newCategory == cat,
                                    onClick = { newCategory = cat },
                                    shape = ControlShape,
                                    label = { Text(cat) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = newRules,
                            onValueChange = { newRules = it },
                            label = { Text("Rules") },
                            shape = ControlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Official Campus", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = newOfficialCampus, onCheckedChange = { newOfficialCampus = it })
                        }
                        Button(
                            enabled = newTitle.trim().length >= 3 && newDesc.trim().length >= 3 && newUnit.isNotBlank(),
                            onClick = {
                                viewModel.adminCreatePlatformChallenge(
                                    title = newTitle,
                                    description = newDesc,
                                    category = newCategory,
                                    targetValue = (newTarget.toLongOrNull() ?: 7L).coerceAtLeast(1L),
                                    unit = newUnit,
                                    durationDays = (newDays.toLongOrNull() ?: 7L).coerceAtLeast(1L),
                                    xpReward = (newXp.toLongOrNull() ?: 200L).coerceIn(10L, 1000L),
                                    coinReward = (newCoins.toLongOrNull() ?: 40L).coerceIn(0L, 500L),
                                    rulesSummary = newRules,
                                    officialCollege = newOfficialCampus
                                )
                                newTitle = ""
                                newDesc = ""
                                showCreateForm = false
                            },
                            shape = ControlShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Publish", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item(key = "admin_chl_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search challenges") },
                    singleLine = true,
                    shape = ControlShape,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "All (${console.allChallenges.size})",
                        "PLATFORM" to "Official ($platformCount)",
                        "COMMUNITY" to "Community",
                        "MODERATED" to "Hidden"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = filterMode == key,
                            onClick = { filterMode = key },
                            shape = ControlShape,
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.id }) { ch ->
            AdminChallengeControlCard(
                challenge = ch,
                onTogglePlatform = { makePlat -> viewModel.adminTogglePlatformChallenge(ch, makePlat) },
                onSetModeration = { modStatus, vis -> viewModel.adminSetChallengeModeration(ch, modStatus, vis) }
            )
        }
    }
}

@Composable
private fun AdminChallengeControlCard(
    challenge: Challenge,
    onTogglePlatform: (Boolean) -> Unit,
    onSetModeration: (moderationStatus: String, visibility: String) -> Unit
) {
    val isPlatform = challenge.creatorRole == ChallengeCreatorRole.PLATFORM.name
    val isRemoved = challenge.moderationStatus == "REMOVED"

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isPlatform) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatBadgeChip(
                        icon = if (isPlatform) Icons.Default.Stars else Icons.Default.EmojiEvents,
                        label = if (isPlatform) "Official" else challenge.creatorRole,
                        containerColor = if (isPlatform) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isPlatform) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (challenge.moderationStatus != "APPROVED") {
                        StatBadgeChip(
                            icon = Icons.Default.Flag,
                            label = challenge.moderationStatus,
                            containerColor = RedSoft,
                            contentColor = RedAlert
                        )
                    }
                }
                Text(
                    text = "${challenge.participantCount} joined",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = challenge.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${challenge.category} · ${challenge.targetValue} ${challenge.unit} · ${challenge.durationDays}d · +${challenge.xpReward} XP",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPlatform) {
                    OutlinedButton(
                        onClick = { onTogglePlatform(false) },
                        shape = ControlShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("admin_toggle_platform_${challenge.id}")
                    ) {
                        Text("Set Community", maxLines = 1, softWrap = false)
                    }
                } else {
                    Button(
                        onClick = { onTogglePlatform(true) },
                        shape = ControlShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("admin_toggle_platform_${challenge.id}")
                    ) {
                        Text("Make Official", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                if (isRemoved) {
                    OutlinedButton(
                        onClick = { onSetModeration("APPROVED", "PUBLIC") },
                        shape = ControlShape,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Restore", maxLines = 1, softWrap = false)
                    }
                } else {
                    OutlinedButton(
                        onClick = { onSetModeration("REMOVED", "PRIVATE") },
                        shape = ControlShape,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RedAlert),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Hide", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminIssuesReportsTab(
    console: AdminConsoleData,
    viewModel: HabitQuestViewModel
) {
    var filterOpenOnly by remember { mutableStateOf(true) }
    val displayed = remember(console.reports, filterOpenOnly) {
        if (filterOpenOnly) console.reports.filter { it.status == "OPEN" } else console.reports
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "reports_filter") {
            val openCount = console.reports.count { it.status == "OPEN" }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterOpenOnly,
                    onClick = { filterOpenOnly = true },
                    shape = ControlShape,
                    label = { Text("Open ($openCount)") }
                )
                FilterChip(
                    selected = !filterOpenOnly,
                    onClick = { filterOpenOnly = false },
                    shape = ControlShape,
                    label = { Text("All (${console.reports.size})") }
                )
            }
        }

        if (displayed.isEmpty()) {
            item(key = "no_admin_reports") {
                EmptyStateCard(
                    icon = Icons.Default.CheckCircle,
                    title = if (filterOpenOnly) "No open issues" else "No issues reported"
                )
            }
        } else {
            items(displayed, key = { it.id }) { rep ->
                var adminNote by remember(rep.id, rep.adminNote) { mutableStateOf(rep.adminNote) }
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatBadgeChip(
                                icon = Icons.Default.BugReport,
                                label = rep.targetType,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = if (rep.status == "OPEN") MaterialTheme.colorScheme.secondaryContainer else BrandGreenSoft,
                                contentColor = if (rep.status == "OPEN") MaterialTheme.colorScheme.secondary else BrandGreen,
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

                        Text(rep.reason, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${rep.targetId} · ${rep.reporterId.take(10)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (rep.details.isNotBlank()) {
                            Text(rep.details, style = MaterialTheme.typography.bodySmall)
                        }

                        OutlinedTextField(
                            value = adminNote,
                            onValueChange = { adminNote = it },
                            label = { Text("Admin note") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    viewModel.resolveReport(
                                        rep,
                                        "DISMISSED",
                                        adminNote.ifBlank { "Closed by Admin." }
                                    )
                                },
                                shape = ControlShape,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Dismiss", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.resolveReport(
                                        rep,
                                        "REVIEWED",
                                        adminNote.ifBlank { "Under review." }
                                    )
                                },
                                shape = ControlShape,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reviewed", maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = {
                                    viewModel.resolveReport(
                                        rep,
                                        "RESOLVED",
                                        adminNote.ifBlank { "Resolved by Admin." }
                                    )
                                },
                                shape = ControlShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Resolve", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUsersCampusTab(
    console: AdminConsoleData,
    viewModel: HabitQuestViewModel
) {
    var userSearch by remember { mutableStateOf("") }
    var showAddCollege by remember { mutableStateOf(false) }
    var collegeName by remember { mutableStateOf("") }
    var collegeCity by remember { mutableStateOf("") }
    var collegeDepts by remember { mutableStateOf("CSE, ECE, MECH") }
    var collegeHostels by remember { mutableStateOf("North Hall, South Block") }

    val filteredUsers = remember(console.allUsers, userSearch) {
        val q = userSearch.trim().lowercase()
        console.allUsers.filter {
            q.isBlank() || it.displayName.lowercase().contains(q) || it.username.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "org_reqs_header") {
            SectionHeader(title = "Organiser Requests (${console.organiserRequests.size})")
        }

        if (console.organiserRequests.isEmpty()) {
            item(key = "no_org_reqs") {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "None",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(console.organiserRequests, key = { "org_${it.id}" }) { req ->
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${req.userName} · ${formatUniversityName(req.collegeName)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = req.roleReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StatBadgeChip(
                                icon = Icons.Default.Verified,
                                label = req.status,
                                containerColor = if (req.status == "APPROVED") BrandGreenSoft else MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = if (req.status == "APPROVED") BrandGreen else MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (req.status == "PENDING") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.reviewOrganiserRequest(req, false) },
                                    shape = ControlShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Decline", maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { viewModel.reviewOrganiserRequest(req, true) },
                                    shape = ControlShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Approve", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "campus_reqs_header") {
            SectionHeader(title = "Campus Requests (${console.campusRequests.size})")
        }

        if (console.campusRequests.isEmpty()) {
            item(key = "no_campus_reqs") {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "None",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(console.campusRequests, key = { "creq_${it.id}" }) { req ->
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${formatUniversityName(req.collegeName)} (${formatUniversityName(req.city)})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${req.requesterName} · ${req.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (req.departments.isNotEmpty()) {
                                    Text(
                                        text = req.departments.joinToString(", "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            StatBadgeChip(
                                icon = Icons.Default.School,
                                label = req.status,
                                containerColor = when (req.status) {
                                    "APPROVED" -> BrandGreenSoft
                                    "REJECTED" -> RedSoft
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = when (req.status) {
                                    "APPROVED" -> BrandGreen
                                    "REJECTED" -> RedAlert
                                    else -> MaterialTheme.colorScheme.secondary
                                }
                            )
                        }
                        if (req.status == "PENDING") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.adminReviewCampusRequest(req, false) },
                                    shape = ControlShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Reject", maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { viewModel.adminReviewCampusRequest(req, true) },
                                    shape = ControlShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("approve_campus_${req.id}")
                                ) {
                                    Text("Verify", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "membership_reqs_header") {
            SectionHeader(title = "College Membership Requests (${console.collegeMembershipRequests.size})")
        }

        if (console.collegeMembershipRequests.isEmpty()) {
            item(key = "no_membership_reqs") {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "None",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(console.collegeMembershipRequests, key = { "mreq_${it.id}" }) { req ->
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${req.userName} · ${formatUniversityName(req.collegeName)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (req.studentNote.isNotBlank()) {
                                    Text(
                                        text = req.studentNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            StatBadgeChip(
                                icon = Icons.Default.Verified,
                                label = req.status,
                                containerColor = when (req.status) {
                                    "APPROVED" -> BrandGreenSoft
                                    "REJECTED" -> RedSoft
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = when (req.status) {
                                    "APPROVED" -> BrandGreen
                                    "REJECTED" -> RedAlert
                                    else -> MaterialTheme.colorScheme.secondary
                                }
                            )
                        }
                        if (req.status == "PENDING") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.adminReviewCollegeMembershipRequest(req, false) },
                                    shape = ControlShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("decline_membership_${req.id}")
                                ) {
                                    Text("Decline", maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { viewModel.adminReviewCollegeMembershipRequest(req, true) },
                                    shape = ControlShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("approve_membership_${req.id}")
                                ) {
                                    Text("Approve", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "college_mgmt_header") {
            SectionHeader(
                title = "Campuses (${console.verifiedColleges.size})",
                actionLabel = if (showAddCollege) "Close" else "+ Add",
                onAction = { showAddCollege = !showAddCollege }
            )
        }

        item(key = "add_college_form") {
            AnimatedVisibility(visible = showAddCollege) {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = collegeName,
                            onValueChange = { collegeName = it },
                            label = { Text("University name") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = collegeCity,
                            onValueChange = { collegeCity = it },
                            label = { Text("City") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = collegeDepts,
                            onValueChange = { collegeDepts = it },
                            label = { Text("Departments") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = collegeHostels,
                            onValueChange = { collegeHostels = it },
                            label = { Text("Hostels") },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = collegeName.trim().length >= 2 && collegeCity.trim().length >= 2,
                            onClick = {
                                viewModel.adminAddVerifiedCollege(
                                    formatUniversityName(collegeName),
                                    formatUniversityName(collegeCity),
                                    collegeDepts,
                                    collegeHostels
                                )
                                collegeName = ""
                                collegeCity = ""
                                showAddCollege = false
                            },
                            shape = ControlShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Campus", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        items(console.verifiedColleges, key = { "vcol_${it.id}" }) { col ->
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = formatUniversityName(col.name),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(Icons.Default.Verified, contentDescription = null, tint = BrandGreen, modifier = Modifier.size(15.dp))
                        }
                        val studentLabel = if (col.memberCount == 1L) "1 student" else "${col.memberCount} students"
                        Text(
                            text = "${formatUniversityName(col.city)} · $studentLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { viewModel.adminDeleteVerifiedCollege(col) },
                        shape = ControlShape,
                        colors = ButtonDefaults.textButtonColors(contentColor = RedAlert),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Remove", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        item(key = "users_dir_header") {
            SectionHeader(title = "Users (${console.allUsers.size})")
        }

        item(key = "users_search") {
            OutlinedTextField(
                value = userSearch,
                onValueChange = { userSearch = it },
                label = { Text("Search users") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filteredUsers, key = { "usr_${it.userId}" }) { user ->
            val role = UserRole.fromRaw(user.role)
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UserAvatar(
                        photoBase64 = user.avatarPhotoBase64,
                        avatarColorHex = user.avatarColorHex,
                        displayName = user.displayName,
                        size = 42.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "@${user.username} · LV ${user.level} · ${user.xp} XP",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    when (role) {
                        UserRole.ADMIN -> StatBadgeChip(
                            icon = Icons.Default.AdminPanelSettings,
                            label = "ADMIN",
                            containerColor = BrandGreenSoft,
                            contentColor = BrandGreen
                        )
                        UserRole.ORGANISER -> OutlinedButton(
                            onClick = { viewModel.adminUpdateUserRole(user, UserRole.STUDENT) },
                            shape = ControlShape,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Organiser", maxLines = 1, softWrap = false)
                        }
                        UserRole.STUDENT -> OutlinedButton(
                            onClick = { viewModel.adminUpdateUserRole(user, UserRole.ORGANISER) },
                            shape = ControlShape,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Promote", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAuditTab(console: AdminConsoleData) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (console.auditLogs.isEmpty()) {
            item(key = "empty_audit") {
                EmptyStateCard(
                    icon = Icons.Default.History,
                    title = "No audit logs"
                )
            }
        } else {
            items(console.auditLogs, key = { it.id }) { log ->
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(log.action, style = MaterialTheme.typography.labelLarge, color = BrandGreen, fontWeight = FontWeight.Bold)
                            Text(log.targetType, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(log.details, style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                        Text(log.actorEmail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = BrandGreen,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
