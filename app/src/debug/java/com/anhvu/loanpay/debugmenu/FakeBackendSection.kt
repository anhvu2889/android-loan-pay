package com.anhvu.loanpay.debugmenu

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.data.fake.FailureMode
import com.anhvu.loanpay.data.fake.FakeBackendConfig
import com.anhvu.loanpay.data.fake.FakeEndpoint
import com.anhvu.loanpay.data.fake.TransportFailure
import com.anhvu.loanpay.featurekit.contracts.DebugMenuSection
import javax.inject.Inject

/**
 * Per-endpoint failure knobs over the in-process fake backend. Incidents are
 * partial in real life; the knobs are per endpoint for exactly that reason.
 */
class FakeBackendSection
    @Inject
    constructor(
        private val config: FakeBackendConfig,
    ) : DebugMenuSection {
        override val title: String = "Fake backend"

        @Composable
        override fun Content() {
            val modes by config.modes.collectAsState()
            FakeEndpoint.entries.forEach { endpoint ->
                EndpointRow(
                    endpoint = endpoint,
                    current = modes[endpoint] ?: FailureMode.None,
                    onSelect = { config.setMode(endpoint, it) },
                )
            }
        }
    }

@Composable
private fun EndpointRow(
    endpoint: FakeEndpoint,
    current: FailureMode,
    onSelect: (FailureMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = endpoint.name.lowercase(),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        TextButton(onClick = { open = true }) {
            Text(current.label())
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            failureOptions.forEach { (label, mode) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        onSelect(mode)
                    },
                )
            }
        }
    }
}

private fun FailureMode.label(): String =
    when (this) {
        FailureMode.None -> "ok"
        is FailureMode.Fail -> failure.name.lowercase()
        is FailureMode.Flaky -> "flaky ${(failureRate * 100).toInt()}%"
        is FailureMode.Slow -> "slow ${extraMillis / 1000}s"
    }

private val failureOptions: List<Pair<String, FailureMode>> =
    listOf(
        "ok" to FailureMode.None,
        "offline" to FailureMode.Fail(TransportFailure.OFFLINE),
        "timeout" to FailureMode.Fail(TransportFailure.TIMEOUT),
        "500" to FailureMode.Fail(TransportFailure.SERVER_ERROR),
        "401" to FailureMode.Fail(TransportFailure.UNAUTHORIZED),
        "404" to FailureMode.Fail(TransportFailure.NOT_FOUND),
        "malformed" to FailureMode.Fail(TransportFailure.MALFORMED),
        "flaky 50%" to FailureMode.Flaky(failureRate = 0.5),
        "slow 5s" to FailureMode.Slow(extraMillis = 5_000),
    )
