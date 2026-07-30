package com.anhvu.loanpay.feature.loans.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.model.PortfolioSummary
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.featurekit.components.AmountText
import com.anhvu.loanpay.featurekit.components.ShimmerBlock
import com.anhvu.loanpay.featurekit.preview.PreviewFixtures
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * Portfolio totals above the list. When some per-loan fetches failed the
 * totals are a FLOOR, and the header says so — an honest partial number
 * beats a confident wrong one.
 */
@Composable
fun PortfolioSummaryHeader(
    summary: SummaryUiState,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth(),
    ) {
        when (summary) {
            SummaryUiState.Loading ->
                Row(modifier = Modifier.padding(16.dp)) {
                    ShimmerBlock(modifier = Modifier.width(140.dp).height(28.dp))
                }
            SummaryUiState.Unavailable ->
                Text(
                    text = "Totals unavailable right now",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            is SummaryUiState.Ready -> SummaryContent(summary.summary)
        }
    }
}

@Composable
private fun SummaryContent(
    summary: PortfolioSummary,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(16.dp).semantics(mergeDescendants = true) {}) {
        Text(text = "Outstanding", style = MaterialTheme.typography.labelMedium)
        AmountText(amount = summary.totalOutstanding, style = MaterialTheme.typography.headlineSmall)
        Row(modifier = Modifier.padding(top = 4.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Overdue", style = MaterialTheme.typography.labelSmall)
                AmountText(amount = summary.totalOverdue, style = MaterialTheme.typography.titleSmall)
            }
            Column {
                Text(text = "Active loans", style = MaterialTheme.typography.labelSmall)
                Text(text = "${summary.activeLoanCount}", style = MaterialTheme.typography.titleSmall)
            }
        }
        if (summary.failedLoans > 0) {
            Text(
                text = "Partial totals — ${summary.failedLoans} loan(s) couldn't be loaded",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SummaryPreview() {
    LoanPayTheme {
        PortfolioSummaryHeader(
            summary =
                SummaryUiState.Ready(
                    PortfolioSummary(
                        totalOutstanding = Money.of("4820.50", PreviewFixtures.usd),
                        totalOverdue = Money.of("312.00", PreviewFixtures.usd),
                        activeLoanCount = 14,
                        failedLoans = 2,
                    ),
                ),
        )
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun SummaryLoadingPreview() {
    LoanPayTheme {
        PortfolioSummaryHeader(summary = SummaryUiState.Loading)
    }
}
