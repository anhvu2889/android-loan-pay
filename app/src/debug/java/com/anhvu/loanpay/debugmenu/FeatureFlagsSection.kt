package com.anhvu.loanpay.debugmenu

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.anhvu.loanpay.domain.flags.FeatureFlag
import com.anhvu.loanpay.domain.flags.FeatureFlagProvider
import com.anhvu.loanpay.featurekit.contracts.DebugMenuSection
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Live flag toggles, including the payments kill switch. */
class FeatureFlagsSection
    @Inject
    constructor(
        private val flagProvider: FeatureFlagProvider,
    ) : DebugMenuSection {
        override val title: String = "Feature flags"

        @Composable
        override fun Content() {
            val scope = rememberCoroutineScope()
            FeatureFlag.entries.forEach { flag ->
                val enabled by flagProvider.isEnabled(flag).collectAsState(initial = flag.defaultValue)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = flag.key, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${flag.owner} — ${flag.purpose}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { checked ->
                            scope.launch { flagProvider.setEnabled(flag, checked) }
                        },
                        modifier = Modifier.testTag("flag_switch_${flag.key}"),
                    )
                }
            }
        }
    }
