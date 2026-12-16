package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.R

class HabitQuestWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        HabitQuestWidgetFactory(applicationContext)
}

private class HabitQuestWidgetFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var entries: List<WidgetListEntry> = emptyList()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val nowMs = System.currentTimeMillis()
        val snapshot = WidgetSnapshotStore.loadFreshSnapshot(context, nowMs)
        val prefs = WidgetSnapshotStore.loadDisplayPrefs(context)
        entries = WidgetSnapshotStore.sectionedEntries(snapshot, prefs.showTasks)
    }

    override fun onDestroy() {
        entries = emptyList()
    }

    override fun getCount(): Int = entries.size

    override fun getViewAt(position: Int): RemoteViews? {
        val entry = entries.getOrNull(position) ?: return null
        return when (entry) {
            is WidgetListEntry.SectionHeader -> {
                RemoteViews(context.packageName, R.layout.widget_list_section_header).apply {
                    setTextViewText(R.id.widget_section_title, entry.title)
                    setTextViewText(R.id.widget_section_count, entry.countLabel)
                }
            }
            is WidgetListEntry.ItemCard -> bindItemCard(entry.item)
        }
    }

    private fun bindItemCard(item: WidgetItemSummary): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list_item_card)

        // Card border matches TodayScreen phase: green for LIVE, gold for CONFIRM, muted otherwise
        val cardBg = when (item.badgeTone) {
            WidgetBadgeTone.GREEN -> R.drawable.widget_item_live_bg
            WidgetBadgeTone.GOLD -> R.drawable.widget_item_confirm_bg
            WidgetBadgeTone.MUTED -> R.drawable.widget_item_bg
        }
        views.setInt(R.id.widget_card_container, "setBackgroundResource", cardBg)

        // Status pill matches TodayScreen ("LIVE · STUDY", "LIVE · TASK", "CONFIRM", "NEXT · STUDY", "OPEN")
        views.setTextViewText(R.id.widget_card_badge, WidgetSnapshotStore.displayStatusBadge(item))
        val (badgeBg, badgeTextColor) = when (item.badgeTone) {
            WidgetBadgeTone.GREEN -> R.drawable.widget_badge_green to Color.parseColor("#22C55E")
            WidgetBadgeTone.GOLD -> R.drawable.widget_badge_gold to Color.parseColor("#EAB308")
            WidgetBadgeTone.MUTED -> R.drawable.widget_badge_muted to Color.parseColor("#D4D4D8")
        }
        views.setInt(R.id.widget_card_badge, "setBackgroundResource", badgeBg)
        views.setTextColor(R.id.widget_card_badge, badgeTextColor)

        // Right tag: streak ("3d") for habits or priority ("HIGH"/"MEDIUM"/"LOW") for tasks
        if (item.rightTag.isNotBlank()) {
            views.setViewVisibility(R.id.widget_card_right_tag, View.VISIBLE)
            views.setTextViewText(R.id.widget_card_right_tag, item.rightTag)
            val rightColor = when (item.rightTagTone) {
                "RED" -> Color.parseColor("#EF4444")
                "GOLD" -> Color.parseColor("#EAB308")
                else -> Color.parseColor("#A1A1AA")
            }
            views.setTextColor(R.id.widget_card_right_tag, rightColor)
        } else {
            views.setViewVisibility(R.id.widget_card_right_tag, View.GONE)
        }

        // Title & Schedule window on separate lines so neither gets squished
        views.setTextViewText(R.id.widget_card_title, item.title)
        val windowLine = WidgetSnapshotStore.displayWindowLine(item)
        if (windowLine.isNotBlank()) {
            views.setViewVisibility(R.id.widget_card_window, View.VISIBLE)
            views.setTextViewText(R.id.widget_card_window, windowLine)
        } else {
            views.setViewVisibility(R.id.widget_card_window, View.GONE)
        }

        // Bottom status & progress bar (identical structure to TodayScreen's ActiveHabitSpotlightCard / ActiveTaskSpotlightCard)
        when {
            item.progressPercent >= 0 -> {
                views.setViewVisibility(R.id.widget_card_status_row, View.VISIBLE)
                views.setViewVisibility(R.id.widget_card_pct, View.VISIBLE)
                views.setViewVisibility(R.id.widget_card_progress, View.VISIBLE)
                views.setTextViewText(R.id.widget_card_pct, "${item.progressPercent}%")
                views.setTextViewText(R.id.widget_card_meta, item.metaLabel)
                views.setTextColor(R.id.widget_card_meta, Color.parseColor("#FAFAFA"))
                views.setInt(R.id.widget_card_meta, "setGravity", Gravity.END)
                views.setProgressBar(R.id.widget_card_progress, 100, item.progressPercent, false)
            }
            item.anytime -> {
                // Anytime habits already show "Anytime · Schedule" above, matching TodayAnytimeHabitCard
                views.setViewVisibility(R.id.widget_card_status_row, View.GONE)
                views.setViewVisibility(R.id.widget_card_progress, View.GONE)
            }
            else -> {
                views.setViewVisibility(R.id.widget_card_status_row, View.VISIBLE)
                views.setViewVisibility(R.id.widget_card_pct, View.GONE)
                views.setViewVisibility(R.id.widget_card_progress, View.GONE)
                views.setTextViewText(R.id.widget_card_meta, item.metaLabel)
                val metaColor = when (item.badgeTone) {
                    WidgetBadgeTone.GOLD -> Color.parseColor("#EAB308")
                    else -> Color.parseColor("#22C55E")
                }
                views.setTextColor(R.id.widget_card_meta, metaColor)
                views.setInt(R.id.widget_card_meta, "setGravity", Gravity.START)
            }
        }

        // Tap card -> open Today in HabitQuest; tap Done button -> mark done in background
        val openFillIn = Intent().apply {
            putExtra(HabitQuestWidgetProvider.EXTRA_WIDGET_OP, HabitQuestWidgetProvider.OP_OPEN_TODAY)
        }
        views.setOnClickFillInIntent(R.id.widget_card_container, openFillIn)

        if (WidgetSnapshotStore.canQuickComplete(item)) {
            views.setViewVisibility(R.id.widget_card_done_button, View.VISIBLE)
            val isConfirm = item.badgeTone == WidgetBadgeTone.GOLD
            views.setInt(
                R.id.widget_card_done_button,
                "setBackgroundResource",
                if (isConfirm) R.drawable.widget_done_btn_gold_bg else R.drawable.widget_done_btn_bg
            )
            views.setImageViewResource(
                R.id.widget_card_done_button,
                if (isConfirm) R.drawable.ic_widget_check_gold else R.drawable.ic_widget_check
            )
            val completeFillIn = Intent().apply {
                putExtra(HabitQuestWidgetProvider.EXTRA_WIDGET_OP, HabitQuestWidgetProvider.OP_COMPLETE_ITEM)
                putExtra(HabitQuestWidgetProvider.EXTRA_ITEM_ID, item.id)
                putExtra(HabitQuestWidgetProvider.EXTRA_ITEM_KIND, item.kind)
            }
            views.setOnClickFillInIntent(R.id.widget_card_done_button, completeFillIn)
        } else {
            views.setViewVisibility(R.id.widget_card_done_button, View.GONE)
        }

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 2

    override fun getItemId(position: Int): Long {
        val entry = entries.getOrNull(position) ?: return position.toLong()
        val key = when (entry) {
            is WidgetListEntry.SectionHeader -> "hdr_${entry.title}"
            is WidgetListEntry.ItemCard -> "${entry.item.kind}_${entry.item.id}"
        }
        return key.hashCode().toLong()
    }

    override fun hasStableIds(): Boolean = true
}
