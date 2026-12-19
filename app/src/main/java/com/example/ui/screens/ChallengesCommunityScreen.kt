package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import com.example.ui.icons.filled.EmojiEvents
import com.example.ui.icons.filled.Flag
import com.example.ui.icons.filled.Groups
import com.example.ui.icons.filled.Key
import com.example.ui.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import com.example.ui.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import com.example.ui.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.Challenge
import com.example.domain.model.ChallengeCreatorRole
import com.example.domain.model.CollegeCommunity
import com.example.domain.model.Competition
import com.example.domain.model.StudyGroup
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VerificationMode
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InlineReportCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedPillTabs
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

private sealed interface CommunityComposerMode {
    data object Browse : CommunityComposerMode
    data object NewChallenge : CommunityComposerMode
    data object NewGroup : CommunityComposerMode
    data class OpenGroupThread(val groupId: String) : CommunityComposerMode
    data class ApplyOrganiser(val college: CollegeCommunity) : CommunityComposerMode
    data object RequestCampus : CommunityComposerMode
    data object NewCompetition : CommunityComposerMode
}

@Composable
fun ChallengesCommunityScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    searchResults: List<UserProfile>,
    isSearching: Boolean,
    onHideAppChrome: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var subTab by remember { mutableIntStateOf(0) }
    var composerMode by remember { mutableStateOf<CommunityComposerMode>(CommunityComposerMode.Browse) }
    var expandedRulesId by remember { mutableStateOf<String?>(null) }
    var reportingChallengeId by remember { mutableStateOf<String?>(null) }
    var showJoinChallengeCodeDialog by remember { mutableStateOf(false) }
    var challengeCodeInput by remember { mutableStateOf("") }
    var showJoinGroupCodeDialog by remember { mutableStateOf(false) }
    var groupCodeInput by remember { mutableStateOf("") }

    LaunchedEffect(composerMode) {
        onHideAppChrome(composerMode != CommunityComposerMode.Browse)
    }
    DisposableEffect(Unit) {
        onDispose { onHideAppChrome(false) }
    }

    val selectedGroupId by viewModel.selectedGroupId.collectAsStateWithLifecycle()
    val groupChallenges by viewModel.selectedGroupChallenges.collectAsStateWithLifecycle()
    val pendingEvidenceReviews by viewModel.pendingEvidenceReviews.collectAsStateWithLifecycle()
    val myCollegeMembershipRequests by viewModel.myCollegeMembershipRequests.collectAsStateWithLifecycle()

    LaunchedEffect(data.userId, data.friendships.size, data.isAdmin) {
        viewModel.refreshPendingEvidenceReviews()
    }

    LaunchedEffect(selectedGroupId, data.studyGroups) {
        val gid = selectedGroupId
        if (!gid.isNullOrBlank() && data.studyGroups.any { it.id == gid } && composerMode == CommunityComposerMode.NewGroup) {
            composerMode = CommunityComposerMode.OpenGroupThread(gid)
        }
    }

    val membershipsById = remember(data.challengeMemberships) {
        data.challengeMemberships.associateBy { it.challengeId }
    }
    val acceptedFriends = remember(data.friendships, data.userId) {
        data.friendships.filter { it.status == "ACCEPTED" }
            .mapNotNull { fr ->
                val fid = if (fr.requesterId == data.userId) fr.recipientId else fr.requesterId
                val fname = if (fr.requesterId == data.userId) fr.recipientName else fr.requesterName
                if (fid.isNotBlank()) fid to fname.ifBlank { "Friend" } else null
            }
            .distinctBy { it.first }
    }
    val userRole = UserRole.fromRaw(data.profile?.role)
    val canCreateOfficial = userRole == UserRole.ORGANISER || userRole == UserRole.ADMIN

    AnimatedContent(
        targetState = composerMode,
        transitionSpec = {
            if (targetState != CommunityComposerMode.Browse) {
                (slideInHorizontally(tween(150)) { it / 4 } + fadeIn(tween(150))) togetherWith
                    (slideOutHorizontally(tween(150)) { -it / 5 } + fadeOut(tween(150)))
            } else {
                (slideInHorizontally(tween(150)) { -it / 4 } + fadeIn(tween(150))) togetherWith
                    (slideOutHorizontally(tween(150)) { it / 5 } + fadeOut(tween(150)))
            }
        },
        label = "communityComposerAnim"
    ) { mode ->
        when (mode) {
            CommunityComposerMode.NewChallenge -> CreateChallengeScreen(
                canCreateOfficial = canCreateOfficial,
                onBack = { composerMode = CommunityComposerMode.Browse },
                onCreate = { title, desc, cat, target, unit, days, visibility, rules, official ->
                    viewModel.createChallenge(
                        title = title,
                        description = desc,
                        category = cat,
                        targetValue = target,
                        unit = unit,
                        durationDays = days,
                        visibility = visibility,
                        verificationMode = VerificationMode.SELF,
                        rulesSummary = rules,
                        officialCollegeRequested = official
                    )
                    composerMode = CommunityComposerMode.Browse
                }
            )

            CommunityComposerMode.NewGroup -> CreateStudyGroupScreen(
                acceptedFriends = acceptedFriends,
                onBack = { composerMode = CommunityComposerMode.Browse },
                onCreate = { name, desc, chosenFriends ->
                    viewModel.createStudyGroup(name, desc, chosenFriends)
                }
            )

            is CommunityComposerMode.OpenGroupThread -> {
                LaunchedEffect(mode.groupId) {
                    viewModel.selectGroup(mode.groupId)
                }
                val liveGroup = data.studyGroups.firstOrNull { it.id == mode.groupId }
                if (liveGroup == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Default.Groups,
                            title = "Group unavailable",
                            actionLabel = "Back to Groups",
                            onAction = {
                                viewModel.selectGroup(null)
                                composerMode = CommunityComposerMode.Browse
                            }
                        )
                    }
                } else {
                    GroupThreadScreen(
                        group = liveGroup,
                        challenges = groupChallenges,
                        friendships = data.friendships,
                        currentUserId = data.userId,
                        isAdmin = data.isAdmin,
                        onBack = {
                            viewModel.selectGroup(null)
                            composerMode = CommunityComposerMode.Browse
                        },
                        onAddFriends = { friends -> viewModel.addFriendsToGroup(liveGroup, friends) },
                        onCreateChallenge = { title, desc, target, unit ->
                            viewModel.createGroupChallenge(liveGroup, title, desc, target, unit)
                        },
                        onLogProgress = { ch, delta ->
                            viewModel.logGroupChallengeProgress(liveGroup.id, ch, delta)
                        },
                        onDeleteChallenge = { challengeId ->
                            viewModel.deleteGroupChallenge(liveGroup, challengeId)
                        },
                        onLeaveGroup = {
                            viewModel.leaveGroup(liveGroup)
                            composerMode = CommunityComposerMode.Browse
                        },
                        onDeleteGroup = {
                            viewModel.deleteGroup(liveGroup)
                            composerMode = CommunityComposerMode.Browse
                        },
                        onShowMessage = { msg -> viewModel.showMessage(msg) }
                    )
                }
            }

            is CommunityComposerMode.ApplyOrganiser -> ApplyOrganiserScreen(
                college = mode.college,
                onBack = { composerMode = CommunityComposerMode.Browse },
                onSubmit = { reason ->
                    viewModel.submitOrganiserRequest(mode.college, reason)
                    composerMode = CommunityComposerMode.Browse
                }
            )

            CommunityComposerMode.RequestCampus -> RequestCampusVerificationScreen(
                onBack = { composerMode = CommunityComposerMode.Browse },
                onSubmit = { collegeName, city, departmentsCsv, hostelsCsv, reason ->
                    viewModel.submitCampusVerificationRequest(collegeName, city, departmentsCsv, hostelsCsv, reason)
                    composerMode = CommunityComposerMode.Browse
                }
            )

            CommunityComposerMode.NewCompetition -> CreateCompetitionScreen(
                canCreateCampusScope = canCreateOfficial,
                onBack = { composerMode = CommunityComposerMode.Browse },
                onCreate = { title, desc, scope, rules ->
                    viewModel.createCompetition(title, desc, scope, rules, "XP")
                    composerMode = CommunityComposerMode.Browse
                }
            )

            CommunityComposerMode.Browse -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    SegmentedPillTabs(
                        tabs = listOf("Challenges", "Groups", "Campus"),
                        selectedIndex = subTab,
                        onSelect = { subTab = it }
                    )

                    AnimatedContent(
                        targetState = subTab,
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                        label = "communityTabAnim"
                    ) { tab ->
                        when (tab) {
                            0 -> {
                                var challengeFilter by remember { mutableIntStateOf(0) }
                                val filteredChallenges = remember(data.challenges, membershipsById, challengeFilter) {
                                    when (challengeFilter) {
                                        1 -> data.challenges.filter {
                                            it.creatorRole == ChallengeCreatorRole.PLATFORM.name || it.officialCollege
                                        }
                                        2 -> data.challenges.filter {
                                            val m = membershipsById[it.id]
                                            m != null && m.status != "LEFT"
                                        }
                                        else -> data.challenges
                                    }
                                }
                                val officialList = remember(filteredChallenges) {
                                    filteredChallenges.filter {
                                        it.creatorRole == ChallengeCreatorRole.PLATFORM.name || it.officialCollege
                                    }
                                }
                                val communityList = remember(filteredChallenges) {
                                    filteredChallenges.filter {
                                        it.creatorRole != ChallengeCreatorRole.PLATFORM.name && !it.officialCollege
                                    }
                                }

                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                     item(key = "challenges_header") {
                                         Row(
                                             modifier = Modifier.fillMaxWidth(),
                                             horizontalArrangement = Arrangement.spacedBy(8.dp),
                                             verticalAlignment = Alignment.CenterVertically
                                         ) {
                                             Text(
                                                 text = "Challenges",
                                                 style = MaterialTheme.typography.titleLarge,
                                                 fontWeight = FontWeight.Bold,
                                                 maxLines = 1,
                                                 overflow = TextOverflow.Ellipsis,
                                                 modifier = Modifier.weight(1f)
                                             )
                                             OutlinedButton(
                                                 onClick = {
                                                     challengeCodeInput = ""
                                                     showJoinChallengeCodeDialog = true
                                                 },
                                                 shape = ControlShape,
                                                 contentPadding = PaddingValues(horizontal = 12.dp),
                                                 modifier = Modifier
                                                     .height(48.dp)
                                                     .testTag("join_challenge_code_button")
                                             ) {
                                                 Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                                 Spacer(Modifier.width(4.dp))
                                                 Text("Join", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                             }
                                             val createInteraction = remember { MutableInteractionSource() }
                                             Button(
                                                 onClick = { composerMode = CommunityComposerMode.NewChallenge },
                                                 interactionSource = createInteraction,
                                                 shape = ControlShape,
                                                 colors = ButtonDefaults.buttonColors(
                                                     containerColor = MaterialTheme.colorScheme.primary,
                                                     contentColor = MaterialTheme.colorScheme.onPrimary
                                                 ),
                                                 contentPadding = PaddingValues(horizontal = 14.dp),
                                                 modifier = Modifier
                                                     .height(48.dp)
                                                     .pressScale(createInteraction)
                                                     .testTag("new_challenge_button")
                                             ) {
                                                 Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                 Spacer(Modifier.width(4.dp))
                                                 Text("Create", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                             }
                                         }
                                     }

                                     item(key = "challenges_filter_chips") {
                                         Row(
                                             modifier = Modifier.horizontalScroll(rememberScrollState()),
                                             horizontalArrangement = Arrangement.spacedBy(8.dp)
                                         ) {
                                             listOf("All", "Official", "Joined").forEachIndexed { idx, label ->
                                                 FilterChip(
                                                     selected = challengeFilter == idx,
                                                     onClick = { challengeFilter = idx },
                                                     shape = ControlShape,
                                                     label = { Text(label, maxLines = 1, softWrap = false) }
                                                 )
                                             }
                                         }
                                     }

                                     if (pendingEvidenceReviews.isNotEmpty()) {
                                         item(key = "pending_evidence_hdr") {
                                             SectionHeader(title = "Pending Evidence Reviews (${pendingEvidenceReviews.size})")
                                         }
                                         items(pendingEvidenceReviews, key = { "ev_${it.id}" }) { sub ->
                                             Surface(
                                                 shape = CardShape,
                                                 color = MaterialTheme.colorScheme.surface,
                                                 border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                                                 modifier = Modifier.fillMaxWidth()
                                             ) {
                                                 Column(
                                                     modifier = Modifier.padding(14.dp),
                                                     verticalArrangement = Arrangement.spacedBy(8.dp)
                                                 ) {
                                                     Row(
                                                         modifier = Modifier.fillMaxWidth(),
                                                         horizontalArrangement = Arrangement.SpaceBetween,
                                                         verticalAlignment = Alignment.CenterVertically
                                                     ) {
                                                         Text(
                                                             text = "${sub.submitterName} · ${sub.challengeTitle}",
                                                             style = MaterialTheme.typography.titleSmall,
                                                             fontWeight = FontWeight.Bold,
                                                             maxLines = 1,
                                                             overflow = TextOverflow.Ellipsis,
                                                             modifier = Modifier.weight(1f)
                                                         )
                                                         Spacer(Modifier.width(8.dp))
                                                         StatBadgeChip(
                                                             icon = Icons.Default.Verified,
                                                             label = sub.verificationMode,
                                                             containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                             contentColor = MaterialTheme.colorScheme.secondary
                                                         )
                                                     }
                                                     Text(
                                                         text = "+${sub.requestedDelta} ${sub.unit} (${sub.dateKey}) — ${sub.evidenceNote}",
                                                         style = MaterialTheme.typography.bodySmall,
                                                         color = MaterialTheme.colorScheme.onSurfaceVariant
                                                     )
                                                     Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                         OutlinedButton(
                                                             onClick = { viewModel.reviewEvidenceSubmission(sub.id, false, "Please provide clearer proof.") },
                                                             shape = ControlShape,
                                                             modifier = Modifier
                                                                 .weight(1f)
                                                                 .height(48.dp)
                                                                 .testTag("reject_evidence_${sub.id}")
                                                         ) {
                                                             Text("Reject", maxLines = 1, softWrap = false)
                                                         }
                                                         Button(
                                                             onClick = { viewModel.reviewEvidenceSubmission(sub.id, true, "Verified") },
                                                             shape = ControlShape,
                                                             modifier = Modifier
                                                                 .weight(1f)
                                                                 .height(48.dp)
                                                                 .testTag("approve_evidence_${sub.id}")
                                                         ) {
                                                             Text("Approve", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                                         }
                                                     }
                                                 }
                                             }
                                         }
                                     }

                                     if (officialList.isNotEmpty()) {
                                         item(key = "official_section_hdr") {
                                             SectionHeader(title = "Official (${officialList.size})")
                                         }
                                         items(officialList, key = { "off_${it.id}" }) { ch ->
                                             val mem = membershipsById[ch.id]
                                             val isJoined = mem != null && mem.status != "LEFT"
                                             val canDelete = (ch.creatorId == data.userId || data.isAdmin) && ch.creatorId != "platform"
                                             ChallengeCard(
                                                 challenge = ch,
                                                 currentProgress = mem?.currentProgress ?: 0L,
                                                 membershipStatus = mem?.status,
                                                 lastReviewStatus = mem?.lastReviewStatus.orEmpty(),
                                                 lastReviewNote = mem?.lastReviewNote.orEmpty(),
                                                 isJoined = isJoined,
                                                 canDelete = canDelete,
                                                 rulesExpanded = expandedRulesId == ch.id,
                                                 reportExpanded = reportingChallengeId == ch.id,
                                                 onToggleRules = {
                                                     expandedRulesId = if (expandedRulesId == ch.id) null else ch.id
                                                 },
                                                 onJoin = { viewModel.joinChallenge(ch) },
                                                 onLogProgress = { delta, evidenceNote ->
                                                     viewModel.logChallengeProgress(ch, delta, evidenceNote)
                                                 },
                                                 onLeave = { viewModel.leaveChallenge(ch) },
                                                 onDelete = { viewModel.deleteChallenge(ch) },
                                                 onCopyInviteCode = { code ->
                                                     clipboard.setText(AnnotatedString(code))
                                                     viewModel.showMessage("Copied invite code $code")
                                                 },
                                                 onToggleReport = {
                                                     reportingChallengeId = if (reportingChallengeId == ch.id) null else ch.id
                                                 },
                                                 onSubmitReport = { type, id, reason, details ->
                                                     viewModel.submitReportOrAppeal(type, id, reason, details)
                                                     reportingChallengeId = null
                                                 },
                                                 modifier = Modifier.animateItem()
                                             )
                                         }
                                     }

                                     if (communityList.isNotEmpty()) {
                                         item(key = "community_section_hdr") {
                                             SectionHeader(title = "Community (${communityList.size})")
                                         }
                                         items(communityList, key = { "comm_${it.id}" }) { ch ->
                                             val mem = membershipsById[ch.id]
                                             val isJoined = mem != null && mem.status != "LEFT"
                                             val canDelete = (ch.creatorId == data.userId || data.isAdmin) && ch.creatorId != "platform"
                                             ChallengeCard(
                                                 challenge = ch,
                                                 currentProgress = mem?.currentProgress ?: 0L,
                                                 membershipStatus = mem?.status,
                                                 lastReviewStatus = mem?.lastReviewStatus.orEmpty(),
                                                 lastReviewNote = mem?.lastReviewNote.orEmpty(),
                                                 isJoined = isJoined,
                                                 canDelete = canDelete,
                                                 rulesExpanded = expandedRulesId == ch.id,
                                                 reportExpanded = reportingChallengeId == ch.id,
                                                 onToggleRules = {
                                                     expandedRulesId = if (expandedRulesId == ch.id) null else ch.id
                                                 },
                                                 onJoin = { viewModel.joinChallenge(ch) },
                                                 onLogProgress = { delta, evidenceNote ->
                                                     viewModel.logChallengeProgress(ch, delta, evidenceNote)
                                                 },
                                                 onLeave = { viewModel.leaveChallenge(ch) },
                                                 onDelete = { viewModel.deleteChallenge(ch) },
                                                 onCopyInviteCode = { code ->
                                                     clipboard.setText(AnnotatedString(code))
                                                     viewModel.showMessage("Copied invite code $code")
                                                 },
                                                 onToggleReport = {
                                                     reportingChallengeId = if (reportingChallengeId == ch.id) null else ch.id
                                                 },
                                                 onSubmitReport = { type, id, reason, details ->
                                                     viewModel.submitReportOrAppeal(type, id, reason, details)
                                                     reportingChallengeId = null
                                                 },
                                                 modifier = Modifier.animateItem()
                                             )
                                         }
                                     }

                                     if (officialList.isEmpty() && communityList.isEmpty()) {
                                         item(key = "challenges_empty") {
                                             EmptyStateCard(
                                                 icon = Icons.Default.EmojiEvents,
                                                 title = "No challenges found",
                                                 actionLabel = "Create Challenge",
                                                 onAction = { composerMode = CommunityComposerMode.NewChallenge }
                                             )
                                         }
                                     }
                                 }
                             }

                             1 -> {
                                 var searchQuery by remember { mutableStateOf("") }
                                 var confirmRemoveFriend by remember { mutableStateOf<Pair<String, String>?>(null) }

                                 val suggestedStudents = remember(data.publicLeaderboard, data.friendships, data.userId) {
                                     val linkedIds = data.friendships.flatMap { it.userIds }.toSet()
                                     data.publicLeaderboard.filter {
                                         it.userId.isNotBlank() && it.userId != data.userId && it.userId !in linkedIds
                                     }.take(4)
                                 }

                                 LazyColumn(
                                     modifier = Modifier.fillMaxSize(),
                                     contentPadding = PaddingValues(16.dp),
                                     verticalArrangement = Arrangement.spacedBy(12.dp)
                                 ) {
                                     item(key = "groups_header") {
                                         Row(
                                             modifier = Modifier.fillMaxWidth(),
                                             horizontalArrangement = Arrangement.spacedBy(8.dp),
                                             verticalAlignment = Alignment.CenterVertically
                                         ) {
                                             Text(
                                                 text = "Groups (${data.studyGroups.size})",
                                                 style = MaterialTheme.typography.titleLarge,
                                                 fontWeight = FontWeight.Bold,
                                                 maxLines = 1,
                                                 overflow = TextOverflow.Ellipsis,
                                                 modifier = Modifier.weight(1f)
                                             )
                                             OutlinedButton(
                                                 onClick = {
                                                     groupCodeInput = ""
                                                     showJoinGroupCodeDialog = true
                                                 },
                                                 shape = ControlShape,
                                                 contentPadding = PaddingValues(horizontal = 12.dp),
                                                 modifier = Modifier
                                                     .height(48.dp)
                                                     .testTag("join_group_code_button")
                                             ) {
                                                 Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                                 Spacer(Modifier.width(4.dp))
                                                 Text("Join", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                             }
                                             Button(
                                                 onClick = { composerMode = CommunityComposerMode.NewGroup },
                                                 shape = ControlShape,
                                                 contentPadding = PaddingValues(horizontal = 14.dp),
                                                 modifier = Modifier
                                                     .height(48.dp)
                                                     .testTag("new_group_button")
                                             ) {
                                                 Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                 Spacer(Modifier.width(4.dp))
                                                 Text("Create", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                             }
                                         }
                                     }

                                     if (data.studyGroups.isEmpty()) {
                                         item(key = "groups_empty") {
                                             EmptyStateCard(
                                                 icon = Icons.Default.Groups,
                                                 title = "No groups yet",
                                                 actionLabel = "Create Group",
                                                 onAction = { composerMode = CommunityComposerMode.NewGroup }
                                             )
                                         }
                                     } else {
                                         items(data.studyGroups, key = { "grp_${it.id}" }) { grp ->
                                             ChallengeGroupListCard(
                                                 group = grp,
                                                 currentUserId = data.userId,
                                                 onClick = {
                                                     viewModel.selectGroup(grp.id)
                                                     composerMode = CommunityComposerMode.OpenGroupThread(grp.id)
                                                 },
                                                 modifier = Modifier.animateItem()
                                             )
                                         }
                                     }

                                     item(key = "search_header") {
                                         SectionHeader(title = "Find Students")
                                     }

                                     item(key = "search_bar") {
                                         Row(
                                             modifier = Modifier.fillMaxWidth(),
                                             horizontalArrangement = Arrangement.spacedBy(8.dp),
                                             verticalAlignment = Alignment.CenterVertically
                                         ) {
                                             OutlinedTextField(
                                                 value = searchQuery,
                                                 onValueChange = { searchQuery = it },
                                                 label = { Text("Name, @handle, or college") },
                                                 singleLine = true,
                                                 keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                                 keyboardActions = KeyboardActions(
                                                     onSearch = { viewModel.searchStudents(searchQuery) }
                                                 ),
                                                 shape = ControlShape,
                                                 modifier = Modifier
                                                     .weight(1f)
                                                     .testTag("student_search_input")
                                             )
                                             val searchInteraction = remember { MutableInteractionSource() }
                                             Button(
                                                 onClick = { viewModel.searchStudents(searchQuery) },
                                                 interactionSource = searchInteraction,
                                                 shape = ControlShape,
                                                 modifier = Modifier
                                                     .height(48.dp)
                                                     .pressScale(searchInteraction)
                                                     .testTag("student_search_button")
                                             ) {
                                                 if (isSearching) {
                                                     CircularProgressIndicator(
                                                         modifier = Modifier.size(18.dp),
                                                         strokeWidth = 2.dp
                                                     )
                                                 } else {
                                                     Icon(Icons.Default.Search, contentDescription = "Search")
                                                 }
                                             }
                                         }
                                     }

                                     val visibleStudents = if (searchResults.isNotEmpty() || searchQuery.isNotBlank()) {
                                         searchResults
                                     } else {
                                         suggestedStudents
                                     }

                                     if (searchResults.isEmpty() && searchQuery.isBlank() && suggestedStudents.isNotEmpty()) {
                                         item(key = "suggested_students_hdr") {
                                             Text(
                                                 text = "Active Students",
                                                 style = MaterialTheme.typography.labelLarge,
                                                 color = MaterialTheme.colorScheme.onSurfaceVariant
                                             )
                                         }
                                     }

                                     if (visibleStudents.isNotEmpty()) {
                                         items(visibleStudents, key = { "sr_${it.userId}" }) { student ->
                                             val existingFriendship = data.friendships.firstOrNull { it.userIds.contains(student.userId) }
                                             val formattedCollege = formatUniversityName(student.collegeName)
                                             Surface(
                                                 shape = CardShape,
                                                 color = MaterialTheme.colorScheme.surface,
                                                 border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                             ) {
                                                 Row(
                                                     modifier = Modifier
                                                         .fillMaxWidth()
                                                         .padding(14.dp),
                                                     horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                     verticalAlignment = Alignment.CenterVertically
                                                 ) {
                                                     UserAvatar(
                                                         photoBase64 = student.avatarPhotoBase64,
                                                         avatarColorHex = student.avatarColorHex,
                                                         displayName = student.displayName,
                                                         size = 42.dp
                                                     )
                                                     Column(
                                                         modifier = Modifier.weight(1f),
                                                         verticalArrangement = Arrangement.spacedBy(2.dp)
                                                     ) {
                                                         Text(
                                                             text = student.displayName,
                                                             style = MaterialTheme.typography.titleSmall,
                                                             fontWeight = FontWeight.Bold,
                                                             maxLines = 1,
                                                             overflow = TextOverflow.Ellipsis
                                                         )
                                                         Text(
                                                             text = buildString {
                                                                 append("@${student.username} · LV ${student.level}")
                                                                 if (formattedCollege.isNotBlank()) {
                                                                     append(" · $formattedCollege")
                                                                 }
                                                             },
                                                             style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                             color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                             maxLines = 1,
                                                             overflow = TextOverflow.Ellipsis
                                                         )
                                                     }
                                                     when {
                                                         existingFriendship == null -> {
                                                             OutlinedButton(
                                                                 onClick = { viewModel.sendFriendRequest(student) },
                                                                 shape = ControlShape,
                                                                 modifier = Modifier.height(48.dp)
                                                             ) {
                                                                 Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                                                 Spacer(Modifier.width(4.dp))
                                                                 Text("Add", maxLines = 1, softWrap = false)
                                                             }
                                                         }
                                                         existingFriendship.status == "PENDING" && existingFriendship.recipientId == data.userId -> {
                                                             Button(
                                                                 onClick = { viewModel.respondFriendRequest(existingFriendship.id, true) },
                                                                 shape = ControlShape,
                                                                 modifier = Modifier.height(48.dp)
                                                             ) {
                                                                 Text("Accept", maxLines = 1, softWrap = false)
                                                             }
                                                         }
                                                         existingFriendship.status == "PENDING" -> {
                                                             OutlinedButton(
                                                                 enabled = false,
                                                                 onClick = {},
                                                                 shape = ControlShape,
                                                                 modifier = Modifier.height(48.dp)
                                                             ) {
                                                                 Text("Sent", maxLines = 1, softWrap = false)
                                                             }
                                                         }
                                                         else -> {
                                                             OutlinedButton(
                                                                 enabled = false,
                                                                 onClick = {},
                                                                 shape = ControlShape,
                                                                 modifier = Modifier.height(48.dp)
                                                             ) {
                                                                 Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                                 Spacer(Modifier.width(4.dp))
                                                                 Text("Friends", maxLines = 1, softWrap = false)
                                                             }
                                                         }
                                                     }
                                                 }
                                             }
                                         }
                                     }

                                     val incoming = data.friendships.filter { it.status == "PENDING" && it.recipientId == data.userId }
                                     val outgoing = data.friendships.filter { it.status == "PENDING" && it.requesterId == data.userId }
                                     val accepted = data.friendships.filter { it.status == "ACCEPTED" }
                                     if (incoming.isNotEmpty()) {
                                         item(key = "incoming_reqs") {
                                             SectionHeader(title = "Incoming Requests (${incoming.size})")
                                         }
                                         items(incoming, key = { "req_${it.id}" }) { req ->
                                             Surface(
                                                 shape = CardShape,
                                                 color = MaterialTheme.colorScheme.surface,
                                                 border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                             ) {
                                                 Row(
                                                     modifier = Modifier
                                                         .fillMaxWidth()
                                                         .padding(14.dp),
                                                     horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                     verticalAlignment = Alignment.CenterVertically
                                                 ) {
                                                     Text(
                                                         text = req.requesterName,
                                                         style = MaterialTheme.typography.titleSmall,
                                                         fontWeight = FontWeight.SemiBold,
                                                         maxLines = 1,
                                                         overflow = TextOverflow.Ellipsis,
                                                         modifier = Modifier.weight(1f)
                                                     )
                                                     TextButton(
                                                         onClick = { viewModel.respondFriendRequest(req.id, false) },
                                                         shape = ControlShape,
                                                         modifier = Modifier.height(48.dp)
                                                     ) {
                                                         Text("Decline", maxLines = 1, softWrap = false)
                                                     }
                                                     Button(
                                                         onClick = { viewModel.respondFriendRequest(req.id, true) },
                                                         shape = ControlShape,
                                                         modifier = Modifier.height(48.dp)
                                                     ) {
                                                         Text("Accept", maxLines = 1, softWrap = false)
                                                     }
                                                 }
                                             }
                                         }
                                     }

                                     if (outgoing.isNotEmpty()) {
                                         item(key = "outgoing_reqs") {
                                             SectionHeader(title = "Sent Requests (${outgoing.size})")
                                         }
                                         items(outgoing, key = { "sent_${it.id}" }) { req ->
                                             Surface(
                                                 shape = CardShape,
                                                 color = MaterialTheme.colorScheme.surface,
                                                 border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                             ) {
                                                 Row(
                                                     modifier = Modifier
                                                         .fillMaxWidth()
                                                         .padding(14.dp),
                                                     horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                     verticalAlignment = Alignment.CenterVertically
                                                 ) {
                                                     Text(
                                                         text = req.recipientName,
                                                         style = MaterialTheme.typography.titleSmall,
                                                         fontWeight = FontWeight.SemiBold,
                                                         maxLines = 1,
                                                         overflow = TextOverflow.Ellipsis,
                                                         modifier = Modifier.weight(1f)
                                                     )
                                                     OutlinedButton(
                                                         onClick = {
                                                             viewModel.removeOrCancelFriendship(req.id, "Friend request cancelled.")
                                                         },
                                                         shape = ControlShape,
                                                         modifier = Modifier.height(48.dp)
                                                     ) {
                                                         Text("Cancel", maxLines = 1, softWrap = false)
                                                     }
                                                 }
                                             }
                                         }
                                     }

                                     item(key = "friends_header") {
                                         SectionHeader(title = "Friends (${accepted.size})")
                                     }
                                     if (accepted.isEmpty()) {
                                         item(key = "friends_empty") {
                                             EmptyStateCard(
                                                 icon = Icons.Default.PersonAdd,
                                                 title = "No friends yet"
                                             )
                                         }
                                     } else {
                                         items(accepted, key = { "fr_${it.id}" }) { fr ->
                                             val friendName = if (fr.requesterId == data.userId) fr.recipientName else fr.requesterName
                                             Surface(
                                                 shape = CardShape,
                                                 color = MaterialTheme.colorScheme.surface,
                                                 border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                             ) {
                                                 Row(
                                                     modifier = Modifier
                                                         .fillMaxWidth()
                                                         .padding(14.dp),
                                                     horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                     verticalAlignment = Alignment.CenterVertically
                                                 ) {
                                                     UserAvatar(
                                                         photoBase64 = null,
                                                         avatarColorHex = "#22C55E",
                                                         displayName = friendName,
                                                         size = 38.dp
                                                     )
                                                     Text(
                                                         text = friendName,
                                                         style = MaterialTheme.typography.titleSmall,
                                                         fontWeight = FontWeight.SemiBold,
                                                         maxLines = 1,
                                                         overflow = TextOverflow.Ellipsis,
                                                         modifier = Modifier.weight(1f)
                                                     )
                                                     StatBadgeChip(
                                                         icon = Icons.Default.Check,
                                                         label = "Connected",
                                                         containerColor = BrandGreenSoft,
                                                         contentColor = BrandGreen
                                                     )
                                                     IconButton(
                                                         onClick = { confirmRemoveFriend = fr.id to friendName },
                                                         modifier = Modifier.minimumInteractiveComponentSize()
                                                     ) {
                                                         Icon(
                                                             imageVector = Icons.Default.Close,
                                                             contentDescription = "Remove friend",
                                                             tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                             modifier = Modifier.size(18.dp)
                                                         )
                                                     }
                                                 }
                                             }
                                         }
                                     }

                                     confirmRemoveFriend?.let { (friendshipId, friendName) ->
                                         item(key = "remove_friend_dialog") {
                                             AlertDialog(
                                                 onDismissRequest = { confirmRemoveFriend = null },
                                                 title = { Text("Remove $friendName?") },
                                                 text = { Text("Remove from your friends list?") },
                                                 confirmButton = {
                                                     Button(
                                                         onClick = {
                                                             confirmRemoveFriend = null
                                                             viewModel.removeOrCancelFriendship(friendshipId, "Removed $friendName.")
                                                         }
                                                     ) {
                                                         Text("Remove")
                                                     }
                                                 },
                                                 dismissButton = {
                                                     TextButton(onClick = { confirmRemoveFriend = null }) {
                                                         Text("Cancel")
                                                     }
                                                 }
                                             )
                                         }
                                     }

                                    item(key = "invite_classmates_card") {
                                        val handle = data.profile?.username?.takeIf { it.isNotBlank() } ?: "student"
                                        val activeGroup = data.studyGroups.firstOrNull()
                                        val collegeLabel = formatUniversityName(data.profile?.collegeName.orEmpty())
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
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(42.dp)
                                                            .clip(ControlShape)
                                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                                            .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Share,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Text(
                                                            text = "Invite Classmates",
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = buildString {
                                                                append("@$handle")
                                                                if (collegeLabel.isNotBlank()) append(" · $collegeLabel")
                                                                if (activeGroup != null && activeGroup.inviteCode.isNotBlank()) {
                                                                    append(" · ${activeGroup.inviteCode}")
                                                                }
                                                            },
                                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                val shareInteraction = remember { MutableInteractionSource() }
                                                Button(
                                                    onClick = {
                                                        val inviteText = buildString {
                                                            append("Join me on HabitQuest (@$handle)")
                                                            if (collegeLabel.isNotBlank()) append(" at $collegeLabel")
                                                            if (activeGroup != null && activeGroup.inviteCode.isNotBlank()) {
                                                                append(" — Group \"${activeGroup.name}\" (Code: ${activeGroup.inviteCode})")
                                                            }
                                                            append(": https://habitquest.app/invite/$handle")
                                                        }
                                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_SUBJECT, "Join my HabitQuest squad")
                                                            putExtra(Intent.EXTRA_TEXT, inviteText)
                                                        }
                                                        context.startActivity(Intent.createChooser(sendIntent, "Invite Classmates"))
                                                    },
                                                    interactionSource = shareInteraction,
                                                    shape = ControlShape,
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.primary,
                                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .pressScale(shareInteraction)
                                                        .testTag("share_invite_link_button")
                                                ) {
                                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Share Invite Link", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                val sortedColleges = remember(data.colleges, data.profile?.verifiedCollegeId) {
                                    data.colleges.sortedByDescending { it.id == data.profile?.verifiedCollegeId }
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    item(key = "colleges_header") {
                                        SectionHeader(
                                            title = "Campuses",
                                            actionLabel = "+ Request",
                                            onAction = { composerMode = CommunityComposerMode.RequestCampus }
                                        )
                                    }

                                    if (sortedColleges.isEmpty()) {
                                        item(key = "colleges_empty") {
                                            EmptyStateCard(
                                                icon = Icons.Default.School,
                                                title = "No verified campuses",
                                                actionLabel = "Request Verification",
                                                onAction = { composerMode = CommunityComposerMode.RequestCampus }
                                            )
                                        }
                                    } else {
                                        items(sortedColleges, key = { it.id }) { col ->
                                            val isMember = data.profile?.verifiedCollegeId == col.id
                                            val membershipReq = myCollegeMembershipRequests.firstOrNull { it.collegeId == col.id }
                                            val isPendingMembership = membershipReq?.status == "PENDING"
                                            val displayCampusName = formatUniversityName(col.name)
                                            val orgReq = data.myOrganiserRequests.firstOrNull { it.collegeId == col.id }
                                            val isOrganiserOfCampus = col.organiserUids.contains(data.userId) || canCreateOfficial

                                            Surface(
                                                shape = CardShape,
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(
                                                    width = if (isMember) 1.5.dp else 1.dp,
                                                    color = if (isMember) BrandGreen else MaterialTheme.colorScheme.outline
                                                )
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(16.dp),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Text(
                                                                    text = displayCampusName,
                                                                    style = MaterialTheme.typography.titleMedium,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f, fill = false)
                                                                )
                                                                Icon(
                                                                    imageVector = Icons.Default.Verified,
                                                                    contentDescription = "Verified campus",
                                                                    tint = BrandGreen,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                            val studentLabel = if (col.memberCount == 1L) "1 student" else "${col.memberCount} students"
                                                            Text(
                                                                text = "${formatUniversityName(col.city)} · $studentLabel",
                                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Spacer(Modifier.width(8.dp))
                                                        if (isMember) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                StatBadgeChip(
                                                                    icon = Icons.Default.CheckCircle,
                                                                    label = "Verified",
                                                                    containerColor = BrandGreenSoft,
                                                                    contentColor = BrandGreen
                                                                )
                                                                TextButton(
                                                                    onClick = { viewModel.leaveVerifiedCollege() },
                                                                    shape = ControlShape,
                                                                    modifier = Modifier.height(48.dp)
                                                                ) {
                                                                    Text("Leave", color = RedAlert, fontWeight = FontWeight.SemiBold)
                                                                }
                                                            }
                                                        } else if (isPendingMembership) {
                                                            StatBadgeChip(
                                                                icon = Icons.Default.Check,
                                                                label = "Pending Verification",
                                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                                contentColor = MaterialTheme.colorScheme.secondary
                                                            )
                                                        } else {
                                                            val joinCampusInteraction = remember { MutableInteractionSource() }
                                                            Button(
                                                                onClick = { viewModel.joinVerifiedCollege(col) },
                                                                interactionSource = joinCampusInteraction,
                                                                shape = ControlShape,
                                                                colors = ButtonDefaults.buttonColors(
                                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                                                ),
                                                                modifier = Modifier
                                                                    .height(48.dp)
                                                                    .pressScale(joinCampusInteraction)
                                                                    .testTag("join_campus_${col.id}")
                                                            ) {
                                                                Text(
                                                                    text = if (membershipReq?.status == "REJECTED") "Re-request" else "Request",
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 1,
                                                                    softWrap = false
                                                                )
                                                            }
                                                        }
                                                    }

                                                    if (col.departments.isNotEmpty()) {
                                                        Text(
                                                            text = "Departments · ${col.departments.joinToString(", ")}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (col.hostels.isNotEmpty()) {
                                                        Text(
                                                            text = "Hostels · ${col.hostels.joinToString(", ")}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }

                                                    when {
                                                        isOrganiserOfCampus -> {
                                                            StatBadgeChip(
                                                                icon = Icons.Default.Verified,
                                                                label = "Verified Organiser",
                                                                containerColor = BrandGreenSoft,
                                                                contentColor = BrandGreen
                                                            )
                                                        }
                                                        orgReq?.status == "PENDING" -> {
                                                            StatBadgeChip(
                                                                icon = Icons.Default.Check,
                                                                label = "Organiser Application Pending",
                                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                                contentColor = MaterialTheme.colorScheme.secondary
                                                            )
                                                        }
                                                        else -> {
                                                            OutlinedButton(
                                                                onClick = { composerMode = CommunityComposerMode.ApplyOrganiser(col) },
                                                                shape = ControlShape,
                                                                modifier = Modifier.height(48.dp)
                                                            ) {
                                                                Text(
                                                                    text = if (orgReq?.status == "REJECTED") "Re-apply as Organiser" else "Apply as Organiser",
                                                                    maxLines = 1,
                                                                    softWrap = false
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (data.myCampusRequests.isNotEmpty()) {
                                        item(key = "my_campus_reqs_hdr") {
                                            SectionHeader(title = "Campus Requests (${data.myCampusRequests.size})")
                                        }
                                        items(data.myCampusRequests, key = { "creq_${it.id}" }) { req ->
                                            val (bgColor, txtColor) = when (req.status) {
                                                "APPROVED" -> BrandGreenSoft to BrandGreen
                                                "REJECTED" -> RedSoft to RedAlert
                                                else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
                                            }
                                            Surface(
                                                shape = CardShape,
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = formatUniversityName(req.collegeName),
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = formatUniversityName(req.city),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Surface(
                                                        color = bgColor,
                                                        contentColor = txtColor,
                                                        shape = ControlShape,
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                                    ) {
                                                        Text(
                                                            text = req.status,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    item(key = "competitions_header") {
                                        SectionHeader(
                                            title = "Competitions",
                                            actionLabel = "+ Host",
                                            onAction = { composerMode = CommunityComposerMode.NewCompetition }
                                        )
                                    }

                                    if (data.competitions.isEmpty()) {
                                        item(key = "competitions_empty") {
                                            EmptyStateCard(
                                                icon = Icons.Default.EmojiEvents,
                                                title = "No competitions",
                                                actionLabel = "Host Competition",
                                                onAction = { composerMode = CommunityComposerMode.NewCompetition }
                                            )
                                        }
                                    } else {
                                        items(data.competitions, key = { it.id }) { comp ->
                                            CompetitionCard(
                                                comp = comp,
                                                data = data,
                                                onJoin = { viewModel.joinCompetition(comp.id) },
                                                onLeave = { viewModel.leaveCompetition(comp.id) },
                                                onStart = { viewModel.updateCompetitionStatus(comp.id, "ACTIVE") },
                                                onFinish = { winner ->
                                                    viewModel.updateCompetitionStatus(comp.id, "COMPLETED", winner)
                                                },
                                                onDelete = { viewModel.deleteCompetition(comp.id) }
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

    if (showJoinChallengeCodeDialog) {
        AlertDialog(
            onDismissRequest = { showJoinChallengeCodeDialog = false },
            title = { Text("Join Challenge by Code") },
            text = {
                OutlinedTextField(
                    value = challengeCodeInput,
                    onValueChange = { challengeCodeInput = it.uppercase().take(12) },
                    label = { Text("Invite code (e.g. READ7)") },
                    singleLine = true,
                    shape = ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("challenge_code_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = challengeCodeInput.trim().length >= 4,
                    onClick = {
                        val code = challengeCodeInput.trim()
                        showJoinChallengeCodeDialog = false
                        viewModel.joinChallengeByInviteCode(code)
                    }
                ) {
                    Text("Join")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinChallengeCodeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showJoinGroupCodeDialog) {
        AlertDialog(
            onDismissRequest = { showJoinGroupCodeDialog = false },
            title = { Text("Join Study Group") },
            text = {
                OutlinedTextField(
                    value = groupCodeInput,
                    onValueChange = { groupCodeInput = it.uppercase().take(12) },
                    label = { Text("Group invite code") },
                    singleLine = true,
                    shape = ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_code_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = groupCodeInput.trim().length >= 4,
                    onClick = {
                        val code = groupCodeInput.trim()
                        showJoinGroupCodeDialog = false
                        viewModel.joinGroupByInviteCode(code)
                    }
                ) {
                    Text("Join Group")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinGroupCodeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ChallengeGroupListCard(
    group: StudyGroup,
    currentUserId: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initials = remember(group.name) {
        val parts = group.name.trim().split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.isNotEmpty() -> parts[0].take(2).uppercase()
            else -> "CG"
        }
    }
    val memberPreview = remember(group.memberIds, group.memberNames, currentUserId) {
        group.memberIds.take(4).joinToString(", ") { uid ->
            if (uid == currentUserId) "You" else group.memberNames[uid]?.ifBlank { "Member" } ?: "Member"
        }
    }

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .bounceClick(pressedScale = 0.97f, onClick = onClick)
            .testTag("open_group_${group.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(ControlShape)
                    .background(BrandGreenSoft)
                    .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = BrandGreen
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (group.leaderId == currentUserId) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = BrandGreen,
                            shape = ControlShape,
                            border = BorderStroke(1.dp, BrandGreen.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "Creator",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                val memberCountLabel = if (group.memberIds.size == 1) "1 member" else "${group.memberIds.size} members"
                Text(
                    text = "$memberCountLabel · $memberPreview",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open group",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompetitionCard(
    comp: Competition,
    data: HabitQuestDashboardData,
    onJoin: () -> Unit,
    onLeave: () -> Unit,
    onStart: () -> Unit,
    onFinish: (winnerName: String) -> Unit,
    onDelete: () -> Unit
) {
    val entered = comp.participantUids.contains(data.userId)
    val isOrganiser = comp.organiserId == data.userId || data.isAdmin
    val isCompleted = comp.status == "COMPLETED"
    var showStandings by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val standings = remember(comp.participantUids, data.publicLeaderboard, data.profile, data.friendships, data.userId) {
        val byId = data.publicLeaderboard.associateBy { it.userId }
        val friendNames = data.friendships.associate { fr ->
            if (fr.requesterId == data.userId) fr.recipientId to fr.recipientName else fr.requesterId to fr.requesterName
        }
        comp.participantUids.map { uid ->
            val user = when {
                uid == data.userId -> data.profile
                else -> byId[uid]
            }
            val name = when {
                uid == data.userId -> data.profile?.displayName?.ifBlank { "You" } ?: "You"
                user != null -> user.displayName.ifBlank { user.username.ifBlank { "Student" } }
                else -> friendNames[uid]?.ifBlank { "Student" } ?: "Student"
            }
            Triple(uid, name, user?.xp ?: 0L)
        }.sortedByDescending { it.third }
    }
    val topLeaderName = standings.firstOrNull()?.second ?: data.profile?.displayName ?: "Winner"

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (comp.status == "ACTIVE") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = comp.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = when (comp.status) {
                            "ACTIVE" -> BrandGreenSoft
                            "COMPLETED" -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = when (comp.status) {
                            "ACTIVE" -> BrandGreen
                            "COMPLETED" -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        shape = ControlShape
                    ) {
                        Text(
                            text = comp.status,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatBadgeChip(
                    icon = Icons.Default.EmojiEvents,
                    label = comp.scope,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.secondary
                )
            }

            if (comp.description.isNotBlank()) {
                Text(
                    text = comp.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = comp.rulesSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (isCompleted && comp.winnerName.isNotBlank()) {
                StatBadgeChip(
                    icon = Icons.Default.EmojiEvents,
                    label = "Winner: ${comp.winnerName}",
                    containerColor = BrandGreenSoft,
                    contentColor = BrandGreen
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val entrantLabel = if (comp.participantUids.size == 1) "1 entrant" else "${comp.participantUids.size} entrants"
                TextButton(
                    onClick = { showStandings = !showStandings },
                    shape = ControlShape,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Text(
                        text = if (showStandings) "Hide Standings" else "$entrantLabel · Standings",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isOrganiser) {
                        if (comp.status == "OPEN") {
                            OutlinedButton(
                                onClick = onStart,
                                shape = ControlShape,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Start", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                        if (!isCompleted) {
                            OutlinedButton(
                                onClick = { onFinish(topLeaderName) },
                                shape = ControlShape,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text("Finish", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                        IconButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete competition", tint = RedAlert, modifier = Modifier.size(18.dp))
                        }
                    }

                    if (!isCompleted) {
                        if (entered) {
                            if (comp.organiserId != data.userId) {
                                OutlinedButton(
                                    onClick = onLeave,
                                    shape = ControlShape,
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Text("Withdraw", maxLines = 1, softWrap = false)
                                }
                            } else {
                                StatBadgeChip(
                                    icon = Icons.Default.Check,
                                    label = "Hosting",
                                    containerColor = BrandGreenSoft,
                                    contentColor = BrandGreen
                                )
                            }
                        } else {
                            Button(
                                onClick = onJoin,
                                shape = ControlShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text("Join", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showStandings) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                    standings.forEachIndexed { idx, (uid, name, xp) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${idx + 1} ${if (uid == data.userId) "$name (You)" else name}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (uid == data.userId) FontWeight.Bold else FontWeight.Normal,
                                color = if (uid == data.userId) BrandGreen else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$xp ${comp.targetUnit}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${comp.title}\"?") },
            text = { Text("Remove this competition and its standings?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ChallengeCard(
    challenge: Challenge,
    currentProgress: Long,
    membershipStatus: String?,
    lastReviewStatus: String = "",
    lastReviewNote: String = "",
    isJoined: Boolean,
    canDelete: Boolean,
    rulesExpanded: Boolean,
    reportExpanded: Boolean,
    onToggleRules: () -> Unit,
    onJoin: () -> Unit,
    onLogProgress: (delta: Long, evidenceNote: String) -> Unit,
    onLeave: () -> Unit,
    onDelete: () -> Unit,
    onCopyInviteCode: (String) -> Unit,
    onToggleReport: () -> Unit,
    onSubmitReport: (targetType: String, targetId: String, reason: String, details: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ratio = (currentProgress.toFloat() / challenge.targetValue.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    val animatedRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "challengeProgress"
    )
    val isPlatform = challenge.creatorRole == ChallengeCreatorRole.PLATFORM.name
    val isCompleted = membershipStatus == "COMPLETED"
    val isPendingReview = membershipStatus == "PENDING_REVIEW"
    val badgeText = when {
        isPlatform -> "Official"
        challenge.officialCollege -> "Campus"
        else -> "Community"
    }
    val step = when {
        challenge.targetValue >= 100L -> 10L
        challenge.targetValue >= 25L -> 5L
        else -> 1L
    }
    var showCustomLogDialog by remember { mutableStateOf(false) }
    var customDeltaStr by remember { mutableStateOf("") }
    var evidenceNote by remember { mutableStateOf("") }
    var confirmDeleteDialog by remember { mutableStateOf(false) }
    val verificationMode = VerificationMode.fromRaw(challenge.verificationMode)
    val requiresReview = verificationMode != VerificationMode.SELF
    val requiresEvidence = verificationMode == VerificationMode.EVIDENCE

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isPlatform) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = when {
                        challenge.officialCollege -> BrandGreenSoft
                        isPlatform -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = ControlShape
                ) {
                    Text(
                        text = "$badgeText · ${challenge.category}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            challenge.officialCollege -> BrandGreen
                            isPlatform -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canDelete) {
                        IconButton(
                            onClick = { confirmDeleteDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_challenge_${challenge.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete challenge",
                                tint = RedAlert,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleReport,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Flag,
                            contentDescription = "Report challenge",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = challenge.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (challenge.description.isNotBlank()) {
                    Text(
                        text = challenge.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val joinedLabel = if (challenge.participantCount == 1L) "1 joined" else "${challenge.participantCount} joined"
                Text(
                    text = "By ${challenge.creatorName.ifBlank { "Member" }} · $joinedLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = ControlShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = "${challenge.targetValue} ${challenge.unit} · ${challenge.durationDays}d",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Text(
                    text = "+${challenge.xpReward} XP · +${challenge.coinReward}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (isJoined) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isCompleted) {
                                "${challenge.targetValue} / ${challenge.targetValue} ${challenge.unit}"
                            } else {
                                "$currentProgress / ${challenge.targetValue} ${challenge.unit}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = if (isCompleted) BrandGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${(ratio * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (isCompleted) BrandGreen else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )

                    if (isCompleted) {
                        StatBadgeChip(
                            icon = Icons.Default.CheckCircle,
                            label = "+${challenge.xpReward} XP Claimed",
                            containerColor = BrandGreenSoft,
                            contentColor = BrandGreen
                        )
                    } else if (isPendingReview) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = ControlShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Pending Review — awaiting ${verificationMode.name.lowercase().replaceFirstChar { it.uppercase() }} approval before progress & rewards count.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    } else {
                        if (lastReviewStatus == "REJECTED") {
                            Surface(
                                color = RedSoft,
                                shape = ControlShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Previous submission rejected${if (lastReviewNote.isNotBlank()) ": $lastReviewNote" else "."}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RedAlert,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!requiresReview) {
                                val stepInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = { onLogProgress(step, "") },
                                    interactionSource = stepInteraction,
                                    shape = ControlShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .pressScale(stepInteraction)
                                        .testTag("step_challenge_${challenge.id}")
                                ) {
                                    Text(
                                        text = "+$step",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    customDeltaStr = if (requiresReview) step.toString() else ""
                                    evidenceNote = ""
                                    showCustomLogDialog = true
                                },
                                shape = ControlShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("custom_log_challenge_${challenge.id}")
                            ) {
                                Text(
                                    text = when {
                                        requiresEvidence -> "Submit Evidence"
                                        requiresReview -> "Submit for Review"
                                        else -> "Log Progress"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onToggleRules,
                        shape = ControlShape,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(if (rulesExpanded) "Hide Rules" else "Rules", maxLines = 1, softWrap = false)
                    }
                    if (challenge.inviteCode.isNotBlank()) {
                        Surface(
                            onClick = { onCopyInviteCode(challenge.inviteCode) },
                            shape = ControlShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy invite code ${challenge.inviteCode}", modifier = Modifier.size(12.dp))
                                Text(
                                    text = challenge.inviteCode,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (isJoined && !isCompleted) {
                        TextButton(
                            onClick = onLeave,
                            shape = ControlShape,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Leave", maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (!isJoined) {
                    val joinInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onJoin,
                        interactionSource = joinInteraction,
                        shape = ControlShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .pressScale(joinInteraction)
                            .testTag("confirm_join_challenge_${challenge.id}")
                    ) {
                        Text("Join", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }

            AnimatedVisibility(
                visible = rulesExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = challenge.rulesSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(
                visible = reportExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                InlineReportCard(
                    defaultTargetType = "CHALLENGE",
                    defaultTargetId = challenge.id,
                    onCancel = onToggleReport,
                    onSubmit = onSubmitReport
                )
            }
        }
    }

    if (showCustomLogDialog) {
        val parsedDelta = customDeltaStr.toLongOrNull() ?: 0L
        val evidenceOk = when {
            requiresEvidence -> evidenceNote.trim().length >= 10
            requiresReview -> evidenceNote.trim().length >= 3
            else -> true
        }
        AlertDialog(
            onDismissRequest = { showCustomLogDialog = false },
            title = { Text(if (requiresReview) "Submit for Review" else "Log ${challenge.unit}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customDeltaStr,
                        onValueChange = { customDeltaStr = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Add ${challenge.unit} (now $currentProgress / ${challenge.targetValue})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = ControlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (requiresReview) {
                        OutlinedTextField(
                            value = evidenceNote,
                            onValueChange = { evidenceNote = it.take(300) },
                            label = {
                                Text(if (requiresEvidence) "Evidence note (min 10 chars)" else "Verification note (min 3 chars)")
                            },
                            placeholder = { Text("Describe what you completed") },
                            minLines = 2,
                            maxLines = 4,
                            shape = ControlShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("challenge_evidence_input_${challenge.id}")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = parsedDelta > 0L && evidenceOk,
                    onClick = {
                        val delta = customDeltaStr.toLongOrNull() ?: 1L
                        val note = evidenceNote.trim()
                        showCustomLogDialog = false
                        onLogProgress(delta, note)
                    }
                ) {
                    Text("Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomLogDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (confirmDeleteDialog) {
        AlertDialog(
            onDismissRequest = { confirmDeleteDialog = false },
            title = { Text("Delete \"${challenge.title}\"?") },
            text = { Text("This challenge will be removed from the Arena.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteDialog = false
                        onDelete()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
