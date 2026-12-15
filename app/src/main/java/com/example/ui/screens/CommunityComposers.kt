package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.example.ui.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.CollegeCommunity
import com.example.domain.model.CompetitionScope
import com.example.domain.model.PlatformCatalogs
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.formatUniversityName
import com.example.ui.components.pressScale
import com.example.ui.theme.ControlShape

@Composable
fun CreateChallengeScreen(
    canCreateOfficial: Boolean,
    onBack: () -> Unit,
    onCreate: (title: String, desc: String, cat: String, target: Long, unit: String, days: Long, visibility: String, rules: String, official: Boolean) -> Unit
) {
    BackHandler(onBack = onBack)

    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Study") }
    var targetStr by remember { mutableStateOf("10") }
    var unit by remember { mutableStateOf("sessions") }
    var daysStr by remember { mutableStateOf("7") }
    var visibility by remember { mutableStateOf("PUBLIC") }
    var rules by remember { mutableStateOf("Log daily progress.") }
    var official by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Create Challenge",
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title (3+ chars)") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Description (3+ chars)") },
                minLines = 2,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = targetStr,
                    onValueChange = { targetStr = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text("Target") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = ControlShape,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit") },
                    singleLine = true,
                    shape = ControlShape,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = daysStr,
                onValueChange = { daysStr = it.filter { c -> c.isDigit() }.take(3) },
                label = { Text("Duration (days)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = rules,
                onValueChange = { rules = it },
                label = { Text("Rules") },
                minLines = 2,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Category", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlatformCatalogs.categories.take(6).forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        shape = ControlShape,
                        label = { Text(cat) }
                    )
                }
            }
            Text("Visibility", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = visibility == "PUBLIC",
                    onClick = { visibility = "PUBLIC" },
                    shape = ControlShape,
                    label = { Text("Public Arena") }
                )
                FilterChip(
                    selected = visibility == "PRIVATE",
                    onClick = {
                        visibility = "PRIVATE"
                        official = false
                    },
                    shape = ControlShape,
                    label = { Text("Invite Code Only") }
                )
            }
            if (canCreateOfficial && visibility == "PUBLIC") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Official Campus Challenge", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = official, onCheckedChange = { official = it })
                }
            }
            Spacer(Modifier.height(4.dp))
            val submitInteraction = remember { MutableInteractionSource() }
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
                        visibility,
                        rules,
                        official
                    )
                },
                interactionSource = submitInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(submitInteraction)
            ) {
                Text("Publish Challenge", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun CreateStudyGroupScreen(
    acceptedFriends: List<Pair<String, String>>,
    onBack: () -> Unit,
    onCreate: (name: String, desc: String, selectedFriends: List<Pair<String, String>>) -> Unit
) {
    BackHandler(onBack = onBack)

    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedFriendIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "New Group",
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Group name (2+ chars)") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("group_name_input")
            )
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Focus (optional)") },
                minLines = 2,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Add Friends (${selectedFriendIds.size})",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
            )
            if (acceptedFriends.isEmpty()) {
                Text(
                    text = "No connected friends yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    acceptedFriends.forEach { (uid, friendName) ->
                        val isSelected = selectedFriendIds.contains(uid)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedFriendIds = if (isSelected) selectedFriendIds - uid else selectedFriendIds + uid
                            },
                            shape = ControlShape,
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            label = { Text(friendName) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            val submitInteraction = remember { MutableInteractionSource() }
            Button(
                enabled = name.trim().length >= 2,
                onClick = {
                    val chosen = acceptedFriends.filter { selectedFriendIds.contains(it.first) }
                    onCreate(name.trim(), desc.trim(), chosen)
                },
                interactionSource = submitInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(submitInteraction)
                    .testTag("create_group_submit_button")
            ) {
                Text("Create Group", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun RequestCampusVerificationScreen(
    onBack: () -> Unit,
    onSubmit: (collegeName: String, city: String, departmentsCsv: String, hostelsCsv: String, reason: String) -> Unit
) {
    BackHandler(onBack = onBack)

    var collegeName by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var departmentsCsv by remember { mutableStateOf("") }
    var hostelsCsv by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Request Campus",
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = collegeName,
                onValueChange = { collegeName = it },
                label = { Text("University or College Name") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("campus_name_input")
            )
            OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                label = { Text("City") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("campus_city_input")
            )
            OutlinedTextField(
                value = departmentsCsv,
                onValueChange = { departmentsCsv = it },
                label = { Text("Departments (comma separated)") },
                placeholder = { Text("e.g. CSE, ECE, MECH") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = hostelsCsv,
                onValueChange = { hostelsCsv = it },
                label = { Text("Hostels (comma separated)") },
                placeholder = { Text("e.g. North Hall, South Hall") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Verification note (5+ chars)") },
                minLines = 3,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("campus_reason_input")
            )
            Spacer(Modifier.height(4.dp))
            val submitInteraction = remember { MutableInteractionSource() }
            Button(
                enabled = collegeName.trim().length >= 2 && city.trim().length >= 2 && reason.trim().length >= 5,
                onClick = {
                    onSubmit(
                        formatUniversityName(collegeName),
                        formatUniversityName(city),
                        departmentsCsv,
                        hostelsCsv,
                        reason
                    )
                },
                interactionSource = submitInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(submitInteraction)
                    .testTag("submit_campus_request_button")
            ) {
                Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Submit Request", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ApplyOrganiserScreen(
    college: CollegeCommunity,
    onBack: () -> Unit,
    onSubmit: (reason: String) -> Unit
) {
    BackHandler(onBack = onBack)

    var reason by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = formatUniversityName(college.name),
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Club or hostel role (5+ chars)") },
                minLines = 3,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            val submitInteraction = remember { MutableInteractionSource() }
            Button(
                enabled = reason.trim().length >= 5,
                onClick = { onSubmit(reason) },
                interactionSource = submitInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(submitInteraction)
            ) {
                Text("Submit Application", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun CreateCompetitionScreen(
    canCreateCampusScope: Boolean,
    onBack: () -> Unit,
    onCreate: (title: String, desc: String, scope: CompetitionScope, rules: String) -> Unit
) {
    BackHandler(onBack = onBack)

    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(CompetitionScope.FRIENDS) }
    var rules by remember { mutableStateOf("Ranked by XP.") }

    val availableScopes = if (canCreateCampusScope) {
        CompetitionScope.entries
    } else {
        listOf(CompetitionScope.INDIVIDUAL, CompetitionScope.FRIENDS, CompetitionScope.GROUP)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Host Competition",
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title (3+ chars)") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Description (3+ chars)") },
                minLines = 2,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Scope", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableScopes.forEach { s ->
                    FilterChip(
                        selected = scope == s,
                        onClick = { scope = s },
                        shape = ControlShape,
                        label = { Text(s.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
            OutlinedTextField(
                value = rules,
                onValueChange = { rules = it },
                label = { Text("Rules") },
                minLines = 2,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            val submitInteraction = remember { MutableInteractionSource() }
            Button(
                enabled = title.trim().length >= 3 && desc.trim().length >= 3 && rules.trim().length >= 3,
                onClick = { onCreate(title, desc, scope, rules) },
                interactionSource = submitInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(submitInteraction)
            ) {
                Text("Launch Competition", fontWeight = FontWeight.Bold)
            }
        }
    }
}
