package com.anhvu.loanpay.feature.loans.list

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.PortfolioSummary
import com.anhvu.loanpay.featurekit.components.Freshness

/**
 * The one observable truth of the loan-list screen.
 *
 * KOTLIN: the outer type is a data class (search state and list content vary
 * independently), while [LoanListContent] is a sealed interface — the screen
 * body is in exactly one of four shapes, and `when` over them is exhaustive.
 * // VS-IOS: the iOS twin exposes the same shape as @Observable properties;
 * here it is a single immutable snapshot in a StateFlow, replaced atomically
 * on every change.
 */
data class LoanListUiState(
    val content: LoanListContent = LoanListContent.Loading,
    val search: SearchUiState = SearchUiState(),
    /** From the connectivity monitor — drives the offline banner. */
    val isOffline: Boolean = false,
    /** Outbox visibility: operations waiting to sync / failed after retries. */
    val pendingSyncCount: Int = 0,
    val failedSyncCount: Int = 0,
)

sealed interface LoanListContent {
    /** Initial load: the screen renders shimmer placeholders over real row shapes. */
    data object Loading : LoanListContent

    data class Error(
        val error: DomainError,
    ) : LoanListContent

    data object Empty : LoanListContent

    data class Loaded(
        val sections: List<LoanSection>,
        val summary: SummaryUiState,
        val isRefreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val endReached: Boolean = false,
        /** Cache-served content is Stale until the background refresh lands. */
        val freshness: Freshness = Freshness.Fresh,
    ) : LoanListContent
}

/** One sticky-header section: loans grouped by status, in fixed severity order. */
data class LoanSection(
    val status: LoanStatus,
    val loans: List<Loan>,
)

sealed interface SummaryUiState {
    data object Loading : SummaryUiState

    data class Ready(
        val summary: PortfolioSummary,
    ) : SummaryUiState

    data object Unavailable : SummaryUiState
}

data class SearchUiState(
    val enabled: Boolean = false,
    val active: Boolean = false,
    val query: String = "",
    val results: List<Loan> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val searching: Boolean = false,
)
