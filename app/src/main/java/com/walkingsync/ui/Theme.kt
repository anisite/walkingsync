package com.walkingsync.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0E1512)
val Card = Color(0xFF17231D)
val Card2 = Color(0xFF22332A)
val Ink = Color(0xFFF2F5F3)
val Muted = Color(0xFF93A39A)
val Accent = Color(0xFF4ADE80)
val AccentDim = Color(0xFF1E3A2A)
val Heart = Color(0xFFFF6B5E)
val StravaOrange = Color(0xFFFC4C02)

@Composable
fun WsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = Bg,
            background = Bg, onBackground = Ink,
            surface = Card, onSurface = Ink,
            surfaceVariant = Card2, onSurfaceVariant = Muted,
        ),
        content = content,
    )
}
