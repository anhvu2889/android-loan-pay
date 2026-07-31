package com.anhvu.loanpay.feature.loans.list

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.PortfolioSummary
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.featurekit.preview.PreviewFixtures

/**
 * ARCH: screen-state previews come from PER-FEATURE providers like this one,
 * not a central preview factory — each screen owns the catalog of states it
 * can be in, right next to the screen.
 */
class LoanListStateProvider : PreviewParameterProvider<LoanListUiState> {
    override val values: Sequence<LoanListUiState> =
        sequenceOf(
            LoanListUiState(content = LoanListContent.Loading),
            LoanListUiState(content = LoanListContent.Error(DomainError.Timeout)),
            LoanListUiState(content = LoanListContent.Empty),
            LoanListUiState(
                content =
                    LoanListContent.Loaded(
                        sections =
                            listOf(
                                LoanSection(LoanStatus.OVERDUE, listOf(PreviewFixtures.overdueLoan)),
                                LoanSection(LoanStatus.ACTIVE, listOf(PreviewFixtures.activeLoan)),
                            ),
                        summary =
                            SummaryUiState.Ready(
                                PortfolioSummary(
                                    totalOutstanding = Money.of("4820.50", PreviewFixtures.usd),
                                    totalOverdue = Money.of("312.00", PreviewFixtures.usd),
                                    activeLoanCount = 14,
                                    failedLoans = 0,
                                ),
                            ),
                        endReached = true,
                    ),
            ),
        )
}
