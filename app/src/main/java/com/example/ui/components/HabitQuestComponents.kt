package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.filled.Bolt
import com.example.ui.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.filled.MonetizationOn
import com.example.ui.icons.filled.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.BatteryOptimizationHelper
import com.example.core.ImageUtils
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.engines.Engine2TrackingRepository
import com.example.ui.CelebrationEvent
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun parseSafeColor(hex: String, fallback: Color = BrandGreen): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

fun categoryAccentColor(category: String): Color = BrandGreen

fun firstNameOnly(displayName: String): String {
    return displayName.trim()
        .split(Regex("\\s+"))
        .firstOrNull { it.isNotBlank() }
        ?: "Friend"
}

private val ACRONYM_TOKENS = setOf(
    "VIT", "AP", "IIT", "NIT", "IIIT", "BITS", "SRM", "MIT", "UCLA", "NYU",
    "RV", "BMS", "PSG", "AIIMS", "IIM", "DTU", "NSUT", "JNU", "DU", "BHU",
    "AMU", "KL", "LPU", "UPES", "COEP", "VJTI", "CSE", "ECE", "EEE", "MECH",
    "IT", "AI", "ML", "CS", "US", "UK"
)

private val CONNECTOR_TOKENS = setOf("of", "and", "for", "in", "at", "the", "on")

/**
 * Formats user-entered or stored university/college names into crisp Title/Acronym case,
 * e.g. "vit ap university" -> "VIT-AP University", "iit madras" -> "IIT Madras".
 */
