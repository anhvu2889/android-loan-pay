package com.anhvu.loanpay.feature.loans.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anhvu.loanpay.domain.cache.Origin
import com.anhvu.loanpay.domain.connectivity.ConnectivityMonitor
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.flags.FeatureFlag
import com.anhvu.loanpay.domain.flags.FeatureFlagProvider
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.model.PageRequest
import com.anhvu.loanpay.domain.model.PortfolioSummary
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.outbox.Outbox
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.outbox.OutboxState
import com.anhvu.loanpay.domain.repository.LoanRepository
import com.anhvu.loanpay.domain.repository.LoanSnapshots
import com.anhvu.loanpay.domain.retry.RetryPolicy
import com.anhvu.loanpay.domain.time.AppClock
import com.anhvu.loanpay.featurekit.components.Freshness
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Duration
import java.util.Currency
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * ARCH: MVVM + UDF. One StateFlow<LoanListUiState> out, one onAction(...) in.
 * Every piece of async work runs in a ViewModel-OWNED Job so leaving the
 * screen cancels everything mid-flight and nothing can write state afterward.
 * // VS-IOS: viewModelScope is the counterpart of the iOS twin's owned Tasks
 * cancelled in deinit — but here cancellation is wired by the framework, not
 * by hand.
 */
@HiltViewModel
@Suppress("TooManyFunctions", "LongParameterList")
class LoanListViewModel
    @Inject
    constructor(
        private val loanRepository: LoanRepository,
        private val loanSnapshots: LoanSnapshots,
        private val connectivity: ConnectivityMonitor,
        private val outbox: Outbox,
        private val flagProvider: FeatureFlagProvider,
        private val logger: AppLogger,
        private val retryPolicy: RetryPolicy,
        private val clock: AppClock,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(LoanListUiState())
        val state: StateFlow<LoanListUiState> = mutableState

        private val queryFlow = MutableStateFlow("")
        private val recentSuggestions = ArrayDeque<String>()

        private var loadedPages = mutableSetOf<Int>()
        private var nextPage = 0

        private var initialJob: Job? = null
        private var refreshJob: Job? = null
        private var loadMoreJob: Job? = null
        private var summaryJob: Job? = null

        init {
            observeSearchFlag()
            observeQuery()
            observeConnectivity()
            observeOutbox()
            loadInitial()
        }

        /**
         * KOTLIN: onAction is SYNCHRONOUS — it only mutates state or launches
         * Jobs. There is no suspension between "the user acted" and "the guard
         * decided", so rapid duplicate actions cannot interleave mid-decision.
         */
        fun onAction(action: LoanListAction) {
            when (action) {
                LoanListAction.RetryInitialLoad -> loadInitial()
                LoanListAction.Refresh -> refresh()
                LoanListAction.LoadNextPage -> loadNextPage()
                is LoanListAction.QueryChanged -> onQueryChanged(action.query)
                is LoanListAction.SearchActiveChanged ->
                    mutableState.update { it.copy(search = it.search.copy(active = action.active)) }
                is LoanListAction.SuggestionSelected -> onQueryChanged(action.suggestion)
                is LoanListAction.RequestCallback -> requestCallback(action.loanId)
                LoanListAction.RetryFailedSync -> retryFailedSync()
            }
        }

        private fun loadInitial() {
            if (initialJob?.isActive == true) return
            mutableState.update { it.copy(content = LoanListContent.Loading) }
            initialJob =
                viewModelScope.launch {
                    loadFirstPageWithRetry()
                }
        }

        /**
         * The stale-while-revalidate read: a cache hit renders immediately
         * (marked Stale with its age), then the network emission replaces it
         * as Fresh.
         *
         * FINTECH: auto-retry applies to THIS read-only path and nowhere else,
         * and only when there was NOTHING to show — the snapshot flow throws
         * exclusively on a cache-miss + network-failure. The schedule
         * ([RetryPolicy]) is injected so tests assert the exact backoff on a
         * virtual clock; cancellation aborts the loop for free because delay()
         * is a suspension point.
         */
        private suspend fun loadFirstPageWithRetry() {
            var attempt = 0
            while (true) {
                try {
                    loanSnapshots.firstPage().collect { snapshot ->
                        applyFirstPage(snapshot.value, snapshot.origin)
                    }
                    return
                } catch (error: DomainError) {
                    val backoff = retryPolicy.backoffMillis.getOrNull(attempt)
                    if (!error.isRetryable || backoff == null) {
                        mutableState.update { it.copy(content = LoanListContent.Error(error)) }
                        return
                    }
                    logger.warn(
                        LogCategory.NETWORK,
                        "initial load failed (${error.javaClass.simpleName}), retry in ${backoff}ms",
                    )
                    delay(backoff)
                    attempt++
                }
            }
        }

        private fun refresh() {
            val loaded = mutableState.value.content as? LoanListContent.Loaded ?: return
            if (refreshJob?.isActive == true) return
            mutableState.update { it.copy(content = loaded.copy(isRefreshing = true)) }
            refreshJob =
                viewModelScope.launch {
                    try {
                        // WHY: refresh RESETS pagination — page 0 replaces the whole
                        // list and the dedupe guard forgets previous pages, otherwise
                        // "refresh then scroll" would skip page 1 forever.
                        loanSnapshots.firstPage().collect { snapshot ->
                            applyFirstPage(snapshot.value, snapshot.origin)
                        }
                    } catch (error: DomainError) {
                        logger.warn(LogCategory.NETWORK, "refresh failed: ${error.javaClass.simpleName}")
                    } finally {
                        mutableState.update { state ->
                            val current = state.content as? LoanListContent.Loaded ?: return@update state
                            state.copy(content = current.copy(isRefreshing = false))
                        }
                    }
                }
        }

        private fun applyFirstPage(
            page: Page<Loan>,
            origin: Origin,
        ) {
            loadedPages = mutableSetOf(0)
            nextPage = 1
            if (page.items.isEmpty()) {
                mutableState.update { it.copy(content = LoanListContent.Empty) }
                return
            }
            val freshness =
                when (origin) {
                    is Origin.Cache ->
                        Freshness.Stale(
                            updatedMinutesAgo = Duration.between(origin.storedAt, clock.now()).toMinutes(),
                        )
                    Origin.Network -> Freshness.Fresh
                }
            mutableState.update { state ->
                val refreshing = (state.content as? LoanListContent.Loaded)?.isRefreshing ?: false
                state.copy(
                    content =
                        LoanListContent.Loaded(
                            sections = page.items.toSections(),
                            summary = SummaryUiState.Loading,
                            endReached = page.isLast,
                            freshness = freshness,
                            isRefreshing = refreshing && freshness !is Freshness.Fresh,
                        ),
                )
            }
            loadSummary(page.items.map { it.id })
        }

        private fun observeConnectivity() {
            viewModelScope.launch {
                connectivity.isOnline.collect { online ->
                    mutableState.update { it.copy(isOffline = !online) }
                }
            }
        }

        private fun observeOutbox() {
            viewModelScope.launch {
                outbox.operations().collect { operations ->
                    mutableState.update {
                        it.copy(
                            pendingSyncCount =
                                operations.count {
                                    it.state == OutboxState.PENDING || it.state == OutboxState.IN_FLIGHT
                                },
                            failedSyncCount = operations.count { it.state == OutboxState.FAILED },
                        )
                    }
                }
            }
        }

        private fun retryFailedSync() {
            viewModelScope.launch {
                outbox
                    .operations()
                    .first()
                    .filter { it.state == OutboxState.FAILED }
                    .forEach { outbox.retry(it.id) }
                outbox.drain()
            }
        }

        private fun loadNextPage() {
            val loaded = mutableState.value.content as? LoanListContent.Loaded ?: return
            // WHY: the dedupe guard. A LazyColumn fires its end-of-list trigger
            // on every recomposition near the bottom; exactly ONE load per page
            // may pass. Four independent checks: end-of-list, a visible loading
            // footer, a live Job, and an already-loaded page.
            val blocked =
                loaded.endReached ||
                    loaded.isLoadingMore ||
                    loadMoreJob?.isActive == true ||
                    nextPage in loadedPages
            if (blocked) return
            val pageToLoad = nextPage
            mutableState.update { it.copy(content = loaded.copy(isLoadingMore = true)) }
            loadMoreJob =
                viewModelScope.launch {
                    try {
                        val page = loanRepository.loans(PageRequest(index = pageToLoad))
                        loadedPages.add(pageToLoad)
                        nextPage = pageToLoad + 1
                        mutableState.update { state ->
                            val current = state.content as? LoanListContent.Loaded ?: return@update state
                            val allLoans = current.sections.flatMap { it.loans } + page.items
                            state.copy(
                                content =
                                    current.copy(
                                        sections = allLoans.toSections(),
                                        isLoadingMore = false,
                                        endReached = page.isLast,
                                    ),
                            )
                        }
                    } catch (error: DomainError) {
                        logger.warn(LogCategory.NETWORK, "page $pageToLoad failed: ${error.javaClass.simpleName}")
                        mutableState.update { state ->
                            val current = state.content as? LoanListContent.Loaded ?: return@update state
                            state.copy(content = current.copy(isLoadingMore = false))
                        }
                    }
                }
        }

        /**
         * Portfolio totals via capped parallel fan-out.
         *
         * KOTLIN: coroutineScope + async/awaitAll with a Semaphore(4) — at most
         * four detail requests in flight, results keep input order, one child
         * failure is TOLERATED (runCatching per child) rather than cancelling
         * the scope. // VS-IOS: the Swift twin uses a TaskGroup and counts
         * completions; the Semaphore is the idiomatic Kotlin cap.
         */
        private fun loadSummary(ids: List<LoanId>) {
            summaryJob?.cancel()
            summaryJob =
                viewModelScope.launch {
                    val semaphore = Semaphore(permits = MAX_SUMMARY_CONCURRENCY)
                    val results =
                        coroutineScope {
                            ids
                                .map { id ->
                                    async {
                                        semaphore.withPermit { domainCatching { loanRepository.loan(id) } }
                                    }
                                }.awaitAll()
                        }
                    val loans = results.mapNotNull { it.getOrNull() }
                    val failures = results.count { it.isFailure }
                    val summary =
                        if (loans.isEmpty()) {
                            SummaryUiState.Unavailable
                        } else {
                            SummaryUiState.Ready(summarize(loans, failures))
                        }
                    mutableState.update { state ->
                        val current = state.content as? LoanListContent.Loaded ?: return@update state
                        state.copy(content = current.copy(summary = summary))
                    }
                }
        }

        private fun summarize(
            loans: List<Loan>,
            failures: Int,
        ): PortfolioSummary {
            val currency: Currency = loans.first().outstanding.currency
            val zero = Money.zero(currency)
            return PortfolioSummary(
                totalOutstanding = loans.fold(zero) { acc, loan -> acc + loan.outstanding },
                totalOverdue =
                    loans
                        .filter { it.status == LoanStatus.OVERDUE || it.status == LoanStatus.DEFAULTED }
                        .fold(zero) { acc, loan -> acc + loan.outstanding },
                activeLoanCount = loans.count { it.status == LoanStatus.ACTIVE },
                failedLoans = failures,
            )
        }

        private fun observeSearchFlag() {
            viewModelScope.launch {
                flagProvider.isEnabled(FeatureFlag.SEARCH).collect { enabled ->
                    mutableState.update { it.copy(search = it.search.copy(enabled = enabled)) }
                }
            }
        }

        @OptIn(FlowPreview::class)
        private fun observeQuery() {
            viewModelScope.launch {
                queryFlow
                    // KOTLIN: debounce is a Flow OPERATOR — declarative, cancellation
                    // -aware, and driven by virtual time in tests. // VS-IOS: the
                    // Swift twin hand-rolls this with Task.sleep + cancel of the
                    // previous task; the operator is that pattern, named.
                    .debounce(SEARCH_DEBOUNCE_MILLIS)
                    .distinctUntilChanged()
                    .collect { query -> runSearch(query) }
            }
        }

        private fun onQueryChanged(query: String) {
            mutableState.update { it.copy(search = it.search.copy(query = query)) }
            queryFlow.value = query
        }

        private suspend fun runSearch(query: String) {
            if (query.isBlank()) {
                mutableState.update { it.copy(search = it.search.copy(results = emptyList(), searching = false)) }
                return
            }
            mutableState.update { it.copy(search = it.search.copy(searching = true)) }
            val result = domainCatching { loanRepository.search(query) }
            result
                .onSuccess { loans ->
                    rememberSuggestions(loans)
                    mutableState.update {
                        it.copy(
                            search =
                                it.search.copy(
                                    results = loans,
                                    searching = false,
                                    suggestions = recentSuggestions.toList(),
                                ),
                        )
                    }
                }.onFailure { error ->
                    logger.warn(LogCategory.NETWORK, "search failed: ${error.javaClass.simpleName}")
                    mutableState.update { it.copy(search = it.search.copy(results = emptyList(), searching = false)) }
                }
        }

        /** Recent DEVICE MODELS from successful searches — the thing users actually re-search. */
        private fun rememberSuggestions(results: List<Loan>) {
            results
                .map { it.deviceModel }
                .distinct()
                .forEach { model ->
                    recentSuggestions.remove(model)
                    recentSuggestions.addFirst(model)
                }
            while (recentSuggestions.size > MAX_SUGGESTIONS) {
                recentSuggestions.removeLast()
            }
        }

        private fun requestCallback(loanId: LoanId) {
            viewModelScope.launch {
                // ARCH: enqueue, don't send. The outbox owns delivery (and its
                // idempotency key); the swipe gesture works identically offline.
                outbox.enqueue(
                    OutboxPayload.SupportCallbackRequest(
                        topic = "loan-callback:${loanId.value}",
                        phoneNumber = "",
                    ),
                )
                logger.debug(LogCategory.OUTBOX, "callback queued for ${loanId.value}")
            }
        }

        /** runCatching that refuses to swallow cancellation. */
        private inline fun <T> domainCatching(block: () -> T): Result<T> =
            try {
                Result.success(block())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: DomainError) {
                Result.failure(error)
            }

        private fun List<Loan>.toSections(): List<LoanSection> =
            SECTION_ORDER.mapNotNull { status ->
                val loans = filter { it.status == status }
                if (loans.isEmpty()) null else LoanSection(status = status, loans = loans)
            }

        private companion object {
            const val SEARCH_DEBOUNCE_MILLIS = 300L
            const val MAX_SUMMARY_CONCURRENCY = 4
            const val MAX_SUGGESTIONS = 5
            val SECTION_ORDER =
                listOf(LoanStatus.OVERDUE, LoanStatus.DEFAULTED, LoanStatus.ACTIVE, LoanStatus.PAID_OFF)
        }
    }
