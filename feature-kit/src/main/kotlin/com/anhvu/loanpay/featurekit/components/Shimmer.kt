package com.anhvu.loanpay.featurekit.components

import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext

/**
 * True when the user has disabled animations system-wide (animator duration
 * scale 0). Every decorative animation in the app checks this — motion is a
 * preference, not a given.
 * // VS-IOS: the counterpart of UIAccessibility.isReduceMotionEnabled; Android
 * expresses it through the animator scale rather than a dedicated flag.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

/**
 * Shimmer placeholder block for loading skeletons. Pulses alpha over the
 * surface-variant color; renders STATIC at half alpha under reduced motion.
 */
@Composable
fun ShimmerBlock(modifier: Modifier = Modifier) {
    val reducedMotion = rememberReducedMotion()
    val alpha =
        if (reducedMotion) {
            STATIC_ALPHA
        } else {
            val transition = rememberInfiniteTransition(label = "shimmer")
            val animated by transition.animateFloat(
                initialValue = 0.3f,
                targetValue = 0.9f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 700),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "shimmerAlpha",
            )
            animated
        }
    Box(
        modifier =
            modifier
                .alpha(alpha)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                ),
    )
}

private const val STATIC_ALPHA = 0.5f
