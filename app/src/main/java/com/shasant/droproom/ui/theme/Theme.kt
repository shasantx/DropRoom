package com.shasant.droproom.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DropRoomColors {
    val ObsidianBg = Color(0xFF000000)
    val SurfaceCard = Color(0xFF0B0C10)
    val SurfaceElevated = Color(0xFF14161E)

    val Hairline = Color(0x1CFFFFFF)
    val HairlineStrong = Color(0x2EFFFFFF)

    // Signature Shutter Amber
    val ShutterAmber = Color(0xFFFFB800)
    val ShutterAmberSoft = Color(0xFFFFD04D)
    val AmberPillBg = Color(0xFF2E2200)
    val AmberPillBorder = Color(0x5CFFB800)

    val GraphitePillBg = Color(0xFF2C2C2E)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF8E8E93)

    val Positive = Color(0xFF30D158)
    val Warning = Color(0xFFFF9F0A)
}

private val DropRoomDarkScheme = darkColorScheme(
    primary = DropRoomColors.ShutterAmber,
    onPrimary = Color(0xFF05060A),
    background = DropRoomColors.ObsidianBg,
    onBackground = DropRoomColors.TextPrimary,
    surface = DropRoomColors.SurfaceCard,
    onSurface = DropRoomColors.TextPrimary,
    surfaceVariant = DropRoomColors.SurfaceElevated,
    onSurfaceVariant = DropRoomColors.TextSecondary,
    outline = DropRoomColors.Hairline
)

@Composable
fun DropRoomTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DropRoomDarkScheme,
        content = content
    )
}
