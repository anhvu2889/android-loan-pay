package com.anhvu.loanpay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.anhvu.loanpay.feature.loans.LoanListRoute
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry

/**
 * ARCH: the entire app-level UI wiring. The NavHost's content is the sum of
 * FeatureEntry registrations — this file changes when a NEW KIND of shell
 * concern appears, never when a feature adds a screen.
 */
@Composable
fun AppShell(
    entries: Set<FeatureEntry>,
    debugShell: DebugShell,
) {
    val navController = rememberNavController()
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = LoanListRoute,
            ) {
                entries.forEach { entry ->
                    entry.registerRoutes(this, navController)
                }
                debugShell.registerRoutes(this, navController)
            }
            if (debugShell.isAvailable) {
                SmallFloatingActionButton(
                    onClick = { debugShell.open(navController) },
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .testTag("debug_fab"),
                ) {
                    Icon(Icons.Filled.BugReport, contentDescription = "Debug menu")
                }
            }
        }
    }
}
