package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AccessibilityPrefs
import com.example.core.PreferencesManager
import com.example.core.ThemeMode
import com.example.core.UiState
import com.example.core.authStateFlow
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.engines.AiCoachRepository
import com.example.engines.Engine1IdentityRepository
import com.example.engines.Engine2TrackingRepository
import com.example.engines.Engine3CommunityRepository
import com.example.engines.Engine4GamificationRepository
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NotificationSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChallengesCommunityScreen
import com.example.ui.screens.HabitsTasksScreen
import com.example.ui.screens.InsightsCoachScreen
import com.example.ui.screens.ProfileAdminScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.HabitQuestTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class HabitDestination(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    TODAY("Today", Icons.Default.Today, "nav_today"),
    TRACK("Track", Icons.Default.CheckCircle, "nav_track"),
    COMMUNITY("Challenges", Icons.Default.EmojiEvents, "nav_community"),
    INSIGHTS("Insights", Icons.Default.Analytics, "nav_insights"),
    PROFILE("Profile", Icons.Default.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App Check MUST run before enableEdgeToEdge / setContent / any Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val prefsManager = remember { PreferencesManager(context.applicationContext) }
            val accessibilityPrefs by prefsManager.accessibilityPrefs.collectAsStateWithLifecycle(
                initialValue = AccessibilityPrefs()
            )
            val isDark = when (accessibilityPrefs.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            HabitQuestTheme(
                darkTheme = isDark,
                textScaleFactor = accessibilityPrefs.textScale
            ) {
                HabitQuestRoot(prefsManager = prefsManager)
            }
        }
    }
}

@Composable
private fun HabitQuestRoot(prefsManager: PreferencesManager) {
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )

    if (currentUser == null) {
        AuthScreen(onSignedIn = { /* authStateFlow switches to authenticated UI automatically */ })
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            AuthenticatedWorkspace(
                userId = uid,
                prefsManager = prefsManager
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedWorkspace(
    userId: String,
    prefsManager: PreferencesManager
) {
    val context = LocalContext.current
    val credentialManager = remember { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()

    val databaseId = remember(context) { context.getString(R.string.firestore_database_id) }
    val db = remember(databaseId) { FirebaseFirestore.getInstance(databaseId) }

    val viewModel: HabitQuestViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                HabitQuestViewModel(
                    currentUserId = userId,
                    engine1 = Engine1IdentityRepository(db),
                    engine2 = Engine2TrackingRepository(db),
                    engine3 = Engine3CommunityRepository(db),
                    engine4 = Engine4GamificationRepository(db),
                    aiCoachRepo = AiCoachRepository(),
                    prefsManager = prefsManager
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val studentSearchResults by viewModel.studentSearchResults.collectAsStateWithLifecycle()
    val isSearchingStudents by viewModel.isSearchingStudents.collectAsStateWithLifecycle()
    val aiCoachState by viewModel.aiCoachState.collectAsStateWithLifecycle()
    val adminConsoleState by viewModel.adminConsoleState.collectAsStateWithLifecycle()
    val exportedJson by viewModel.exportedJson.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(HabitDestination.TODAY) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showAddHabitDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = currentDest != HabitDestination.TODAY || showNotificationsSheet) {
        if (showNotificationsSheet) {
            showNotificationsSheet = false
        } else {
            currentDest = HabitDestination.TODAY
        }
    }

    val unreadCount = (uiState as? UiState.Success)?.data?.unreadNotificationCount ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (currentDest == HabitDestination.TODAY) "HabitQuest" else currentDest.label,
                            style = MaterialTheme.typography.headlineSmall
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    actions = {
                        IconButton(
                            onClick = { showNotificationsSheet = true },
                            modifier = Modifier.testTag("notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge { Text(unreadCount.coerceAtMost(99).toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Notifications"
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        HabitDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        HabitDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                        when (val state = uiState) {
                            is UiState.Loading -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }

                            is UiState.Error -> {
                                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                    EmptyStateCard(
                                        icon = Icons.Default.Today,
                                        title = "Sync Interrupted",
                                        message = state.message
                                    )
                                }
                            }

                            is UiState.Success -> {
                                DestinationBody(
                                    destination = currentDest,
                                    data = state.data,
                                    viewModel = viewModel,
                                    studentSearchResults = studentSearchResults,
                                    isSearchingStudents = isSearchingStudents,
                                    aiCoachState = aiCoachState,
                                    adminConsoleState = adminConsoleState,
                                    exportedJson = exportedJson,
                                    showAddTaskDialog = showAddTaskDialog,
                                    onSetShowAddTaskDialog = { showAddTaskDialog = it },
                                    showAddHabitDialog = showAddHabitDialog,
                                    onSetShowAddHabitDialog = { showAddHabitDialog = it },
                                    onNavigate = { currentDest = it },
                                    onSignOut = {
                                        signOutUser(credentialManager = credentialManager, scope = scope)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsSheet) {
        val notifs = (uiState as? UiState.Success)?.data?.notifications.orEmpty()
        NotificationSheet(
            notifications = notifs,
            onMarkRead = { viewModel.markNotificationRead(it) },
            onDismiss = { showNotificationsSheet = false }
        )
    }
}

@Composable
private fun DestinationBody(
    destination: HabitDestination,
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    studentSearchResults: List<com.example.domain.model.UserProfile>,
    isSearchingStudents: Boolean,
    aiCoachState: com.example.core.AiUiState<com.example.engines.AiCoachRecommendationResult>,
    adminConsoleState: UiState<com.example.ui.AdminConsoleData>,
    exportedJson: String?,
    showAddTaskDialog: Boolean,
    onSetShowAddTaskDialog: (Boolean) -> Unit,
    showAddHabitDialog: Boolean,
    onSetShowAddHabitDialog: (Boolean) -> Unit,
    onNavigate: (HabitDestination) -> Unit,
    onSignOut: () -> Unit
) {
    when (destination) {
        HabitDestination.TODAY -> TodayScreen(
            data = data,
            viewModel = viewModel,
            onNavigateToTrack = { onNavigate(HabitDestination.TRACK) },
            onQuickAddTask = {
                onSetShowAddTaskDialog(true)
                onNavigate(HabitDestination.TRACK)
            },
            onQuickAddHabit = {
                onSetShowAddHabitDialog(true)
                onNavigate(HabitDestination.TRACK)
            }
        )

        HabitDestination.TRACK -> HabitsTasksScreen(
            data = data,
            viewModel = viewModel,
            showAddTaskDialog = showAddTaskDialog,
            onSetShowAddTaskDialog = onSetShowAddTaskDialog,
            showAddHabitDialog = showAddHabitDialog,
            onSetShowAddHabitDialog = onSetShowAddHabitDialog
        )

        HabitDestination.COMMUNITY -> ChallengesCommunityScreen(
            data = data,
            viewModel = viewModel,
            searchResults = studentSearchResults,
            isSearching = isSearchingStudents
        )

        HabitDestination.INSIGHTS -> InsightsCoachScreen(
            data = data,
            viewModel = viewModel,
            aiCoachState = aiCoachState
        )

        HabitDestination.PROFILE -> ProfileAdminScreen(
            data = data,
            viewModel = viewModel,
            adminConsoleState = adminConsoleState,
            exportedJson = exportedJson,
            onSignOut = onSignOut
        )
    }
}
