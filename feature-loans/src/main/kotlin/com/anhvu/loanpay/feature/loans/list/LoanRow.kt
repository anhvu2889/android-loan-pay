package com.anhvu.loanpay.feature.loans.list

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.featurekit.components.AmountText
import com.anhvu.loanpay.featurekit.components.ShimmerBlock
import com.anhvu.loanpay.featurekit.components.StatusBadge
import com.anhvu.loanpay.featurekit.money.MoneyFormatter
import com.anhvu.loanpay.featurekit.preview.PreviewFixtures
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * One loan in the list. Swipe (start→end) queues a support callback WITHOUT
 * dismissing the row; long-press opens a context menu.
 *
 * ARCH: receives VALUES and lambdas only — no ViewModel, no repository. The
 * row renders identically in the app, in previews and in tests.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LoanRow(
    loan: Loan,
    onClick: () -> Unit,
    onRequestCallback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState =
        rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                if (value == SwipeToDismissBoxValue.StartToEnd) {
                    onRequestCallback()
                }
                // WHY: always false — this is an ACTION swipe, not a delete.
                // The row snaps back; the effect (an outbox enqueue) is durable.
                // // VS-IOS: SwiftUI's .swipeActions gives non-destructive
                // buttons for free; SwipeToDismissBox is a dismiss component
                // taught not to dismiss.
                false
            },
        )
    var menuOpen by remember { mutableStateOf(false) }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromEndToStart = false,
        backgroundContent = { SwipeActionBackground() },
        modifier = modifier,
    ) {
        Box {
            LoanRowCard(
                loan = loan,
                modifier =
                    Modifier
                        .combinedClickable(
                            onClick = onClick,
                            onLongClick = { menuOpen = true },
                        ).testTag("loan_row_${loan.id.value}"),
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("View details") },
                    onClick = {
                        menuOpen = false
                        onClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Request callback") },
                    onClick = {
                        menuOpen = false
                        onRequestCallback()
                    },
                )
            }
        }
    }
}

@Composable
private fun LoanRowCard(
    loan: Loan,
    modifier: Modifier = Modifier,
) {
    // A11y: the row is ONE semantic node with a composed description — spoken
    // currency included — instead of five fragments read in layout order.
    val rowDescription =
        "${loan.deviceModel}, ${loan.customerName}, " +
            "${MoneyFormatter.spoken(loan.outstanding)} outstanding, ${loan.status.name.lowercase()}"
    Surface(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics(mergeDescendants = true) { contentDescription = rowDescription },
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = loan.deviceModel, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = loan.customerName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                loan.nextDue?.let { next ->
                    Text(
                        text = "Next due ${next.dueDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                AmountText(amount = loan.outstanding, style = MaterialTheme.typography.titleMedium)
                StatusBadge(status = loan.status, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun SwipeActionBackground(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxSize(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SupportAgent,
                contentDescription = null,
            )
            Text(
                text = "Request callback",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** Loading skeleton with the same geometry as a real row — no layout jump on load. */
@Composable
fun LoanRowPlaceholder(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            ShimmerBlock(modifier = Modifier.width(160.dp).height(20.dp))
            ShimmerBlock(modifier = Modifier.width(120.dp).height(16.dp).padding(top = 2.dp))
        }
        ShimmerBlock(modifier = Modifier.width(72.dp).height(24.dp))
    }
}

@Preview(showBackground = true)
@Composable
private fun LoanRowPreview() {
    LoanPayTheme {
        LoanRow(loan = PreviewFixtures.activeLoan, onClick = {}, onRequestCallback = {})
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun LoanRowLargeFontPreview() {
    LoanPayTheme {
        LoanRow(loan = PreviewFixtures.overdueLoan, onClick = {}, onRequestCallback = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun LoanRowPlaceholderPreview() {
    LoanPayTheme {
        LoanRowPlaceholder()
    }
}
