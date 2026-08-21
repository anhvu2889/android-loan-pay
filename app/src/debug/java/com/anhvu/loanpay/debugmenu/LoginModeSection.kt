package com.anhvu.loanpay.debugmenu

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.anhvu.loanpay.domain.auth.LoginMode
import com.anhvu.loanpay.domain.auth.LoginModeProvider
import com.anhvu.loanpay.featurekit.contracts.DebugMenuSection
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Stub login (fake backend, the default) vs the OAuth + PKCE flow against
 * the mock IdP (needs scripts/mock-server running — the Custom Tab opens
 * its /authorize page).
 */
class LoginModeSection
    @Inject
    constructor(
        private val loginModeProvider: LoginModeProvider,
    ) : DebugMenuSection {
        override val title: String = "Login"

        @Composable
        override fun Content() {
            val scope = rememberCoroutineScope()
            val current by loginModeProvider.mode.collectAsState(initial = LoginMode.STUB)
            LoginMode.entries.forEach { mode ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = current == mode,
                                onClick = { scope.launch { loginModeProvider.set(mode) } },
                            ).testTag("login_mode_${mode.name.lowercase()}"),
                ) {
                    RadioButton(selected = current == mode, onClick = null)
                    Text(
                        text =
                            when (mode) {
                                LoginMode.STUB -> "Stub login (fake backend, default)"
                                LoginMode.OAUTH -> "OAuth login (PKCE via mock IdP)"
                            },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
