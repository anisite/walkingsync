package com.kadenzo.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Fonds en gris neutres (sans teinte) ; le vert reste réservé aux accents.
val Bg = Color(0xFF0F0F11)
val Card = Color(0xFF1A1A1D)
val Card2 = Color(0xFF28282C)
val Ink = Color(0xFFF4F4F5)
val Muted = Color(0xFF9B9BA3)
val Accent = Color(0xFF4ADE80)
val AccentDim = Color(0xFF1F2F25)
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
