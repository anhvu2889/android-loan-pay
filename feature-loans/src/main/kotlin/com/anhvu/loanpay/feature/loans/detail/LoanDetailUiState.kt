package com.anhvu.loanpay.feature.loans.detail

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.Loan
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
    ) : LoanDetailUiState
}
