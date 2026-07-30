package com.anhvu.loanpay.featurekit.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme =
    darkColorScheme(
        primary = Emerald80,
        secondary = Teal80,
        tertiary = Sand80,
    )

private val LightColorScheme =
    lightColorScheme(
        primary = Emerald40,
        secondary = Teal40,
        tertiary = Sand40,
    )

/**
 * WHY: dynamic (wallpaper-derived) color is deliberately OFF for this app.
 * Status colors carry meaning in a loan book (overdue red is a warning, not
 * a vibe), and a user's wallpaper must never be able to repaint them.
 * // VS-IOS: the iOS twin makes the same call by defining a fixed asset
 * catalog palette rather than deriving tints.
 */
@Composable
fun LoanPayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = LoanPayTypography,
        content = content,
    )
}
