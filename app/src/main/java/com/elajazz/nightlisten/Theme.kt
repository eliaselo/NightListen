package com.elajazz.nightlisten

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Every colour of the app is here, so the look can be swapped without touching the player. */
private val Midnight = Color(0xFF0B1020)
private val Raised = Color(0xFF171E33)
private val Gold = Color(0xFFD8B56D)
private val Ivory = Color(0xFFF4F0E6)
private val Muted = Color(0xFFA9ADBD)

@Composable
fun NightListenTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Gold,
        onPrimary = Midnight,
        background = Midnight,
        onBackground = Ivory,
        surface = Midnight,
        onSurface = Ivory,
        surfaceVariant = Raised,
        onSurfaceVariant = Muted,
        secondaryContainer = Raised,
        onSecondaryContainer = Ivory,
        outline = Muted
    ),
    content = content
)
