package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.Challenge
import com.example.domain.model.ChallengeCreatorRole
import com.example.domain.model.CollegeCommunity
import com.example.domain.model.CompetitionScope
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VerificationMode
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ReportAppealDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatBadgeChip
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberStreak
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.OnIndigoContainer
import com.example.ui.theme.VioletSoft
import com.example.ui.theme.VioletXp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChallengesCommunityScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    searchResults: List<UserProfile>,
    isSearching: Boolean
) {
    var subTab by remember { mutableIntStateOf(0) }
    var rulePreviewChallenge by remember { mutableStateOf<Challenge?>(null) }
    var showCreateChallengeDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showOrganiserApplyCollege by remember { mutableStateOf<CollegeCommunity?>(null) }
    var showCreateCompetitionDialog by remember { mutableStateOf(false) }
    var reportingChallenge by remember { mutableStateOf<Challenge?>(null) }

    val membershipsById = remember(data.challengeMemberships) {
        data.challengeMemberships.associateBy { it.challengeId }
    }
    val userRole = UserRole.fromRaw(data.profile?.role)
    val canCreateOfficial = userRole == UserRole.ORGANISER || userRole == UserRole.ADMIN

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Challenges") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Friends & Groups") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("Campus") })
        }

        when (subTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Challenge Centre", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Preview rules before joining · Single XP per verified activity",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { showCreateChallengeDialog = true },
                                modifier = Modifier.testTag("new_challenge_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Create")
                            }
                        }
                    }

                    items(data.challenges, key = { it.id }) { ch ->
                        val mem = membershipsById[ch.id]
                        val isJoined = mem != null && mem.status != "LEFT"
                        ChallengeCard(
                            challenge = ch,
                            currentProgress = mem?.currentProgress ?: 0L,
                            membershipStatus = mem?.status,
                            isJoined = isJoined,
                            onPreviewRules = { rulePreviewChallenge = ch },
                            onLeave = { viewModel.leaveChallenge(ch.id) },
                            onReport = { reportingChallenge = ch }
                        )
                    }
                }
            }

            1 -> {
                var searchQuery by remember { mutableStateOf("") }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Find Students",
                            subtitle = "Only public profiles appear in student search (Rule 6)"
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Search username, name, or college") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("student_search_input")
                            )
                            Button(
                                onClick = { viewModel.searchStudents(searchQuery) },
                                modifier = Modifier.height(54.dp).testTag("student_search_button")
                            ) {
                                if (isSearching) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Search, contentDescription = "Search")
                                }
                            }
                        }
                    }

                    if (searchResults.isNotEmpty()) {
                        items(searchResults, key = { "sr_${it.userId}" }) { student ->
                            val alreadyLinked = data.friendships.any { it.userIds.contains(student.userId) }
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(student.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "@${student.username} · Lvl ${student.level} ${student.collegeName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        enabled = !alreadyLinked,
                                        onClick = { viewModel.sendFriendRequest(student) }
                                    ) {
                                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (alreadyLinked) "Linked" else "Add")
                                    }
                                }
                            }
                        }
                    }

                    // Friend Requests & Friends
                    val incoming = data.friendships.filter { it.status == "PENDING" && it.recipientId == data.userId }
                    val accepted = data.friendships.filter { it.status == "ACCEPTED" }
                    if (incoming.isNotEmpty()) {
                        item { SectionHeader(title = "Incoming Friend Requests (${incoming.size})") }
                        items(incoming, key = { "req_${it.id}" }) { req ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${req.requesterName} wants to connect", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(onClick = { viewModel.respondFriendRequest(req.id, false) }) { Text("Decline") }
                                        Button(onClick = { viewModel.respondFriendRequest(req.id, true) }) { Text("Accept") }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(title = "Friends (${accepted.size})", subtitle = "Only shared habits and public stats are visible")
                    }
                    if (accepted.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Groups,
                                title = "No friends connected yet",
                                message = "Search for classmates above to share milestones and study goals."
                            )
                        }
                    } else {
                        items(accepted, key = { "fr_${it.id}" }) { fr ->
                            val friendName = if (fr.requesterId == data.userId) fr.recipientName else fr.requesterName
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(friendName, style = MaterialTheme.typography.titleSmall)
                                    StatBadgeChip(
                                        icon = Icons.Default.Check,
                                        label = "Connected",
                                        containerColor = EmeraldSoft,
                                        contentColor = EmeraldSuccess
                                    )
                                }
                            }
                        }
                    }

                    // Private Study Groups (SOC-09..16)
                    item {
                        SectionHeader(
                            title = "Private Study Groups (${data.studyGroups.size})",
                            subtitle = "Team up around a shared goal",
                            actionLabel = "+ New Group",
                            onAction = { showCreateGroupDialog = true }
                        )
                    }
                    items(data.studyGroups, key = { "grp_${it.id}" }) { grp ->
                        val ratio = (grp.sharedGoalProgress.toFloat() / grp.sharedGoalTarget.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(grp.name, style = MaterialTheme.typography.titleMedium)
                                    Text("Code: ${grp.inviteCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(grp.sharedGoalTitle, style = MaterialTheme.typography.bodySmall)
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                                    strokeCap = StrokeCap.Round
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${grp.sharedGoalProgress} / ${grp.sharedGoalTarget} ${grp.sharedGoalUnit}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    OutlinedButton(onClick = { viewModel.contributeGroupGoal(grp.id, 1L) }) {
                                        Text("+1 ${grp.sharedGoalUnit}")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Verified College Communities",
                            subtitle = "Rule 5: Official college privileges require Admin verification"
                        )
                    }
                    items(data.colleges, key = { it.id }) { col ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(col.name, style = MaterialTheme.typography.titleMedium)
                                            Icon(Icons.Default.Verified, contentDescription = "Verified college", tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                                        }
                                        Text("${col.city} · ${col.memberCount} students", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (!canCreateOfficial) {
                                        OutlinedButton(onClick = { showOrganiserApplyCollege = col }) {
                                            Text("Apply Organiser")
                                        }
                                    } else {
                                        StatBadgeChip(
                                            icon = Icons.Default.Verified,
                                            label = "Organiser",
                                            containerColor = EmeraldSoft,
                                            contentColor = EmeraldSuccess
                                        )
                                    }
                                }
                                Text(
                                    "Departments: ${col.departments.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Hostels: ${col.hostels.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Campus & Friend Competitions",
                            subtitle = "Transparent rules · Hostel & department leagues for approved organisers",
                            actionLabel = "+ Host",
                            onAction = { showCreateCompetitionDialog = true }
                        )
                    }

                    if (data.competitions.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.School,
                                title = "No live competitions yet",
                                message = "Host an Individual, Friends, or Campus league with transparent XP rules.",
                                actionLabel = "Create Competition",
                                onAction = { showCreateCompetitionDialog = true }
                            )
                        }
                    } else {
                        items(data.competitions, key = { it.id }) { comp ->
                            val entered = comp.participantUids.contains(data.userId)
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(comp.title, style = MaterialTheme.typography.titleMedium)
                                        StatBadgeChip(
                                            icon = Icons.Default.EmojiEvents,
                                            label = comp.scope,
                                            containerColor = IndigoContainer,
                                            contentColor = OnIndigoContainer
                                        )
                                    }
                                    Text(comp.rulesSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${comp.participantUids.size} entrants · ${comp.targetUnit}", style = MaterialTheme.typography.labelSmall)
                                        Button(
                                            enabled = !entered,
                                            onClick = { viewModel.joinCompetition(comp.id) }
                                        ) {
                                            Text(if (entered) "Entered" else "Register")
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

    // Rule Preview Dialog (CHL-21)
    rulePreviewChallenge?.let { ch ->
        val joined = membershipsById[ch.id]?.let { it.status != "LEFT" } ?: false
        AlertDialog(
            onDismissRequest = { rulePreviewChallenge = null },
            title = { Text("Challenge Rule Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(ch.title, style = MaterialTheme.typography.titleMedium)
                    Text(ch.description, style = MaterialTheme.typography.bodyMedium)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Target: ${ch.targetValue} ${ch.unit} over ${ch.durationDays} days", style = MaterialTheme.typography.labelLarge)
                            Text("Verification: ${ch.verificationMode} (Rule 8: lightweight unless justified)", style = MaterialTheme.typography.bodySmall)
                            Text("Rules: ${ch.rulesSummary}", style = MaterialTheme.typography.bodySmall)
                            Text("Completion Bonus: +${ch.xpReward} XP · +${ch.coinReward} virtual coins", style = MaterialTheme.typography.labelSmall, color = VioletXp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !joined,
                    onClick = {
                        viewModel.joinChallenge(ch)
                        rulePreviewChallenge = null
                    },
                    modifier = Modifier.testTag("confirm_join_challenge_button")
                ) {
                    Text(if (joined) "Already Joined" else "Accept Rules & Join")
                }
            },
            dismissButton = {
                TextButton(onClick = { rulePreviewChallenge = null }) { Text("Close") }
            }
        )
    }

    if (showCreateChallengeDialog) {
        CreateChallengeDialog(
            canCreateOfficial = canCreateOfficial,
            onDismiss = { showCreateChallengeDialog = false },
            onCreate = { title, desc, cat, target, unit, days, rules, official ->
                viewModel.createChallenge(
                    title = title,
                    description = desc,
                    category = cat,
                    targetValue = target,
                    unit = unit,
                    durationDays = days,
                    visibility = "PUBLIC",
                    verificationMode = VerificationMode.SELF,
                    rulesSummary = rules,
                    officialCollegeRequested = official
                )
                showCreateChallengeDialog = false
            }
        )
    }

    if (showCreateGroupDialog) {
        CreateStudyGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { name, desc, goalTitle, target, unit ->
                viewModel.createStudyGroup(name, desc, goalTitle, target, unit)
                showCreateGroupDialog = false
            }
        )
    }

    showOrganiserApplyCollege?.let { col ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showOrganiserApplyCollege = null },
            title = { Text("Apply as College Organiser") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("College: ${col.name}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Rule 5: Students cannot self-approve. Platform administrators review and audit every request.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Your role / club / hostel leadership details") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 5,
                    onClick = {
                        viewModel.submitOrganiserRequest(col, reason)
                        showOrganiserApplyCollege = null
                    }
                ) { Text("Submit Application") }
            },
            dismissButton = { TextButton(onClick = { showOrganiserApplyCollege = null }) { Text("Cancel") } }
        )
    }

    if (showCreateCompetitionDialog) {
        CreateCompetitionDialog(
            canCreateCampusScope = canCreateOfficial,
            onDismiss = { showCreateCompetitionDialog = false },
            onCreate = { title, desc, scope, rules ->
                viewModel.createCompetition(title, desc, scope, rules, "XP")
                showCreateCompetitionDialog = false
            }
        )
    }

    reportingChallenge?.let { ch ->
        ReportAppealDialog(
            defaultTargetType = "CHALLENGE",
            defaultTargetId = ch.id,
            onDismiss = { reportingChallenge = null },
            onSubmit = { type, id, reason, details ->
                viewModel.submitReportOrAppeal(type, id, reason, details)
                reportingChallenge = null
            }
        )
    }
}

