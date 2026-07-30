package com.anhvu.loanpay

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/**
 * ARCH: the debug menu's seam into the app shell. The REAL implementation
 * lives in the `debug` source set; the `release` source set binds a no-op.
 * The release APK does not merely hide the debug menu — it does not contain
 * it. "Debug tooling never ships" is enforced by compilation, not by an if.
 */
interface DebugShell {
    val isAvailable: Boolean

    fun registerRoutes(
        builder: NavGraphBuilder,
        navController: NavHostController,
    )

    fun open(navController: NavHostController)
}
