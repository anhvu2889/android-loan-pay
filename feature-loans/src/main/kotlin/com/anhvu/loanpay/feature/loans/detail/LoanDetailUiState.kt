package com.anhvu.loanpay.feature.loans.detail

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.featurekit.components.Freshness
import java.time.LocalDate

sealed interface LoanDetailUiState {
    data object Loading : LoanDetailUiState

    data class Error(
        val error: DomainError,
    ) : LoanDetailUiState

    data class Loaded(
        val loan: Loan,
        /** Injected "today" — charts must not read the wall clock themselves. */
        val today: LocalDate,
        /** Cache-served detail (offline deep link) is marked with its age. */
        val freshness: Freshness = Freshness.Fresh,
    ) : LoanDetailUiState
}
