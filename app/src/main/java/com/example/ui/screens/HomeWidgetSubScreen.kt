package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.ui.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.icons.filled.Timer
import com.example.ui.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.HabitQuestDashboardData
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import com.example.widget.HabitQuestWidgetProvider
import com.example.widget.PinWidgetResult
import com.example.widget.WidgetBadgeTone
import com.example.widget.WidgetSnapshotStore

@Composable
fun HomeWidgetSubScreen(
    data: HabitQuestDashboardData,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var displayPrefs by remember { mutableStateOf(WidgetSnapshotStore.loadDisplayPrefs(context)) }
    var placedCount by remember { mutableIntStateOf(HabitQuestWidgetProvider.installedWidgetCount(context)) }
    var showLauncherGuide by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val supportsDirectPin = remember {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            runCatching { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }.getOrDefault(false)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowMillis = System.currentTimeMillis()
                placedCount = HabitQuestWidgetProvider.installedWidgetCount(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snapshot = remember(data, displayPrefs, nowMillis) {
        WidgetSnapshotStore.buildSnapshot(data, nowMillis)
    }
    val previewItems = remember(snapshot, displayPrefs) {
        snapshot.items
            .filter { displayPrefs.showTasks || it.kind == "HABIT" }
            .take(4)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Home Screen Widget",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Widget Preview Card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = if (placedCount > 0) BrandGreenSoft else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (placedCount > 0) BrandGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = ControlShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = if (placedCount > 0) "$placedCount active on home" else "Not placed yet",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Faithful OLED Widget Preview Surface
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF111216),
                    border = BorderStroke(1.dp, Color(0xFF27272A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Widgets,
                                contentDescription = null,
                                tint = BrandGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Today",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFAFAFA),
                                modifier = Modifier.weight(1f)
                            )
                            if (displayPrefs.showXpBadge) {
                                Surface(
                                    color = GoldSoft,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, GoldAccent)
                                ) {
                                    val badge = if (snapshot.bestStreak > 0) {
                                        "LV ${snapshot.level} · ${snapshot.bestStreak}d"
                                    } else {
                                        "LV ${snapshot.level} · ${snapshot.xp} XP"
                                    }
                                    Text(
                                        text = badge,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GoldAccent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1A1B20))
                                    .border(1.dp, Color(0xFF27272A), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = BrandGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = WidgetSnapshotStore.summaryLine(snapshot, displayPrefs.showTasks),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = Color(0xFFA1A1AA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${snapshot.completionPercent}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = BrandGreen
                            )
                        }

                        LinearProgressIndicator(
                            progress = { (snapshot.completionPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = BrandGreen,
                            trackColor = Color(0xFF242429),
                            strokeCap = StrokeCap.Round
                        )

                        if (previewItems.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF1A1B20),
                                border = BorderStroke(1.dp, Color(0xFF27272A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (snapshot.habitsTotal == 0 && snapshot.tasksTotal == 0) {
                                        "Nothing scheduled today"
                                    } else {
                                        "All done for today"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFAFAFA),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else {
                            previewItems.forEach { item ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF1A1B20),
                                    border = BorderStroke(1.dp, Color(0xFF27272A)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val (bg, fg) = when (item.badgeTone) {
                                            WidgetBadgeTone.GREEN -> Color(0xFF132A1B) to BrandGreen
                                            WidgetBadgeTone.GOLD -> Color(0xFF28210B) to GoldAccent
                                            WidgetBadgeTone.MUTED -> Color(0xFF232329) to Color(0xFFD4D4D8)
                                        }
                                        Surface(
                                            color = bg,
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, fg.copy(alpha = 0.65f))
                                        ) {
                                            Text(
                                                text = item.statusTag,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = fg,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFAFAFA),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = item.metaLabel,
                                            fontSize = 10.sp,
                                            color = Color(0xFFA1A1AA),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pin / Add Widget CTA
            val pinInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    WidgetSnapshotStore.saveFromDashboard(context, data)
                    when (HabitQuestWidgetProvider.requestPinWidget(context)) {
                        PinWidgetResult.REQUESTED -> {
                            onShowMessage("Confirm on your home screen to place the widget.")
                        }
                        PinWidgetResult.UNSUPPORTED_LAUNCHER -> {
                            showLauncherGuide = true
                            onShowMessage("Long-press your home screen -> Widgets -> HabitQuest Today.")
                        }
                    }
                },
                interactionSource = pinInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(pinInteraction)
                    .testTag("pin_home_widget_button")
            ) {
                Icon(Icons.Default.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (supportsDirectPin) "Add Widget to Home Screen" else "How to Place Widget",
                    fontWeight = FontWeight.Bold
                )
            }

            if (placedCount > 0) {
                OutlinedButton(
                    onClick = {
                        WidgetSnapshotStore.saveFromDashboard(context, data)
                        placedCount = HabitQuestWidgetProvider.installedWidgetCount(context)
                        onShowMessage("Home screen widget refreshed!")
                    },
                    shape = ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync Widget Now", fontWeight = FontWeight.SemiBold)
                }
            }

            // Display Preferences
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Widget Display", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Show Level & Streak",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = displayPrefs.showXpBadge,
                            onCheckedChange = { checked ->
                                displayPrefs = displayPrefs.copy(showXpBadge = checked)
                                WidgetSnapshotStore.updateDisplayPrefs(context, checked, displayPrefs.showTasks)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Show Tasks",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = displayPrefs.showTasks,
                            onCheckedChange = { checked ->
                                displayPrefs = displayPrefs.copy(showTasks = checked)
                                WidgetSnapshotStore.updateDisplayPrefs(context, displayPrefs.showXpBadge, checked)
                            }
                        )
                    }
                }
            }

            if (showLauncherGuide || !supportsDirectPin) {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = BrandGreen, modifier = Modifier.size(18.dp))
                            Text("How to Add", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "Long-press your home screen, open Widgets, and drag HabitQuest Today onto your screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
