package com.anhvu.loanpay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    // KOTLIN: @JvmSuppressWildcards because Dagger's Set<FeatureEntry> and
    // Kotlin's variance-decorated Set<? extends FeatureEntry> are different
    // types at the JVM boundary — without it, injection fails to resolve.
    @Inject
    lateinit var entries: Set<@JvmSuppressWildcards FeatureEntry>

    @Inject
    lateinit var debugShell: DebugShell

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LoanPayTheme {
                AppShell(entries = entries, debugShell = debugShell)
            }
        }
    }
}
