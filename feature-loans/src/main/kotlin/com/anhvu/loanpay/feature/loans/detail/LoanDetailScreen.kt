package com.anhvu.loanpay.feature.loans.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.featurekit.components.AmountText
import com.anhvu.loanpay.featurekit.components.FreshnessBanner
import com.anhvu.loanpay.featurekit.components.PrimaryButton
import com.anhvu.loanpay.featurekit.components.ShimmerBlock
import com.anhvu.loanpay.featurekit.components.StateContainer
import com.anhvu.loanpay.featurekit.components.StatusBadge
import com.anhvu.loanpay.featurekit.preview.PreviewFixtures
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme
import java.time.LocalDate

/**
 * Loan detail: device image, balances, the two charts, and the payment
 * entry point. Stateless — the route wrapper owns the ViewModel.
 */
@Composable
fun LoanDetailScreen(
    state: LoanDetailUiState,
    onRetry: () -> Unit,
    onPay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        LoanDetailUiState.Loading ->
            Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
                ShimmerBlock(modifier = Modifier.fillMaxWidth().size(120.dp))
                ShimmerBlock(modifier = Modifier.fillMaxWidth().size(32.dp).padding(top = 8.dp))
            }
        is LoanDetailUiState.Error ->
            StateContainer(error = state.error, onRetry = onRetry, modifier = modifier) {}
        is LoanDetailUiState.Loaded ->
            Column(modifier = modifier.fillMaxSize()) {
                FreshnessBanner(freshness = state.freshness)
                DetailContent(
                    loan = state.loan,
                    today = state.today,
                    onPay = onPay,
                )
            }
    }
}

@Composable
private fun DetailContent(
    loan: Loan,
    today: LocalDate,
    onPay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("loan_detail"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DeviceImage(loan = loan)
            Column(modifier = Modifier.padding(start = 16.dp)) {
                Text(text = loan.deviceModel, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = loan.customerName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusBadge(status = loan.status, modifier = Modifier.padding(top = 4.dp))
            }
        }

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) {
            Column {
                Text(text = "Outstanding", style = MaterialTheme.typography.labelMedium)
                AmountText(amount = loan.outstanding, style = MaterialTheme.typography.headlineSmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(text = "Principal", style = MaterialTheme.typography.labelMedium)
                AmountText(amount = loan.principal, style = MaterialTheme.typography.titleMedium)
            }
        }

        Text(
            text = "Repayment progress",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        )
        InstallmentBarChart(installments = loan.installments, today = today)

        Text(
            text = "Balance over time",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        )
        BalanceLineChart(loan = loan)

        loan.nextDue?.let { next ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            ) {
                Column {
                    Text(text = "Next installment", style = MaterialTheme.typography.labelMedium)
                    Text(text = "Due ${next.dueDate}", style = MaterialTheme.typography.bodyMedium)
                }
                AmountText(amount = next.amount, style = MaterialTheme.typography.titleMedium)
            }
            PrimaryButton(
                text = "Pay now",
                onClick = onPay,
                testTag = "pay_now_button",
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun DeviceImage(
    loan: Loan,
    modifier: Modifier = Modifier,
) {
    // Coil handles the three async-image states in one composable; the
    // placeholder shares geometry with the final image so nothing jumps.
    // // VS-IOS: SwiftUI's AsyncImage phases (empty/success/failure) are the
    // same three slots by another name.
    SubcomposeAsyncImage(
        model = loan.deviceImageUrl,
        contentDescription = "Photo of ${loan.deviceModel}",
        contentScale = ContentScale.Crop,
        modifier = modifier.size(96.dp),
        loading = { ShimmerBlock(modifier = Modifier.fillMaxSize()) },
        error = {
            Icon(
                imageVector = Icons.Filled.BrokenImage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun LoanDetailPreview() {
    LoanPayTheme {
        LoanDetailScreen(
            state =
                LoanDetailUiState.Loaded(
                    loan = PreviewFixtures.activeLoan,
                    today = LocalDate.of(2026, 5, 20),
                ),
            onRetry = {},
            onPay = {},
        )
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun LoanDetailLargeFontPreview() {
    LoanPayTheme {
        LoanDetailScreen(
            state =
                LoanDetailUiState.Loaded(
                    loan = PreviewFixtures.overdueLoan,
                    today = LocalDate.of(2026, 5, 20),
                ),
            onRetry = {},
            onPay = {},
        )
    }
}
