package com.anhvu.loanpay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.anhvu.loanpay.domain.session.SessionState
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import com.anhvu.loanpay.featurekit.contracts.HomeRoute
import com.anhvu.loanpay.featurekit.contracts.LoginRoute

/**
 * ARCH: the entire app-level UI wiring. The NavHost's content is the sum of
 * FeatureEntry registrations — this file changes when a NEW KIND of shell
 * concern appears (like the auth gate or the root warning), never when a
 * feature adds a screen.
 */
@Composable
fun AppShell(
    entries: Set<FeatureEntry>,
    debugShell: DebugShell,
    deepLinkRouter: DeepLinkRouter,
) {
    val navController = rememberNavController()
    val sessionViewModel: AppSessionViewModel = hiltViewModel()
    val session by sessionViewModel.sessionState.collectAsStateWithLifecycle()
    val rootWarningVisible by sessionViewModel.rootWarningVisible.collectAsStateWithLifecycle()

    // Deep links that may navigate NOW (public, or auth already active).
    // WHY: base first, destination second — the declared base route sits
    // under the leaf, so back from a deep-linked detail lands somewhere sane
    // instead of exiting the app. Outside an active session the base is NOT
    // built (it would put the loan list under a public screen without auth);
    // the leaf floats over the login gate and back returns there.
    LaunchedEffect(Unit) {
        deepLinkRouter.intents.collect { intent ->
            if (session == SessionState.ACTIVE) {
                navController.navigate(intent.baseRoute) { launchSingleTop = true }
            }
            navController.navigate(intent.route)
        }
    }

    // WHY: auth is a NAVIGATION concern, driven by session state. Losing the
    // session (logout, inactivity timeout) yanks the whole stack down to the
    // login gate; becoming ACTIVE resumes the pending destination — consumed
    // exactly once — or lands home.
    LaunchedEffect(session) {
        when (session) {
            SessionState.LOGGED_OUT, SessionState.LOCKED -> {
                navController.navigate(LoginRoute) {
                    popUpTo(HomeRoute) { inclusive = true }
                    launchSingleTop = true
                }
            }
            SessionState.ACTIVE -> {
                val destination = sessionViewModel.consumePendingDestination() ?: HomeRoute
                navController.navigate(destination) {
                    popUpTo(LoginRoute) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (rootWarningVisible) {
                RootWarningBanner(onDismiss = sessionViewModel::dismissRootWarning)
            }
            AppNavHost(navController = navController, entries = entries, debugShell = debugShell)
        }
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    entries: Set<FeatureEntry>,
    debugShell: DebugShell,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = LoginRoute,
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

/**
 * FINTECH: the soft warning for a likely-rooted device — dismissible,
 * informational, never a block (see RootDetector for the reasoning).
 */
@Composable
private fun RootWarningBanner(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("root_warning"),
    ) {
        Text(
            text = "This device looks modified (rooted). Your data protections may be weaker.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss, modifier = Modifier.testTag("root_warning_dismiss")) {
            Text("Dismiss")
        }
    }
}
