package com.anhvu.loanpay

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.anhvu.loanpay.data.outbox.OutboxDrainCoordinator
import com.anhvu.loanpay.domain.session.SessionController
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

// KOTLIN: FragmentActivity (not ComponentActivity) because BiometricPrompt is
// fragment-hosted; Compose is unaffected — FragmentActivity IS a
// ComponentActivity.
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    // KOTLIN: @JvmSuppressWildcards because Dagger's Set<FeatureEntry> and
    // Kotlin's variance-decorated Set<? extends FeatureEntry> are different
    // types at the JVM boundary — without it, injection fails to resolve.
    @Inject
    lateinit var entries: Set<@JvmSuppressWildcards FeatureEntry>

    @Inject
    lateinit var debugShell: DebugShell

    @Inject
    lateinit var sessionController: SessionController

    @Inject
    lateinit var deepLinkRouter: DeepLinkRouter

    @Inject
    lateinit var outboxDrainCoordinator: OutboxDrainCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LoanPayTheme {
                AppShell(entries = entries, debugShell = debugShell, deepLinkRouter = deepLinkRouter)
            }
        }
        dispatchDeepLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        dispatchDeepLink(intent)
    }

    private fun dispatchDeepLink(intent: Intent?) {
        val raw = intent?.dataString ?: return
        lifecycleScope.launch { deepLinkRouter.handle(raw) }
    }

    override fun onResume() {
        super.onResume()
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onPause() {
        // FINTECH: FLAG_SECURE while backgrounded — the recents-switcher
        // snapshot is taken as the activity pauses, so setting the flag here
        // (and clearing it on resume) blanks the app card without disabling
        // screenshots during active use. // VS-IOS: iOS redacts CONTENT
        // (scenePhase + privacySensitive) while Android blanks the WINDOW —
        // redaction keeps context visible and needs per-view opt-in; the flag
        // is coarse but cannot miss a view.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        super.onPause()
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { sessionController.appForegrounded() }
        // Foreground is one of the three drain triggers — the user returning
        // is the strongest hint that queued work should try again NOW.
        outboxDrainCoordinator.onForeground()
    }

    override fun onStop() {
        sessionController.appBackgrounded()
        super.onStop()
    }
}
