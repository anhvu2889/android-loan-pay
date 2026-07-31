package com.anhvu.loanpay.featurekit.contracts

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/**
 * ARCH: the single public doorway of a feature module. The app module
 * collects FeatureEntry implementations (via Hilt set-multibinding) and asks
 * each to register itself — the composition root never imports a feature's
 * internal screens, and adding a feature touches the app module zero times.
 * // VS-IOS: the same shape as the iOS twin's FeatureEntry protocol wired in
 * the App struct; Hilt's multibinding replaces the hand-maintained array.
 */
interface FeatureEntry {
    /** Stable identifier, also the deep-link prefix key ("loans", "payment"). */
    val featureId: String

    /** Register this feature's routes on the app-level NavHost. */
    fun registerRoutes(
        builder: NavGraphBuilder,
        navController: NavHostController,
    )

    /** Optional contribution to the DEBUG-only debug menu. */
    val debugMenuSection: DebugMenuSection? get() = null

    /** Optional deep-link handler; its prefix is registered with the dispatcher. */
    val deepLinkHandler: DeepLinkHandler? get() = null
}
