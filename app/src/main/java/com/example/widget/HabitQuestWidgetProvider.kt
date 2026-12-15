package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

enum class PinWidgetResult {
    REQUESTED,
    UNSUPPORTED_LAUNCHER
}

class HabitQuestWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            notifyWidgets(context)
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
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateSingleWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_WIDGET"
        const val EXTRA_LAUNCH_TARGET = "extra_launch_target"
        const val TARGET_TODAY = "TODAY"
        const val TARGET_FOCUS = "FOCUS"

        fun notifyWidgets(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val component = ComponentName(appCtx, HabitQuestWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            for (id in ids) {
                val opts = manager.getAppWidgetOptions(id)
                updateSingleWidget(appCtx, manager, id, opts)
            }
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

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle?
        ) {
            val snapshot = WidgetSnapshotStore.loadFreshSnapshot(context)
            val displayPrefs = WidgetSnapshotStore.loadDisplayPrefs(context)
            val views = RemoteViews(context.packageName, R.layout.widget_today_summary)

            // Click root -> open Today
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
            views.setTextViewText(R.id.widget_title, "Today")
            if (snapshot.signedIn && displayPrefs.showXpBadge) {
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

            // Responsive row budget based on widget height
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 170) ?: 170
            val maxRows = when {
                minHeightDp >= 170 -> 4
                minHeightDp >= 130 -> 3
                else -> 2
            }

            val visibleItems = if (!snapshot.signedIn) {
                emptyList()
            } else {
                snapshot.items
                    .filter { displayPrefs.showTasks || it.kind == "HABIT" }
                    .take(maxRows)
            }

            val rowConfigs = listOf(
                Triple(R.id.widget_row_0, R.id.widget_badge_0, R.id.widget_title_0 to R.id.widget_meta_0),
                Triple(R.id.widget_row_1, R.id.widget_badge_1, R.id.widget_title_1 to R.id.widget_meta_1),
                Triple(R.id.widget_row_2, R.id.widget_badge_2, R.id.widget_title_2 to R.id.widget_meta_2),
                Triple(R.id.widget_row_3, R.id.widget_badge_3, R.id.widget_title_3 to R.id.widget_meta_3)
            )

            if (visibleItems.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty_message, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_empty_message,
                    when {
                        !snapshot.signedIn -> "Sign in to view today's schedule"
                        snapshot.habitsTotal == 0 && snapshot.tasksTotal == 0 -> "Nothing scheduled today"
                        else -> "All done for today"
                    }
                )
                rowConfigs.forEach { (rowId, _, _) ->
                    views.setViewVisibility(rowId, View.GONE)
                }
            } else {
                views.setViewVisibility(R.id.widget_empty_message, View.GONE)
                rowConfigs.forEachIndexed { idx, (rowId, badgeId, titleMetaPair) ->
                    val item = visibleItems.getOrNull(idx)
                    if (item == null) {
                        views.setViewVisibility(rowId, View.GONE)
                    } else {
                        views.setViewVisibility(rowId, View.VISIBLE)
                        views.setTextViewText(badgeId, item.statusTag)
                        views.setTextViewText(titleMetaPair.first, item.title)
                        views.setTextViewText(titleMetaPair.second, item.metaLabel)
                        val (bgRes, textColor) = when (item.badgeTone) {
                            WidgetBadgeTone.GREEN -> R.drawable.widget_badge_green to Color.parseColor("#22C55E")
                            WidgetBadgeTone.GOLD -> R.drawable.widget_badge_gold to Color.parseColor("#EAB308")
                            WidgetBadgeTone.MUTED -> R.drawable.widget_badge_muted to Color.parseColor("#D4D4D8")
                        }
                        views.setInt(badgeId, "setBackgroundResource", bgRes)
                        views.setTextColor(badgeId, textColor)
                    }
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