fun formatUniversityName(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    val words = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
    val out = mutableListOf<String>()
    var i = 0
    while (i < words.size) {
        val w = words[i]
        if (i + 1 < words.size) {
            val a = w.uppercase(Locale.US)
            val b = words[i + 1].uppercase(Locale.US)
            if ((a == "VIT" && (b == "AP" || b == "B")) ||
                (a == "IIIT" && (b == "H" || b == "B" || b == "D")) ||
                (a == "BITS" && b.length == 1)
            ) {
                out.add("$a-$b")
                i += 2
                continue
            }
        }
        val parts = w.split("-")
        val formattedParts = parts.mapIndexed { partIdx, part ->
            val upper = part.uppercase(Locale.US)
            val lower = part.lowercase(Locale.US)
            when {
                upper in ACRONYM_TOKENS -> upper
                partIdx == 0 && i > 0 && lower in CONNECTOR_TOKENS -> lower
                else -> lower.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        }
        out.add(formattedParts.joinToString("-"))
        i++
    }
    return out.joinToString(" ")
}

fun formatShortDate(millis: Long): String {
    return SimpleDateFormat("EEE, MMM d", Locale.US).format(Date(millis))
}

fun greetingPrefix(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
fun UserAvatar(
    photoBase64: String?,
    avatarColorHex: String,
    displayName: String,
    size: Dp = 44.dp,
    showCameraBadge: Boolean = false,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    modifier: Modifier = Modifier
) {
    val decodedBitmap = remember(photoBase64) { ImageUtils.decodeAvatarBase64(photoBase64) }
    val baseColor = remember(avatarColorHex) { parseSafeColor(avatarColorHex) }
    val initials = remember(displayName) {
        val parts = displayName.trim().split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.isNotEmpty() -> parts[0].take(2).uppercase()
            else -> "HQ"
        }
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(baseColor.copy(alpha = 0.22f))
                .border(1.5.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = "$displayName profile photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials,
                    style = if (size >= 56.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        if (showCameraBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.34f).coerceAtLeast(20.dp))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "Change profile photo",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size((size * 0.19f).coerceAtLeast(11.dp))
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                shape = ControlShape
            ) {
                Text(
                    text = actionLabel,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun StatBadgeChip(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = ControlShape
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String = "",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = CardShape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(ControlShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (message.isNotBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    shape = ControlShape,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun SegmentedPillTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { index, title ->
                val selected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val bgColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                    animationSpec = tween(150),
                    label = "tabBg"
                )
                val textColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(150),
                    label = "tabText"
                )
                Surface(
                    onClick = { onSelect(index) },
                    interactionSource = interactionSource,
                    shape = ControlShape,
                    color = bgColor,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .pressScale(interactionSource)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HeroProgressBanner(
    displayName: String,
    photoBase64: String = "",
    avatarColorHex: String = "#22C55E",
    level: Long,
    xp: Long,
    nextLevelXp: Long,
    currentLevelXpFloor: Long,
    coins: Long,
    todayEarnedXp: Long,
    dailyXpCap: Long,
    todayHabitPercent: Int,
    completedToday: Int = 0,
    totalToday: Int = 0
) {
    val span = (nextLevelXp - currentLevelXpFloor).coerceAtLeast(1L)
    val rawLevelProgress = ((xp - currentLevelXpFloor).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    val animatedLevelProgress by animateFloatAsState(
        targetValue = rawLevelProgress,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "xpBarAnim"
    )
    val animatedRingFraction by animateFloatAsState(
        targetValue = (todayHabitPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "ringProgressAnim"
    )
    val animatedPercentText by animateIntAsState(
        targetValue = todayHabitPercent.coerceIn(0, 100),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "ringPercentAnim"
    )
    val animatedXp by animateIntAsState(
        targetValue = xp.toInt(),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "xpRollAnim"
    )
    val animatedCoins by animateIntAsState(
        targetValue = coins.toInt(),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "coinsRollAnim"
    )

    val firstName = remember(displayName) { firstNameOnly(displayName) }
    val primaryGlow = MaterialTheme.colorScheme.primary
    val goldGlow = MaterialTheme.colorScheme.secondary

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryGlow.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.92f, size.height * 0.16f),
                            radius = size.width * 0.52f
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.16f),
                        radius = size.width * 0.52f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(goldGlow.copy(alpha = 0.08f), Color.Transparent),
                            center = Offset(size.width * 0.10f, size.height * 0.88f),
                            radius = size.width * 0.45f
                        ),
                        center = Offset(size.width * 0.10f, size.height * 0.88f),
                        radius = size.width * 0.45f
                    )
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = formatShortDate(System.currentTimeMillis()).uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "${greetingPrefix()}, $firstName",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (totalToday > 0) {
                        Text(
                            text = "$completedToday/$totalToday completed",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                val primaryColor = MaterialTheme.colorScheme.primary
                val highlightColor = Color(0xFF4ADE80)
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Box(
                    modifier = Modifier.size(60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 6.dp.toPx()
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        if (animatedRingFraction > 0f) {
                            drawArc(
                                brush = Brush.linearGradient(listOf(primaryColor, highlightColor)),
                                startAngle = -90f,
                                sweepAngle = 360f * animatedRingFraction,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Text(
                        text = "$animatedPercentText%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatBlock(
                    icon = Icons.Default.Stars,
                    iconTint = MaterialTheme.colorScheme.primary,
                    text = "LV $level",
                    textColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_level_badge")
                )
                HeroStatBlock(
                    icon = Icons.Default.Bolt,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    text = "$animatedXp XP",
                    textColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_xp_badge")
                )
                HeroStatBlock(
                    icon = Icons.Default.MonetizationOn,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    text = "$animatedCoins",
                    textColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_coins_badge")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$animatedXp / $nextLevelXp XP",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "+$todayEarnedXp / $dailyXpCap",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedLevelProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun HeroStatBlock(
    icon: ImageVector,
    iconTint: Color,
    text: String,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = iconTint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WeekStripCalendar(
    checkIns: List<HabitCheckIn>,
    selectedDateKey: String,
    todayKey: String = Engine2TrackingRepository.todayDateKey(),
    onSelectDateKey: (String) -> Unit
) {
    val dayKeys = remember(todayKey) {
        Engine2TrackingRepository.currentWeekSundayToSaturday(todayKey)
    }
    val completedDates = remember(checkIns) {
        checkIns.filter {
            it.status == CheckInStatus.COMPLETED.name || it.status == CheckInStatus.REST_DAY.name
        }.map { it.dateKey }.toSet()
    }

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            dayKeys.forEach { (dateKey, dayLabel, dayNum) ->
                val isSelected = dateKey == selectedDateKey
                val isToday = dateKey == todayKey
                val hasActivity = completedDates.contains(dateKey)
                val badgeBg by animateColorAsState(
                    targetValue = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        isToday -> MaterialTheme.colorScheme.surfaceVariant
                        else -> Color.Transparent
                    },
                    animationSpec = tween(150),
                    label = "weekSquareBg"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(ControlShape)
                        .bounceClick(pressedScale = 0.97f) { onSelectDateKey(dateKey) }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(ControlShape)
                            .background(badgeBg)
                            .then(
                                if (isToday && !isSelected) {
                                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), ControlShape)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dayNum,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                isToday -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasActivity) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun CelebrationBurstOverlay(
    event: CelebrationEvent?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(event?.id) {
        if (event != null) {
            delay(2100L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = event != null,
        enter = slideInVertically(initialOffsetY = { -it / 2 }) + fadeIn(tween(150)),
        exit = slideOutVertically(targetOffsetY = { -it / 2 }) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        if (event != null) {
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(CardShape)
                    .bounceClick(pressedScale = 0.97f) { onDismiss() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(ControlShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), ControlShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = event.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (event.xpDelta > 0L) {
                        StatBadgeChip(
                            icon = Icons.Default.Bolt,
                            label = "+${event.xpDelta} XP",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BatteryOptimizationBannerCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isUnrestricted by remember {
        mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isUnrestricted = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isUnrestricted) MaterialTheme.colorScheme.outline else GoldAccent.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("battery_optimization_card")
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
                    .size(40.dp)
                    .clip(ControlShape)
                    .background(if (isUnrestricted) BrandGreenSoft else GoldSoft)
                    .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = if (isUnrestricted) BrandGreen else GoldAccent,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Background Battery",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isUnrestricted) {
                        "Unrestricted · Alerts & widget updates stay on time"
                    } else {
                        "Battery saver may delay alarms & widget updates"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isUnrestricted) {
                Surface(
                    shape = ControlShape,
                    color = BrandGreenSoft,
                    contentColor = BrandGreen,
                    border = BorderStroke(1.dp, BrandGreen.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "Allowed",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            } else {
                val interaction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = { BatteryOptimizationHelper.openBatteryOptimizationSettings(context) },
                    interactionSource = interaction,
                    shape = ControlShape,
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = GoldSoft,
                        contentColor = GoldAccent
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .pressScale(interaction)
                        .testTag("open_battery_settings_button")
                ) {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
