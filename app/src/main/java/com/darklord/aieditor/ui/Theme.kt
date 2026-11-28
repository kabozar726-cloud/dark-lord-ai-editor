package com.darklord.aieditor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DarkBg = Color(0xFF0B1220)
val CardBg = Color(0xFF111827)
val DarkRed = Color(0xFFEF4444)
val DarkGreen = Color(0xFF22C55E)
val LightText = Color(0xFFF5F5F5)
val MutedText = Color(0xFF9AA3B2)

@Composable
fun DarkLordTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = DarkRed,
            secondary = DarkGreen,
            background = DarkBg,
            surface = CardBg,
            onBackground = LightText,
            onSurface = LightText
        ),
        content = content
    )
}
