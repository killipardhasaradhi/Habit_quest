package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import com.example.ui.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MoreVert
import com.example.ui.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.Friendship
import com.example.domain.model.GroupChallenge
import com.example.domain.model.StudyGroup
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatBadgeChip
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.RedAlert

@Composable
fun GroupThreadScreen(
    group: StudyGroup,
    challenges: List<GroupChallenge>,
    friendships: List<Friendship>,
    currentUserId: String,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onAddFriends: (List<Pair<String, String>>) -> Unit,
    onCreateChallenge: (title: String, description: String, targetValue: Long, unit: String) -> Unit,
    onLogProgress: (challenge: GroupChallenge, delta: Long, markComplete: Boolean) -> Unit,
    onDeleteChallenge: (challengeId: String) -> Unit,
    onLeaveGroup: () -> Unit = {},
    onDeleteGroup: () -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val isLeader = group.leaderId == currentUserId || isAdmin
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var showAddFriends by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var confirmDeleteGroup by remember { mutableStateOf(false) }
    var titleInput by remember { mutableStateOf("") }
    var descInput by remember { mutableStateOf("") }
    var targetInput by remember { mutableStateOf("10") }
    var unitInput by remember { mutableStateOf("sessions") }
    var showDetailsComposer by remember { mutableStateOf(false) }

    val availableFriends = remember(friendships, group.memberIds, currentUserId) {
        friendships.filter { it.status == "ACCEPTED" }
            .mapNotNull { fr ->
                val fid = if (fr.requesterId == currentUserId) fr.recipientId else fr.requesterId
                val fname = if (fr.requesterId == currentUserId) fr.recipientName else fr.requesterName
                if (fid.isNotBlank() && !group.memberIds.contains(fid)) {
                    fid to fname.ifBlank { "Friend" }
                } else null
            }
            .distinctBy { it.first }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(challenges.size) {
        if (challenges.isNotEmpty()) {
            listState.animateScrollToItem(challenges.size - 1)
        }
    }

    val memberNamesPreview = remember(group.memberIds, group.memberNames, currentUserId) {
        group.memberIds.map { uid ->
            if (uid == currentUserId) "You" else group.memberNames[uid]?.ifBlank { "Member" } ?: "Member"
        }.joinToString(", ")
    }

    val groupInitials = remember(group.name) {
        val parts = group.name.trim().split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.isNotEmpty() -> parts[0].take(2).uppercase()
            else -> "CG"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) {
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
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("group_thread_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to groups")
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(ControlShape)
                            .background(BrandGreenSoft)
                            .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = groupInitials,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = BrandGreen
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (group.leaderId == currentUserId) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = BrandGreen,
                                    border = BorderStroke(1.dp, BrandGreen.copy(alpha = 0.5f)),
                                    shape = ControlShape
                                ) {
                                    Text(
                                        text = "Creator",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${group.memberIds.size} · $memberNamesPreview",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }

                    IconButton(
                        onClick = { showAddFriends = !showAddFriends },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("group_add_friend_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = "Add friends to group",
                            tint = if (showAddFriends) BrandGreen else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("group_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Group options"
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            if (group.inviteCode.isNotBlank()) {
                                DropdownMenuItem(
                                    text = { Text("Copy code (${group.inviteCode})") },
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        clipboard.setText(AnnotatedString(group.inviteCode))
                                        onShowMessage("Copied group code ${group.inviteCode}")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share group invite") },
                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Join \"${group.name}\" on HabitQuest using group invite code: ${group.inviteCode}"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share Group Code"))
                                    }
                                )
                            }
                            if (group.leaderId != currentUserId) {
                                DropdownMenuItem(
                                    text = { Text("Leave group", color = RedAlert) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = RedAlert) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onLeaveGroup()
                                    }
                                )
                            }
                            if (isLeader) {
                                DropdownMenuItem(
                                    text = { Text("Delete group", color = RedAlert) },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = RedAlert) },
                                    onClick = {
                                        showOverflowMenu = false
                                        confirmDeleteGroup = true
                                    }
                                )
                            }
                        }
                    }
                }
                if (group.description.isNotBlank()) {
                    Text(
                        text = group.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }
        }

        AnimatedVisibility(
            visible = showAddFriends,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Add Friends",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = group.inviteCode,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (availableFriends.isEmpty()) {
                        Text(
                            text = "No other connected friends to add.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableFriends.forEach { (fid, fname) ->
                                FilledTonalButton(
                                    onClick = { onAddFriends(listOf(fid to fname)) },
                                    shape = ControlShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("add_friend_to_group_$fid")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(fname, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (challenges.isEmpty()) {
                item(key = "thread_empty") {
                    EmptyStateCard(
                        icon = Icons.Default.EmojiEvents,
                        title = "No challenges yet"
                    )
                }
            } else {
                items(challenges, key = { it.id }) { ch ->
                    GroupChallengeBubble(
                        challenge = ch,
                        group = group,
                        currentUserId = currentUserId,
                        canDelete = isLeader,
                        onLogProgress = { delta, markComplete -> onLogProgress(ch, delta, markComplete) },
                        onDelete = { onDeleteChallenge(ch.id) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = showDetailsComposer,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = descInput,
                                onValueChange = { descInput = it },
                                label = { Text("Note (optional)") },
                                singleLine = true,
                                shape = ControlShape,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = targetInput,
                                    onValueChange = { targetInput = it.filter { c -> c.isDigit() }.take(5) },
                                    label = { Text("Target") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = ControlShape,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = unitInput,
                                    onValueChange = { unitInput = it },
                                    label = { Text("Unit") },
                                    singleLine = true,
                                    shape = ControlShape,
                                    modifier = Modifier.weight(1.2f)
                                )
                            }
                        }
                    }

                    val targetDisplay = targetInput.toLongOrNull() ?: 10L
                    val unitDisplay = unitInput.ifBlank { "sessions" }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { showDetailsComposer = !showDetailsComposer },
                            shape = ControlShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Goal: $targetDisplay $unitDisplay",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (group.inviteCode.isNotBlank()) {
                            Text(
                                text = "Code ${group.inviteCode}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .clip(ControlShape)
                                    .clickable {
                                        clipboard.setText(AnnotatedString(group.inviteCode))
                                        onShowMessage("Copied group code ${group.inviteCode}")
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            placeholder = {
                                Text("Post challenge ($targetDisplay $unitDisplay)…", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            singleLine = true,
                            shape = ControlShape,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("group_challenge_title_input")
                        )

                        val canSend = titleInput.trim().length >= 2 && unitInput.trim().isNotEmpty()
                        val sendInteraction = remember { MutableInteractionSource() }
                        FilledIconButton(
                            enabled = canSend,
                            onClick = {
                                val target = (targetInput.toLongOrNull() ?: 10L).coerceAtLeast(1L)
                                onCreateChallenge(titleInput.trim(), descInput.trim(), target, unitInput.trim())
                                titleInput = ""
                                descInput = ""
                                showDetailsComposer = false
                            },
                            interactionSource = sendInteraction,
                            shape = ControlShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .pressScale(sendInteraction, enabled = canSend)
                                .testTag("send_group_challenge_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send challenge to group")
                        }
                    }
                }
            }
        }
    }

    if (confirmDeleteGroup) {
        AlertDialog(
            onDismissRequest = { confirmDeleteGroup = false },
            title = { Text("Delete \"${group.name}\"?") },
            text = { Text("Delete this group and its challenges for everyone?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteGroup = false
                        onDeleteGroup()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteGroup = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun GroupChallengeBubble(
    challenge: GroupChallenge,
    group: StudyGroup,
    currentUserId: String,
    canDelete: Boolean,
    onLogProgress: (delta: Long, markComplete: Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMine = challenge.creatorId == currentUserId
    val bubbleColor = if (isMine) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface

    val allMemberIds = remember(group.memberIds, challenge.progressByUser, currentUserId) {
        (group.memberIds + challenge.progressByUser.keys).distinct()
            .sortedWith(
                compareByDescending<String> { it == currentUserId }
                    .thenByDescending { challenge.progressByUser[it] ?: 0L }
            )
    }

    val myProgress = challenge.progressByUser[currentUserId] ?: 0L
    val isMyDone = myProgress >= challenge.targetValue
    val step = when {
        challenge.targetValue >= 100L -> 10L
        challenge.targetValue >= 25L -> 5L
        else -> 1L
    }

    val borderColor = if (isMine) BrandGreen.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = CardShape,
            color = bubbleColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.widthIn(min = 250.dp, max = 340.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isMine) "You" else challenge.creatorName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = BrandGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            shape = ControlShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = "${challenge.targetValue} ${challenge.unit}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (canDelete) {
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("delete_group_challenge_${challenge.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete group challenge",
                                    tint = RedAlert,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = challenge.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (challenge.description.isNotBlank()) {
                        Text(
                            text = challenge.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    allMemberIds.forEach { uid ->
                        val memberLabel = if (uid == currentUserId) {
                            "You"
                        } else {
                            challenge.memberNames[uid]?.ifBlank { null }
                                ?: group.memberNames[uid]?.ifBlank { null }
                                ?: "Member"
                        }
                        val prog = (challenge.progressByUser[uid] ?: 0L).coerceAtMost(challenge.targetValue)
                        val memberDone = prog >= challenge.targetValue
                        val ratio = (prog.toFloat() / challenge.targetValue.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val animatedRatio by animateFloatAsState(
                            targetValue = ratio,
                            animationSpec = spring(stiffness = Spring.StiffnessLow),
                            label = "memberProg_$uid"
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (memberDone) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Completed",
                                            tint = BrandGreen,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = memberLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (uid == currentUserId) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$prog / ${challenge.targetValue} ${challenge.unit}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (memberDone) BrandGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (memberDone) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                            LinearProgressIndicator(
                                progress = { animatedRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = if (memberDone) BrandGreen else MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.background,
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }

                if (isMyDone) {
                    StatBadgeChip(
                        icon = Icons.Default.CheckCircle,
                        label = "Completed",
                        containerColor = BrandGreenSoft,
                        contentColor = BrandGreen
                    )
                } else {
                    var showCustomLog by remember { mutableStateOf(false) }
                    var customDeltaStr by remember { mutableStateOf("") }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val stepInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = { onLogProgress(step, false) },
                            interactionSource = stepInteraction,
                            shape = ControlShape,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(stepInteraction)
                                .testTag("step_group_challenge_${challenge.id}")
                        ) {
                            Text(
                                text = "+$step",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                customDeltaStr = ""
                                showCustomLog = true
                            },
                            shape = ControlShape,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("log_custom_group_challenge_${challenge.id}")
                        ) {
                            Text("Log", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                        val doneInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = { onLogProgress(challenge.targetValue, true) },
                            interactionSource = doneInteraction,
                            shape = ControlShape,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .pressScale(doneInteraction)
                                .testTag("complete_group_challenge_${challenge.id}")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Done", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }

                    if (showCustomLog) {
                        AlertDialog(
                            onDismissRequest = { showCustomLog = false },
                            title = { Text("Log ${challenge.unit}") },
                            text = {
                                OutlinedTextField(
                                    value = customDeltaStr,
                                    onValueChange = { customDeltaStr = it.filter { ch -> ch.isDigit() }.take(5) },
                                    label = { Text("Add ${challenge.unit} (now $myProgress / ${challenge.targetValue})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = ControlShape,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            confirmButton = {
                                Button(
                                    enabled = (customDeltaStr.toLongOrNull() ?: 0L) > 0L,
                                    onClick = {
                                        val amount = customDeltaStr.toLongOrNull() ?: 1L
                                        showCustomLog = false
                                        onLogProgress(amount, false)
                                    }
                                ) {
                                    Text("Add")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showCustomLog = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
