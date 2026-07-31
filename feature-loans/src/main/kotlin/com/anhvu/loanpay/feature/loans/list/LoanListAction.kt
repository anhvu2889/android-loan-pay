package com.anhvu.loanpay.feature.loans.list

import com.anhvu.loanpay.domain.model.LoanId

/**
 * Everything the loan-list UI can ask for, as data.
 *
 * ARCH: a single onAction(Action) entry point instead of one public function
 * per interaction — the UI cannot invent a call sequence the ViewModel didn't
 * model, and tests exercise the exact surface the UI uses.
 */
sealed interface LoanListAction {
    data object RetryInitialLoad : LoanListAction

    data object Refresh : LoanListAction

    data object LoadNextPage : LoanListAction

    data class QueryChanged(
        val query: String,
    ) : LoanListAction

    data class SearchActiveChanged(
        val active: Boolean,
    ) : LoanListAction

    data class SuggestionSelected(
        val suggestion: String,
    ) : LoanListAction

    /** Swipe action on a row: queue a support callback through the outbox. */
    data class RequestCallback(
        val loanId: LoanId,
    ) : LoanListAction

    /** Sync-badge tap: re-arm FAILED outbox operations and drain. */
    data object RetryFailedSync : LoanListAction
}
