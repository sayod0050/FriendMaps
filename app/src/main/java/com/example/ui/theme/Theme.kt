package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FriendMapDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1D3461),
    onPrimaryContainer = ElectricBlueBright,
    secondary = VioletGlow,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2B1F54),
    onSecondaryContainer = Color(0xFFD8B4FE),
    tertiary = CyanSignal,
    onTertiary = NavyDeep,
    tertiaryContainer = Color(0xFF103848),
    onTertiaryContainer = Color(0xFF67E8F9),
    background = NavyDeep,
    onBackground = TextPrimary,
    surface = NavyBase,
    onSurface = TextPrimary,
    surfaceVariant = NavySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = NavyDeep,
    surfaceContainerLow = NavyBase,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavyElevated,
    surfaceContainerHighest = Color(0xFF1E2D4D),
    outline = NavyBorder,
    outlineVariant = Color(0xFF1B2742),
    error = RoseAlert,
    onError = Color.White
)

val FriendMapShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun FriendMapTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FriendMapDarkColorScheme,
        typography = FriendMapTypography,
        shapes = FriendMapShapes,
        content = content
    )
}
