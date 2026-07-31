package com.anhvu.loanpay.feature.loans.list

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.featurekit.components.FreshnessBanner
import com.anhvu.loanpay.featurekit.components.OfflineBanner
import com.anhvu.loanpay.featurekit.components.StateContainer
import com.anhvu.loanpay.featurekit.components.SyncBadge
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * The loan-list screen body. Stateless: state in, actions out.
 *
 * KOTLIN: the caller collects the ViewModel with collectAsStateWithLifecycle;
 * this composable only ever sees an immutable snapshot. // VS-IOS: SwiftUI
 * bodies observe @Observable models implicitly; Compose makes the
 * subscription (and its lifecycle awareness) an explicit call.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanListScreen(
    state: LoanListUiState,
    onAction: (LoanListAction) -> Unit,
    onOpenLoan: (LoanId) -> Unit,
    modifier: Modifier = Modifier,
    onApply: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(text = "Loans", style = MaterialTheme.typography.headlineSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                SyncBadge(
                    pendingCount = state.pendingSyncCount,
                    failedCount = state.failedSyncCount,
                    onRetry = { onAction(LoanListAction.RetryFailedSync) },
                )
                TextButton(onClick = onApply, modifier = Modifier.testTag("apply_button")) {
                    Text("Apply")
                }
            }
        }
        if (state.search.enabled) {
            LoanSearchBar(
                search = state.search,
                onAction = onAction,
                onOpenLoan = onOpenLoan,
            )
        }
        OfflineBanner(isOffline = state.isOffline)
        (state.content as? LoanListContent.Loaded)?.let { FreshnessBanner(freshness = it.freshness) }
        when (val content = state.content) {
            LoanListContent.Loading -> LoanListSkeleton()
            is LoanListContent.Error ->
                StateContainer(
                    error = content.error,
                    onRetry = { onAction(LoanListAction.RetryInitialLoad) },
                ) {}
            LoanListContent.Empty ->
                StateContainer(empty = true, emptyMessage = "No loans yet") {}
            is LoanListContent.Loaded ->
                LoadedList(
                    content = content,
                    onAction = onAction,
                    onOpenLoan = onOpenLoan,
                )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun LoadedList(
    content: LoanListContent.Loaded,
    onAction: (LoanListAction) -> Unit,
    onOpenLoan: (LoanId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    PaginationTrigger(listState = listState, onLoadMore = { onAction(LoanListAction.LoadNextPage) })

    PullToRefreshBox(
        isRefreshing = content.isRefreshing,
        onRefresh = { onAction(LoanListAction.Refresh) },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("loan_list"),
        ) {
            item(key = "summary") {
                PortfolioSummaryHeader(summary = content.summary)
            }
            content.sections.forEach { section ->
                stickyHeader(key = "header_${section.status}") {
                    SectionHeader(title = section.status.title(), count = section.loans.size)
                }
                items(items = section.loans, key = { it.id.value }) { loan ->
                    LoanRow(
                        loan = loan,
                        onClick = { onOpenLoan(loan.id) },
                        onRequestCallback = { onAction(LoanListAction.RequestCallback(loan.id)) },
                    )
                }
            }
            if (content.isLoadingMore) {
                item(key = "loading_more") {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("loading_more"),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                    }
                }
            }
            if (content.endReached) {
                item(key = "end_of_list") {
                    Text(
                        text = "You're all caught up",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .wrapContentWidth(Alignment.CenterHorizontally)
                                .testTag("end_of_list"),
                    )
                }
            }
        }
    }
}

/**
 * Fires LoadNextPage when the last visible item nears the end of the list.
 *
 * KOTLIN: derivedStateOf collapses scroll noise into a Boolean that only
 * changes at the threshold; LaunchedEffect then reacts to that Boolean.
 * The VM's dedupe guard makes over-firing harmless — the UI trigger is
 * allowed to be eager BECAUSE the ViewModel is strict.
 * // VS-IOS: the iOS twin triggers in onAppear of the last row; same idea,
 * different idiom.
 */
@Composable
private fun PaginationTrigger(
    listState: LazyListState,
    onLoadMore: () -> Unit,
) {
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - LOAD_MORE_LOOKAHEAD
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }
}

@Composable
private fun SectionHeader(
    title: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = "$title ($count)",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun LoanListSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().testTag("loan_list_skeleton")) {
        repeat(SKELETON_ROWS) {
            LoanRowPlaceholder()
        }
    }
}

private fun LoanStatus.title(): String =
    when (this) {
        LoanStatus.ACTIVE -> "Active"
        LoanStatus.OVERDUE -> "Overdue"
        LoanStatus.PAID_OFF -> "Paid off"
        LoanStatus.DEFAULTED -> "Defaulted"
    }

private const val LOAD_MORE_LOOKAHEAD = 3
private const val SKELETON_ROWS = 8

@Preview(showBackground = true)
@Composable
private fun LoanListPreview(
    @PreviewParameter(LoanListStateProvider::class) state: LoanListUiState,
) {
    LoanPayTheme {
        LoanListScreen(state = state, onAction = {}, onOpenLoan = {})
    }
}
