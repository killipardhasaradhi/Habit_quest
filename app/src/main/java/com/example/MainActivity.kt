package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import com.example.ui.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.CloudOff
import com.example.ui.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Notifications
import com.example.ui.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import com.example.ui.icons.filled.Timer
import com.example.ui.icons.filled.Today
import com.example.ui.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CheckCircle
import com.example.ui.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Person
import com.example.ui.icons.outlined.Today
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.core.AccessibilityPrefs
import com.example.core.PreferencesManager
import com.example.core.ReminderEngine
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
import com.example.ui.components.CelebrationBurstOverlay
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NotificationsRemindersScreen
import com.example.ui.components.UserAvatar
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChallengesCommunityScreen
import com.example.ui.screens.FocusTimerScreen
import com.example.ui.screens.HabitsTasksScreen
import com.example.ui.screens.InsightsCoachScreen
import com.example.ui.screens.ProfileAdminScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.formatCountdownSeconds
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.ControlShape
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import com.example.ui.theme.HabitQuestTheme
import com.example.widget.HabitQuestWidgetProvider
import com.example.widget.WidgetSnapshotStore
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class HabitDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    TODAY("Today", Icons.Filled.Today, Icons.Outlined.Today, "nav_today"),
    TRACK("Track", Icons.Filled.CheckCircle, Icons.Outlined.CheckCircle, "nav_track"),
    COMMUNITY("Arena", Icons.Filled.EmojiEvents, Icons.Outlined.EmojiEvents, "nav_community"),
    INSIGHTS("Insights", Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_insights"),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    private val launchTargetState = mutableStateOf<String?>(null)
    private val startupReadyState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launchTargetState.value = intent?.getStringExtra(HabitQuestWidgetProvider.EXTRA_LAUNCH_TARGET)
        // Configure dark edge-to-edge system bars once upfront to prevent mid-frame surface sync resets
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                configureAppCheck(applicationContext, intent)
                ReminderEngine.ensureChannels(applicationContext)
                runCatching {
                    val databaseId = applicationContext.getString(R.string.firestore_database_id)
                    FirebaseFirestore.getInstance(databaseId)
                }
            }
            startupReadyState.value = true
        }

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
            var appliedDarkBars by remember { mutableStateOf(true) }

            LaunchedEffect(isDark) {
                if (isDark != appliedDarkBars) {
                    appliedDarkBars = isDark
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        }
                    )
                }
            }

            HabitQuestTheme(
                darkTheme = isDark,
                textScaleFactor = accessibilityPrefs.textScale
            ) {
                if (!startupReadyState.value) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                } else {
                    HabitQuestRoot(
                        prefsManager = prefsManager,
                        pendingLaunchTarget = launchTargetState.value,
                        onConsumeLaunchTarget = { launchTargetState.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        lifecycleScope.launch(Dispatchers.IO) {
            configureAppCheck(applicationContext, intent)
        }
        intent.getStringExtra(HabitQuestWidgetProvider.EXTRA_LAUNCH_TARGET)?.let { target ->
            launchTargetState.value = target
        }
    }
}

@Composable
private fun HabitQuestRoot(
    prefsManager: PreferencesManager,
    pendingLaunchTarget: String?,
    onConsumeLaunchTarget: () -> Unit
) {
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )
    val uid = currentUser?.uid

    if (uid == null) {
        AuthScreen(onSignedIn = { /* authStateFlow switches to authenticated UI automatically */ })
    } else {
        key(uid) {
            AuthenticatedWorkspace(
                userId = uid,
                prefsManager = prefsManager,
                pendingLaunchTarget = pendingLaunchTarget,
                onConsumeLaunchTarget = onConsumeLaunchTarget
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedWorkspace(
    userId: String,
    prefsManager: PreferencesManager,
    pendingLaunchTarget: String?,
    onConsumeLaunchTarget: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()

    val databaseId = remember(context) { context.getString(R.string.firestore_database_id) }
    val db = remember(databaseId) { FirebaseFirestore.getInstance(databaseId) }

    val viewModel: HabitQuestViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                HabitQuestViewModel(
                    appContext = context.applicationContext,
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

    var hasNotificationPermission by remember {
        mutableStateOf(ReminderEngine.hasNotificationPermission(context))
    }
    var promptedPostLogin by rememberSaveable(userId) { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || ReminderEngine.hasNotificationPermission(context)
        if (granted) {
            viewModel.showMessage("Notifications enabled")
        }
    }

    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotificationPermission = true
        }
    }

    val openSystemNotificationSettings: () -> Unit = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            context.startActivity(fallback)
        }
    }

    // Automatically request required notification permission right after login
    LaunchedEffect(userId) {
        if (!promptedPostLogin) {
            promptedPostLogin = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !ReminderEngine.hasNotificationPermission(context)) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Refresh permission state and keep widget synced across foreground/background transitions
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasNotificationPermission = ReminderEngine.hasNotificationPermission(context)
                    viewModel.syncFocusTimerClockOnResume()
                    viewModel.syncWidgetSnapshotNow()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.syncWidgetSnapshotNow()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val undoBannerEvent by viewModel.undoBannerEvent.collectAsStateWithLifecycle()
    val celebrationEvent by viewModel.celebrationEvent.collectAsStateWithLifecycle()
    val studentSearchResults by viewModel.studentSearchResults.collectAsStateWithLifecycle()
    val isSearchingStudents by viewModel.isSearchingStudents.collectAsStateWithLifecycle()
    val aiCoachState by viewModel.aiCoachState.collectAsStateWithLifecycle()
    val adminConsoleState by viewModel.adminConsoleState.collectAsStateWithLifecycle()
    val exportedJson by viewModel.exportedJson.collectAsStateWithLifecycle()
    val isUploadingPhoto by viewModel.isUploadingPhoto.collectAsStateWithLifecycle()
    val focusTimerState by viewModel.focusTimerState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(HabitDestination.TODAY) }
    var showNotificationsScreen by remember { mutableStateOf(false) }
    var showFocusTimerScreen by remember { mutableStateOf(false) }
    var hideAppChrome by remember { mutableStateOf(false) }
    var showAddTaskComposer by remember { mutableStateOf(false) }
    var showAddHabitComposer by remember { mutableStateOf(false) }
    var openCoachTabTrigger by remember { mutableIntStateOf(0) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(pendingLaunchTarget) {
        when (pendingLaunchTarget) {
            HabitQuestWidgetProvider.TARGET_TODAY -> {
                showFocusTimerScreen = false
                showNotificationsScreen = false
                currentDest = HabitDestination.TODAY
                onConsumeLaunchTarget()
            }
            HabitQuestWidgetProvider.TARGET_FOCUS -> {
                showNotificationsScreen = false
                currentDest = HabitDestination.TODAY
                showFocusTimerScreen = true
                onConsumeLaunchTarget()
            }
        }
    }

    LaunchedEffect(currentDest) {
        hideAppChrome = false
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(undoBannerEvent?.id) {
        undoBannerEvent?.let { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = "Undo",
                withDismissAction = false,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.performUndo(event)
            } else {
                viewModel.clearUndoBanner()
            }
        }
    }

    BackHandler(enabled = currentDest != HabitDestination.TODAY && !showNotificationsScreen && !showFocusTimerScreen && !hideAppChrome) {
        currentDest = HabitDestination.TODAY
    }

    val dashData = (uiState as? UiState.Success)?.data
    val unreadCount = dashData?.unreadNotificationCount ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val chromeVisible = !showNotificationsScreen && !showFocusTimerScreen && !hideAppChrome

        Scaffold(
            contentWindowInsets = if (chromeVisible) {
                WindowInsets(0, 0, 0, 0)
            } else {
                WindowInsets.safeDrawing
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    .union(
                        WindowInsets.navigationBars
                            .union(WindowInsets.ime)
                            .only(WindowInsetsSides.Bottom)
                    )
            },
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (chromeVisible) {
                    Column {
                        TopAppBar(
                            title = {
                                Text(
                                    text = if (currentDest == HabitDestination.TODAY) "HabitQuest" else currentDest.label,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                titleContentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            actions = {
                                if (focusTimerState.isRunning || focusTimerState.isAlarmRinging) {
                                    val isAlarm = focusTimerState.isAlarmRinging
                                    val pillBg = if (isAlarm) com.example.ui.theme.GoldSoft else BrandGreenSoft
                                    val pillFg = if (isAlarm) com.example.ui.theme.GoldAccent else BrandGreen
                                    Surface(
                                        color = pillBg,
                                        contentColor = pillFg,
                                        shape = ControlShape,
                                        border = BorderStroke(1.dp, pillFg.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .minimumInteractiveComponentSize()
                                            .clickable { showFocusTimerScreen = true }
                                            .testTag("topbar_focus_timer_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Timer,
                                                contentDescription = if (isAlarm) "Focus Timer finished" else "Focus Timer running",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (isAlarm) "TIME'S UP" else formatCountdownSeconds(focusTimerState.remainingSeconds),
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                } else {
                                    IconButton(
                                        onClick = { showFocusTimerScreen = true },
                                        modifier = Modifier.testTag("topbar_focus_timer_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Timer,
                                            contentDescription = "Focus Timer"
                                        )
                                    }
                                }
                                if (currentDest != HabitDestination.PROFILE && dashData?.profile != null) {
                                    IconButton(
                                        onClick = { currentDest = HabitDestination.PROFILE },
                                        modifier = Modifier.testTag("topbar_profile_avatar_button")
                                    ) {
                                        UserAvatar(
                                            photoBase64 = dashData.profile.avatarPhotoBase64,
                                            avatarColorHex = dashData.profile.avatarColorHex,
                                            displayName = dashData.profile.displayName,
                                            size = 32.dp,
                                            borderColor = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showNotificationsScreen = true },
                                    modifier = Modifier.testTag("notifications_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadCount > 0) {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                                ) {
                                                    Text(
                                                        text = unreadCount.coerceAtMost(99).toString(),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFeatureSettings = "tnum"
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (unreadCount > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                            contentDescription = "Notifications"
                                        )
                                    }
                                }
                            }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail && chromeVisible) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            HabitDestination.entries.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationBarItem(
                                    selected = selected,
                                    alwaysShowLabel = true,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail && chromeVisible) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            HabitDestination.entries.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                            AnimatedVisibility(
                                visible = !isOnline,
                                enter = expandVertically() + fadeIn(tween(180)),
                                exit = shrinkVertically() + fadeOut(tween(150))
                            ) {
                                Surface(
                                    color = GoldSoft,
                                    contentColor = GoldAccent,
                                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                                    shape = ControlShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                        .testTag("offline_status_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudOff,
                                            contentDescription = "Offline",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Offline · Changes saved locally and sync automatically",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (val state = uiState) {
                                is UiState.Loading -> {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    }
                                }

                                is UiState.Error -> {
                                    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                                        EmptyStateCard(
                                            icon = Icons.Default.Today,
                                            title = "Sync Interrupted",
                                            message = state.message
                                        )
                                    }
                                }

                                is UiState.Success -> {
                                    val overlayKey = when {
                                        showFocusTimerScreen -> "FOCUS"
                                        showNotificationsScreen -> "NOTIFS"
                                        else -> "MAIN"
                                    }
                                    AnimatedContent(
                                        targetState = overlayKey,
                                        transitionSpec = {
                                            if (targetState != "MAIN") {
                                                (slideInHorizontally { it / 3 } + fadeIn(tween(150))) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut(tween(120)))
                                            } else {
                                                (slideInHorizontally { -it / 3 } + fadeIn(tween(150))) togetherWith (slideOutHorizontally { it / 4 } + fadeOut(tween(120)))
                                            }
                                        },
                                        label = "overlayScreenTransition"
                                    ) { activeOverlay ->
                                        when (activeOverlay) {
                                            "FOCUS" -> FocusTimerScreen(
                                                state = focusTimerState,
                                                data = state.data,
                                                onSelectPresetSeconds = { viewModel.selectFocusPresetSeconds(it) },
                                                onAddMinutes = { viewModel.addFocusMinutes(it) },
                                                onApplyCustomDuration = { h, m, s -> viewModel.applyCustomFocusDuration(h, m, s) },
                                                onCustomLabelChange = { viewModel.setCustomFocusLabel(it) },
                                                onSelectFocusTrack = { viewModel.selectFocusTrack(it) },
                                                onFocusVolumeChange = { viewModel.setFocusMusicVolume(it) },
                                                onTogglePreviewMusic = { viewModel.togglePreviewFocusTrack() },
                                                onSelectCompletionChime = { viewModel.selectCompletionChime(it) },
                                                onPreviewCompletionChime = { viewModel.previewCompletionChime() },
                                                onStopAlarm = { viewModel.stopCompletionAlarm() },
                                                onToggleRunning = { viewModel.toggleFocusRunning() },
                                                onReset = { viewModel.resetFocusTimer() },
                                                onSelectLinkedItem = { viewModel.setLinkedFocusItem(it) },
                                                onBack = { showFocusTimerScreen = false }
                                            )

                                            "NOTIFS" -> NotificationsRemindersScreen(
                                                hasNotificationPermission = hasNotificationPermission,
                                                notifications = state.data.notifications,
                                                onRequestPermission = requestNotificationPermission,
                                                onOpenSystemSettings = openSystemNotificationSettings,
                                                onSendTestNotification = { viewModel.sendTestReminder() },
                                                onMarkNotificationRead = { viewModel.markNotificationRead(it) },
                                                onBack = { showNotificationsScreen = false }
                                            )

                                            else -> DestinationBody(
                                                destination = currentDest,
                                                data = state.data,
                                                viewModel = viewModel,
                                                hasNotificationPermission = hasNotificationPermission,
                                                onRequestPermission = requestNotificationPermission,
                                                onOpenSystemSettings = openSystemNotificationSettings,
                                                studentSearchResults = studentSearchResults,
                                                isSearchingStudents = isSearchingStudents,
                                                aiCoachState = aiCoachState,
                                                openCoachTabTrigger = openCoachTabTrigger,
                                                adminConsoleState = adminConsoleState,
                                                exportedJson = exportedJson,
                                                isOnline = isOnline,
                                                isUploadingPhoto = isUploadingPhoto,
                                                isDeletingAccount = isDeletingAccount,
                                                showAddTaskComposer = showAddTaskComposer,
                                                onSetShowAddTaskComposer = { showAddTaskComposer = it },
                                                showAddHabitComposer = showAddHabitComposer,
                                                onSetShowAddHabitComposer = { showAddHabitComposer = it },
                                                onOpenTrackCoach = {
                                                    openCoachTabTrigger++
                                                    currentDest = HabitDestination.TRACK
                                                },
                                                onHideAppChrome = { hideAppChrome = it },
                                                onNavigate = { currentDest = it },
                                                onSignOut = {
                                                    viewModel.stopFocusTimerAndAudio()
                                                    WidgetSnapshotStore.clearOnSignOut(context)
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
                }

                CelebrationBurstOverlay(
                    event = celebrationEvent,
                    onDismiss = { viewModel.clearCelebration() },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}

@Composable
private fun DestinationBody(
    destination: HabitDestination,
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    studentSearchResults: List<com.example.domain.model.UserProfile>,
    isSearchingStudents: Boolean,
    aiCoachState: com.example.core.AiUiState<com.example.engines.AiCoachRecommendationResult>,
    openCoachTabTrigger: Int,
    adminConsoleState: UiState<com.example.ui.AdminConsoleData>,
    exportedJson: String?,
    isOnline: Boolean,
    isUploadingPhoto: Boolean,
    isDeletingAccount: Boolean,
    showAddTaskComposer: Boolean,
    onSetShowAddTaskComposer: (Boolean) -> Unit,
    showAddHabitComposer: Boolean,
    onSetShowAddHabitComposer: (Boolean) -> Unit,
    onOpenTrackCoach: () -> Unit,
    onHideAppChrome: (Boolean) -> Unit,
    onNavigate: (HabitDestination) -> Unit,
    onSignOut: () -> Unit
) {
    AnimatedContent(
        targetState = destination,
        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
        label = "destinationTabAnim"
    ) { dest ->
        when (dest) {
            HabitDestination.TODAY -> TodayScreen(
                data = data,
                viewModel = viewModel,
                hasNotificationPermission = hasNotificationPermission,
                onRequestPermission = onRequestPermission,
                onOpenSystemSettings = onOpenSystemSettings,
                onNavigateToTrack = { onNavigate(HabitDestination.TRACK) },
                onOpenAiCoach = onOpenTrackCoach,
                onQuickAddTask = {
                    onSetShowAddTaskComposer(true)
                    onNavigate(HabitDestination.TRACK)
                },
                onQuickAddHabit = {
                    onSetShowAddHabitComposer(true)
                    onNavigate(HabitDestination.TRACK)
                }
            )

            HabitDestination.TRACK -> HabitsTasksScreen(
                data = data,
                viewModel = viewModel,
                aiCoachState = aiCoachState,
                openCoachTabTrigger = openCoachTabTrigger,
                showAddTaskDialog = showAddTaskComposer,
                onSetShowAddTaskDialog = onSetShowAddTaskComposer,
                showAddHabitDialog = showAddHabitComposer,
                onSetShowAddHabitDialog = onSetShowAddHabitComposer,
                onHideAppChrome = onHideAppChrome
            )

            HabitDestination.COMMUNITY -> ChallengesCommunityScreen(
                data = data,
                viewModel = viewModel,
                searchResults = studentSearchResults,
                isSearching = isSearchingStudents,
                onHideAppChrome = onHideAppChrome
            )

            HabitDestination.INSIGHTS -> InsightsCoachScreen(
                data = data,
                viewModel = viewModel
            )

            HabitDestination.PROFILE -> ProfileAdminScreen(
                data = data,
                viewModel = viewModel,
                hasNotificationPermission = hasNotificationPermission,
                onRequestPermission = onRequestPermission,
                onOpenSystemSettings = onOpenSystemSettings,
                adminConsoleState = adminConsoleState,
                exportedJson = exportedJson,
                isOnline = isOnline,
                isUploadingPhoto = isUploadingPhoto,
                isDeletingAccount = isDeletingAccount,
                onHideAppChrome = onHideAppChrome,
                onSignOut = onSignOut
            )
        }
    }
}
