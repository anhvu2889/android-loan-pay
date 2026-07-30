package com.anhvu.loanpay.featurekit.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme
import com.anhvu.loanpay.featurekit.theme.WarningAmber

/**
 * Outbox status chip: how many operations wait to sync, and whether any
 * failed. Tapping retries failed operations.
 *
 * WHY: offline writes must be VISIBLE. A queue that drains silently is
 * indistinguishable from a request that was lost; the badge is the user's
 * receipt that their action is safe and pending.
 */
@Composable
fun SyncBadge(
    pendingCount: Int,
    failedCount: Int,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pendingCount == 0 && failedCount == 0) return
    val hasFailures = failedCount > 0
    val label =
        if (hasFailures) {
            "$failedCount failed — tap to retry"
        } else {
            "$pendingCount waiting to sync"
        }
    Surface(
        color = if (hasFailures) WarningAmber.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (hasFailures) WarningAmber else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier =
            modifier
                .clickable(enabled = hasFailures, onClick = onRetry)
                .semantics(mergeDescendants = true) {}
                .testTag("sync_badge"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = if (hasFailures) Icons.Filled.CloudOff else Icons.Filled.CloudQueue,
                contentDescription = null,
                modifier = Modifier.size(14.dp).padding(end = 2.dp),
            )
            Text(text = label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SyncBadgePendingPreview() {
    LoanPayTheme {
        SyncBadge(pendingCount = 2, failedCount = 0, onRetry = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun SyncBadgeFailedPreview() {
    LoanPayTheme {
        SyncBadge(pendingCount = 0, failedCount = 1, onRetry = {})
    }
}

@Preview(showBackground = true, fontScale = 2f, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SyncBadgeDarkLargePreview() {
    LoanPayTheme {
        SyncBadge(pendingCount = 3, failedCount = 1, onRetry = {})
    }
}
