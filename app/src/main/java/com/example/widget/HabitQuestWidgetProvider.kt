package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.core.ConnectivityMonitor
import com.example.core.PreferencesManager
import com.example.core.ReminderEngine
import com.example.core.configureAppCheck
import com.example.domain.model.ChallengeMembership
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitItem
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.TaskItem
import com.example.domain.model.UserProfile
import com.example.domain.model.XpLedgerEntry
import com.example.domain.model.XpSourceType
import com.example.engines.Engine2TrackingRepository
import com.example.engines.Engine3CommunityRepository
import com.example.engines.Engine4GamificationRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PinWidgetResult {
    REQUESTED,
    UNSUPPORTED_LAUNCHER
}

class HabitQuestWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH_WIDGET,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> notifyWidgets(context)

            ACTION_WIDGET_ITEM_CLICK -> {
                val op = intent.getStringExtra(EXTRA_WIDGET_OP) ?: OP_OPEN_TODAY
                if (op == OP_COMPLETE_ITEM) {
                    val itemId = intent.getStringExtra(EXTRA_ITEM_ID).orEmpty()
                    val kind = intent.getStringExtra(EXTRA_ITEM_KIND).orEmpty()
                    if (itemId.isNotBlank() && kind.isNotBlank()) {
                        // Instant optimistic feedback on home screen
                        WidgetSnapshotStore.markItemDoneLocally(context, itemId, kind)
                        val pendingResult = goAsync()
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                persistCompletionToFirestore(context.applicationContext, itemId, kind)
                            } finally {
                                pendingResult.finish()
                            }
                        }
                    }
                } else {
                    val launchIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(EXTRA_LAUNCH_TARGET, TARGET_TODAY)
                    }
                    runCatching { context.startActivity(launchIntent) }
                }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            updateSingleWidget(context, appWidgetManager, appWidgetId, options)
        }
        if (appWidgetIds.isNotEmpty()) {
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list_view)
        }
        scheduleNextTransitionRefresh(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateSingleWidget(context, appWidgetManager, appWidgetId, newOptions)
        appWidgetManager.notifyAppWidgetViewDataChanged(intArrayOf(appWidgetId), R.id.widget_list_view)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelTransitionRefresh(context)
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_WIDGET"
        const val ACTION_WIDGET_ITEM_CLICK = "com.example.widget.ACTION_WIDGET_ITEM_CLICK"
        const val EXTRA_WIDGET_OP = "extra_widget_op"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_ITEM_KIND = "extra_item_kind"
        const val OP_OPEN_TODAY = "OP_OPEN_TODAY"
        const val OP_COMPLETE_ITEM = "OP_COMPLETE_ITEM"
        const val EXTRA_LAUNCH_TARGET = "extra_launch_target"
        const val TARGET_TODAY = "TODAY"
        const val TARGET_FOCUS = "FOCUS"
        private const val REQUEST_CODE_TRANSITION_REFRESH = 9104

        fun notifyWidgets(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val component = ComponentName(appCtx, HabitQuestWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) {
                cancelTransitionRefresh(appCtx)
                return
            }
            for (id in ids) {
                val opts = manager.getAppWidgetOptions(id)
                updateSingleWidget(appCtx, manager, id, opts)
            }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
            scheduleNextTransitionRefresh(appCtx)
        }

        fun installedWidgetCount(context: Context): Int {
            val manager = AppWidgetManager.getInstance(context.applicationContext)
            val component = ComponentName(context.applicationContext, HabitQuestWidgetProvider::class.java)
            return runCatching { manager.getAppWidgetIds(component).size }.getOrDefault(0)
        }

        fun requestPinWidget(context: Context): PinWidgetResult {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                return PinWidgetResult.UNSUPPORTED_LAUNCHER
            }
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, HabitQuestWidgetProvider::class.java)
            if (!manager.isRequestPinAppWidgetSupported) {
                return PinWidgetResult.UNSUPPORTED_LAUNCHER
            }
            val callbackIntent = Intent(context, HabitQuestWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            val successCallback = PendingIntent.getBroadcast(
                context,
                9102,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val launched = manager.requestPinAppWidget(component, null, successCallback)
            return if (launched) PinWidgetResult.REQUESTED else PinWidgetResult.UNSUPPORTED_LAUNCHER
        }

        private suspend fun DocumentReference.getFast(online: Boolean): DocumentSnapshot? {
            if (!online) {
                return runCatching { get(Source.CACHE).await() }.getOrNull()
            }
            return withTimeoutOrNull(2500L) {
                runCatching { get(Source.DEFAULT).await() }.getOrNull()
            } ?: runCatching { get(Source.CACHE).await() }.getOrNull()
        }

        private suspend fun Query.getFast(online: Boolean): QuerySnapshot? {
            if (!online) {
                return runCatching { get(Source.CACHE).await() }.getOrNull()
            }
            return withTimeoutOrNull(2500L) {
                runCatching { get(Source.DEFAULT).await() }.getOrNull()
            } ?: runCatching { get(Source.CACHE).await() }.getOrNull()
        }

        private suspend fun persistCompletionToFirestore(
            appCtx: Context,
            itemId: String,
            kind: String
        ) {
            withTimeoutOrNull(7500L) {
                configureAppCheck(appCtx, null)
                val auth = Firebase.auth
                val uid = auth.currentUser?.uid ?: return@withTimeoutOrNull
                val databaseId = appCtx.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val engine2 = Engine2TrackingRepository(db, auth)
                val engine3 = Engine3CommunityRepository(db, auth)
                val engine4 = Engine4GamificationRepository(db, auth)
                val prefs = PreferencesManager(appCtx)
                val todayKey = Engine2TrackingRepository.todayDateKey()
                val isOnline = ConnectivityMonitor.isCurrentlyOnline(appCtx)

                val profile = db.collection("users").document(uid)
                    .getFast(isOnline)
                    ?.toObject(UserProfile::class.java)

                val todayEarnedXp = runCatching {
                    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    db.collection("users").document(uid).collection("xp_ledger")
                        .getFast(isOnline)
                        ?.toObjects(XpLedgerEntry::class.java)
                        ?.filter { entry ->
                            val ts = entry.createdAt?.toDate() ?: return@filter false
                            fmt.format(ts) == todayKey
                        }
                        ?.sumOf { it.xpDelta }
                        ?: 0L
                }.getOrDefault(0L)

                if (kind == "TASK") {
                    val task = db.collection("users").document(uid).collection("tasks").document(itemId)
                        .getFast(isOnline)
                        ?.toObject(TaskItem::class.java)
                        ?: return@withTimeoutOrNull
                    if (!task.completed) {
                        val res = engine2.toggleTaskCompleted(task, completed = true)
                        if (res.isFailure) return@withTimeoutOrNull
                        ReminderEngine.cancelReminder(appCtx, task.id)
                        val existingRem = prefs.getReminderSchedulesSnapshot().firstOrNull { it.itemId == task.id }
                        if (existingRem != null) {
                            prefs.upsertReminderSchedule(existingRem.copy(enabled = false))
                        }
                        if (profile != null) {
                            engine4.awardXpOnce(
                                currentProfile = profile,
                                sourceType = XpSourceType.TASK,
                                sourceId = task.id,
                                description = "Task done: ${task.title}",
                                requestedXp = PlatformCatalogs.XP_PER_TASK,
                                requestedCoins = PlatformCatalogs.COINS_PER_TASK,
                                todayEarnedXp = todayEarnedXp
                            )
                        }
                    }
                    WidgetSnapshotStore.clearPendingCompletion(appCtx, itemId, kind, todayKey)
                } else if (kind == "HABIT") {
                    val habit = db.collection("users").document(uid).collection("habits").document(itemId)
                        .getFast(isOnline)
                        ?.toObject(HabitItem::class.java)
                        ?: return@withTimeoutOrNull

                    val habitCheckIns = db.collection("users").document(uid).collection("checkins")
                        .whereEqualTo("habitId", itemId)
                        .getFast(isOnline)
                        ?.toObjects(HabitCheckIn::class.java)
                        .orEmpty()

                    val todayCi = habitCheckIns.firstOrNull { it.dateKey == todayKey }
                    val alreadyCompleted = todayCi?.status == CheckInStatus.COMPLETED.name
                    if (!alreadyCompleted) {
                        val currentLogged = todayCi?.loggedValue ?: 0L
                        val targetVal = if (habit.reduceGoal) currentLogged else habit.targetValue
                        val outcome = engine2.recordCheckIn(
                            habit = habit,
                            dateKey = todayKey,
                            newLoggedValue = targetVal,
                            existingCheckIns = habitCheckIns,
                            confirmAtMostDone = true
                        ).getOrNull() ?: return@withTimeoutOrNull

                        var updatedProfile = profile
                        var runningTodayXp = todayEarnedXp

                        if (outcome.loggedDelta > 0L || outcome.newlyCompleted) {
                            val activeMemberships = db.collection("users").document(uid)
                                .collection("challenge_memberships")
                                .getFast(isOnline)
                                ?.toObjects(ChallengeMembership::class.java)
                                .orEmpty()
                            val delta = if (outcome.loggedDelta > 0L) outcome.loggedDelta else targetVal.coerceAtLeast(1L)
                            val newlyCompletedChallenges = engine3.applyEligibleActivityToChallenges(
                                unit = habit.unit,
                                deltaAmount = delta,
                                dateKey = todayKey,
                                activeMemberships = activeMemberships
                            ).getOrDefault(emptyList())

                            if (updatedProfile != null) {
                                for (completed in newlyCompletedChallenges) {
                                    val activeProfile = updatedProfile ?: break
                                    engine4.awardXpOnce(
                                        currentProfile = activeProfile,
                                        sourceType = XpSourceType.CHALLENGE,
                                        sourceId = completed.challengeId,
                                        description = "Completed challenge: ${completed.challengeTitle}",
                                        requestedXp = completed.xpReward.coerceIn(10L, 400L),
                                        requestedCoins = 20L,
                                        todayEarnedXp = runningTodayXp
                                    ).onSuccess { award ->
                                        if (award.awarded) {
                                            updatedProfile = activeProfile.copy(
                                                xp = activeProfile.xp + award.xpAdded,
                                                coins = activeProfile.coins + award.coinsAdded,
                                                level = award.newLevel
                                            )
                                            runningTodayXp += award.xpAdded
                                        }
                                    }
                                }
                            }
                        }

                        val profileForCheckIn = updatedProfile
                        if (outcome.status == CheckInStatus.COMPLETED && profileForCheckIn != null) {
                            engine4.awardXpOnce(
                                currentProfile = profileForCheckIn,
                                sourceType = XpSourceType.CHECKIN,
                                sourceId = outcome.checkInId,
                                description = "Habit: ${habit.title}",
                                requestedXp = PlatformCatalogs.XP_PER_HABIT_CHECKIN,
                                requestedCoins = PlatformCatalogs.COINS_PER_HABIT,
                                todayEarnedXp = runningTodayXp
                            ).onSuccess { award ->
                                if (award.awarded) {
                                    updatedProfile = profileForCheckIn.copy(
                                        xp = profileForCheckIn.xp + award.xpAdded,
                                        coins = profileForCheckIn.coins + award.coinsAdded,
                                        level = award.newLevel
                                    )
                                    runningTodayXp += award.xpAdded
                                }
                            }

                            val profileForStreak = updatedProfile
                            if (profileForStreak != null && outcome.newlyCompleted && outcome.newStreak in listOf(3L, 7L, 14L, 30L)) {
                                engine4.awardXpOnce(
                                    currentProfile = profileForStreak,
                                    sourceType = XpSourceType.STREAK,
                                    sourceId = "${habit.id}_streak_${outcome.newStreak}",
                                    description = "${outcome.newStreak}-day streak on ${habit.title}",
                                    requestedXp = PlatformCatalogs.XP_STREAK_BONUS,
                                    requestedCoins = 10L,
                                    todayEarnedXp = runningTodayXp
                                )
                            }
                        }
                    }
                    WidgetSnapshotStore.clearPendingCompletion(appCtx, itemId, kind, todayKey)
                }
            }
        }

        private fun scheduleNextTransitionRefresh(context: Context) {
            val appCtx = context.applicationContext
            if (installedWidgetCount(appCtx) <= 0) {
                cancelTransitionRefresh(appCtx)
                return
            }
            val nowMs = System.currentTimeMillis()
            val snapshot = WidgetSnapshotStore.loadFreshSnapshot(appCtx, nowMs)
            val nextTransition = WidgetSnapshotStore.nextTransitionMillis(snapshot, nowMs)
            val hasLiveOrConfirm = snapshot.items.any {
                it.progressPercent >= 0 || it.statusTag == "CONFIRM"
            }
            val targetTime = when {
                hasLiveOrConfirm && nextTransition != null -> minOf(nextTransition + 1_500L, nowMs + 60_000L)
                hasLiveOrConfirm -> nowMs + 60_000L
                nextTransition != null -> nextTransition + 1_500L
                else -> null
            }
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = transitionPendingIntent(appCtx)
            if (targetTime == null) {
                alarmManager.cancel(pi)
                return
            }
            val triggerAt = targetTime.coerceAtLeast(nowMs + 15_000L)
            runCatching {
                alarmManager.set(AlarmManager.RTC, triggerAt, pi)
            }
        }

        private fun cancelTransitionRefresh(context: Context) {
            val appCtx = context.applicationContext
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarmManager.cancel(transitionPendingIntent(appCtx))
        }

        private fun transitionPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, HabitQuestWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_TRANSITION_REFRESH,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle?
        ) {
            val snapshot = WidgetSnapshotStore.loadFreshSnapshot(context)
            val displayPrefs = WidgetSnapshotStore.loadDisplayPrefs(context)
            val views = RemoteViews(context.packageName, R.layout.widget_today_summary)

            // Click header/root -> open Today
            val openTodayIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_LAUNCH_TARGET, TARGET_TODAY)
            }
            val openTodayPending = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 1,
                openTodayIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openTodayPending)

            // Click timer icon -> open Focus Timer
            val openFocusIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_LAUNCH_TARGET, TARGET_FOCUS)
            }
            val openFocusPending = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 2,
                openFocusIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_focus_button, openFocusPending)

            // Click refresh icon -> re-evaluate widget state
            val refreshIntent = Intent(context, HabitQuestWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 3,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_button, refreshPending)

            // Header & Summary
            val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 170) ?: 170
            views.setTextViewText(R.id.widget_title, "Today")
            if (snapshot.dateLabel.isNotBlank() && minHeightDp >= 125) {
                views.setViewVisibility(R.id.widget_date_label, View.VISIBLE)
                views.setTextViewText(R.id.widget_date_label, snapshot.dateLabel)
            } else {
                views.setViewVisibility(R.id.widget_date_label, View.GONE)
            }

            if (snapshot.signedIn && displayPrefs.showXpBadge && minWidthDp >= 210) {
                views.setViewVisibility(R.id.widget_xp_pill, View.VISIBLE)
                val pillText = if (snapshot.bestStreak > 0) {
                    "LV ${snapshot.level} · ${snapshot.bestStreak}d"
                } else {
                    "LV ${snapshot.level} · ${snapshot.xp} XP"
                }
                views.setTextViewText(R.id.widget_xp_pill, pillText)
            } else {
                views.setViewVisibility(R.id.widget_xp_pill, View.GONE)
            }

            views.setTextViewText(
                R.id.widget_summary,
                WidgetSnapshotStore.summaryLine(snapshot, displayPrefs.showTasks)
            )
            views.setTextViewText(
                R.id.widget_percent,
                if (snapshot.signedIn) "${snapshot.completionPercent}%" else "—"
            )
            views.setProgressBar(
                R.id.widget_progress,
                100,
                if (snapshot.signedIn) snapshot.completionPercent else 0,
                false
            )

            // Explicit mutable broadcast template so ListView rows can either open Today OR complete directly
            val itemTemplateIntent = Intent(context, HabitQuestWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_ITEM_CLICK
            }
            val templateFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val itemTemplatePending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 4,
                itemTemplateIntent,
                templateFlags
            )

            // Bind scrollable ListView adapter for all Today Habits and Tasks
            val serviceIntent = Intent(context, HabitQuestWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse("habitquest://widget/$appWidgetId")
            }
            views.setRemoteAdapter(R.id.widget_list_view, serviceIntent)
            views.setEmptyView(R.id.widget_list_view, R.id.widget_empty_message)
            views.setPendingIntentTemplate(R.id.widget_list_view, itemTemplatePending)

            views.setTextViewText(
                R.id.widget_empty_message,
                when {
                    !snapshot.signedIn -> "Sign in to view today's schedule"
                    snapshot.habitsTotal == 0 && snapshot.tasksTotal == 0 -> "Nothing scheduled today"
                    else -> "All done for today"
                }
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
