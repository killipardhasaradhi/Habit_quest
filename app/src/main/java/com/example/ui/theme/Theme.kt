package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val HabitQuestLightScheme = lightColorScheme(
    primary = BrandGreenDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCFCE7),
    onPrimaryContainer = Color(0xFF052E16),
    secondary = GoldLightText,
    onSecondary = Color.White,
    secondaryContainer = GoldLightContainer,
    onSecondaryContainer = GoldLightText,
    tertiary = BrandGreenDark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCFCE7),
    onTertiaryContainer = Color(0xFF052E16),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = RedAlert,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val HabitQuestDarkScheme = darkColorScheme(
    primary = BrandGreen,
    onPrimary = Color(0xFF052E16),
    primaryContainer = BrandGreenSoft,
    onPrimaryContainer = BrandGreen,
    secondary = GoldAccent,
    onSecondary = Color(0xFF271C02),
    secondaryContainer = GoldSoft,
    onSecondaryContainer = GoldAccent,
    tertiary = BrandGreen,
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = BrandGreenSoft,
    onTertiaryContainer = BrandGreen,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = RedAlert,
    onError = Color.White,
    errorContainer = RedSoft,
    onErrorContainer = Color(0xFFFCA5A5)
)

// Unified Swiss-Grid Radius System: 12.dp for buttons/inputs/chips, 16.dp for all cards
val CardRadius = 16.dp
val ControlRadius = 12.dp
val CardShape = RoundedCornerShape(CardRadius)
val ControlShape = RoundedCornerShape(ControlRadius)

val HabitQuestShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = ControlShape,
    medium = CardShape,
    large = CardShape,
    extraLarge = CardShape
)

@Composable
fun HabitQuestTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    textScaleFactor: Float = 1f,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> HabitQuestDarkScheme
        else -> HabitQuestLightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildAppTypography(textScaleFactor),
        shapes = HabitQuestShapes,
        content = content
    )
}