@Composable
private fun ChallengeCard(
    challenge: Challenge,
    currentProgress: Long,
    membershipStatus: String?,
    isJoined: Boolean,
    onPreviewRules: () -> Unit,
    onLeave: () -> Unit,
    onReport: () -> Unit
) {
    val ratio = (currentProgress.toFloat() / challenge.targetValue.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    val badgeText = when {
        challenge.officialCollege -> "OFFICIAL COLLEGE"
        challenge.creatorRole == ChallengeCreatorRole.PLATFORM.name -> "PLATFORM"
        else -> "STUDENT"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = when {
                        challenge.officialCollege -> EmeraldSoft
                        challenge.creatorRole == ChallengeCreatorRole.PLATFORM.name -> VioletSoft
                        else -> AmberSoft
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$badgeText · ${challenge.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            challenge.officialCollege -> EmeraldSuccess
                            challenge.creatorRole == ChallengeCreatorRole.PLATFORM.name -> VioletXp
                            else -> AmberStreak
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(onClick = onReport) {
                    Icon(Icons.Default.Flag, contentDescription = "Report challenge", modifier = Modifier.size(18.dp))
                }
            }

            Text(challenge.title, style = MaterialTheme.typography.titleMedium)
            Text(challenge.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (isJoined) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (membershipStatus == "COMPLETED") "Completed!" else "Progress: $currentProgress / ${challenge.targetValue} ${challenge.unit}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text("+${challenge.xpReward} XP reward", style = MaterialTheme.typography.labelSmall, color = VioletXp)
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${challenge.targetValue} ${challenge.unit} · ${challenge.durationDays}d",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isJoined) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onPreviewRules) { Text("Rules") }
                        if (membershipStatus != "COMPLETED") {
                            TextButton(onClick = onLeave) { Text("Leave") }
                        }
                    }
                } else {
                    Button(
                        onClick = onPreviewRules,
                        modifier = Modifier.testTag("preview_join_challenge_${challenge.id}")
                    ) {
                        Text("Preview & Join")
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateChallengeDialog(
    canCreateOfficial: Boolean,
    onDismiss: () -> Unit,
    onCreate: (title: String, desc: String, cat: String, target: Long, unit: String, days: Long, rules: String, official: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Study") }
    var targetStr by remember { mutableStateOf("10") }
    var unit by remember { mutableStateOf("sessions") }
    var daysStr by remember { mutableStateOf("7") }
    var rules by remember { mutableStateOf("Self-check daily progress. Duplicate XP prevented.") }
    var official by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Challenge") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (3+ chars)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (3+ chars)") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetStr,
                        onValueChange = { targetStr = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Target") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = daysStr,
                    onValueChange = { daysStr = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Duration (days)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = rules, onValueChange = { rules = it }, label = { Text("Transparent rules") }, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformCatalogs.categories.take(5).forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                if (canCreateOfficial) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Official College Challenge", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = official, onCheckedChange = { official = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().length >= 3 && desc.trim().length >= 3 && rules.trim().length >= 3 && unit.trim().isNotEmpty(),
                onClick = {
                    onCreate(
                        title,
                        desc,
                        category,
                        (targetStr.toLongOrNull() ?: 7L).coerceAtLeast(1L),
                        unit,
                        (daysStr.toLongOrNull() ?: 7L).coerceAtLeast(1L),
                        rules,
                        official
                    )
                }
            ) { Text("Publish") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateStudyGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String, goalTitle: String, target: Long, unit: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var goalTitle by remember { mutableStateOf("Weekly Group Study Target") }
    var targetStr by remember { mutableStateOf("30") }
    var unit by remember { mutableStateOf("sessions") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Private Study Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Group name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = goalTitle, onValueChange = { goalTitle = it }, label = { Text("Shared group goal") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetStr,
                        onValueChange = { targetStr = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Target") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().length >= 2 && unit.trim().isNotEmpty(),
                onClick = { onCreate(name, desc, goalTitle, (targetStr.toLongOrNull() ?: 20L).coerceAtLeast(1L), unit) }
            ) { Text("Create Group") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateCompetitionDialog(
    canCreateCampusScope: Boolean,
    onDismiss: () -> Unit,
    onCreate: (title: String, desc: String, scope: CompetitionScope, rules: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(CompetitionScope.FRIENDS) }
    var rules by remember { mutableStateOf("Ranked fairly by verified activity XP earned during event.") }

    val availableScopes = if (canCreateCampusScope) {
        CompetitionScope.entries
    } else {
        listOf(CompetitionScope.INDIVIDUAL, CompetitionScope.FRIENDS, CompetitionScope.GROUP)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Host Competition") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (3+ chars)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (3+ chars)") }, modifier = Modifier.fillMaxWidth())
                Text("Competition Scope", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableScopes.forEach { s ->
                        FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(s.name) })
                    }
                }
                OutlinedTextField(value = rules, onValueChange = { rules = it }, label = { Text("Rules & scoring") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().length >= 3 && desc.trim().length >= 3 && rules.trim().length >= 3,
                onClick = { onCreate(title, desc, scope, rules) }
            ) { Text("Launch") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
