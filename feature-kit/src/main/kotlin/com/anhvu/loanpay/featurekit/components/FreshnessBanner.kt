package com.anhvu.loanpay.featurekit.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme
import com.anhvu.loanpay.featurekit.theme.WarningAmber

@Composable
fun FreshnessBanner(
    freshness: Freshness,
    modifier: Modifier = Modifier,
) {
    if (freshness !is Freshness.Stale) return
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth().testTag("freshness_banner"),
    ) {
        Text(
            text =
                if (freshness.updatedMinutesAgo < 1) {
                    "Updated moments ago"
                } else {
                    "Updated ${freshness.updatedMinutesAgo}m ago"
                },
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

/** Offline notice — shown with cached content, never instead of it. */
@Composable
fun OfflineBanner(
    isOffline: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!isOffline) return
    Surface(
        color = WarningAmber.copy(alpha = 0.15f),
        contentColor = WarningAmber,
        modifier = modifier.fillMaxWidth().testTag("offline_banner"),
    ) {
        Text(
            text = "You're offline — showing saved data",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FreshnessBannerPreview() {
    LoanPayTheme {
        FreshnessBanner(freshness = Freshness.Stale(updatedMinutesAgo = 4))
    }
}

@Preview(showBackground = true)
@Composable
private fun OfflineBannerPreview() {
    LoanPayTheme {
        OfflineBanner(isOffline = true)
    }
}
