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
import com.anhvu.loanpay.data.environment.AppEnvironment
import com.anhvu.loanpay.data.environment.EnvironmentProvider
import com.anhvu.loanpay.featurekit.contracts.DebugMenuSection
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backend switch: in-process fake (the default) or json-server on the host
 * machine (scripts/mock-server, reachable as 10.0.2.2:3000 from the emulator).
 */
class EnvironmentSection
    @Inject
    constructor(
        private val environmentProvider: EnvironmentProvider,
    ) : DebugMenuSection {
        override val title: String = "Environment"

        @Composable
        override fun Content() {
            val scope = rememberCoroutineScope()
            val current by environmentProvider.environment.collectAsState()
            AppEnvironment.entries.forEach { environment ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = current == environment,
                                onClick = { scope.launch { environmentProvider.set(environment) } },
                            ).testTag("environment_${environment.name.lowercase()}"),
                ) {
                    RadioButton(selected = current == environment, onClick = null)
                    Text(
                        text =
                            when (environment) {
                                AppEnvironment.FAKE_IN_PROCESS -> "Fake (in-process, default)"
                                AppEnvironment.REMOTE_LOCALHOST -> "json-server (10.0.2.2:3000)"
                            },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
