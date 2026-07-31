package com.anhvu.loanpay.feature.loans.list

import androidx.lifecycle.viewModelScope
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.flags.FeatureFlag
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.outbox.OutboxState
import com.anhvu.loanpay.domain.retry.RetryPolicy
import com.anhvu.loanpay.featurekit.components.Freshness
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoanListViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = TestLoanRepository()
    private val snapshots = TestLoanSnapshots(repository)
    private val connectivity = TestConnectivity()
    private val outbox = RecordingOutbox()
    private val flags = TestFlagProvider()

    private fun viewModel() =
        LoanListViewModel(
            loanRepository = repository,
            loanSnapshots = snapshots,
            connectivity = connectivity,
            outbox = outbox,
            flagProvider = flags,
            logger = NoOpLogger,
            retryPolicy = RetryPolicy(backoffMillis = listOf(500L, 1_000L)),
            clock = fixedTestClock,
        )

    private fun seedTwoPages() {
        repository.pages =
            mapOf(
                0 to
                    Page(
                        items =
                            listOf(
                                testLoan("loan-1", LoanStatus.OVERDUE),
                                testLoan("loan-2", LoanStatus.ACTIVE),
                                testLoan("loan-3", LoanStatus.ACTIVE),
                            ),
                        index = 0,
                        isLast = false,
                    ),
                1 to
                    Page(
                        items = listOf(testLoan("loan-4", LoanStatus.PAID_OFF, outstanding = "0.00")),
                        index = 1,
                        isLast = true,
                    ),
            )
    }

    @Test
    fun `initial load goes Loading then Loaded with severity-ordered sections`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            val vm = viewModel()

            assertEquals(LoanListContent.Loading, vm.state.value.content)
            advanceUntilIdle()

            val loaded = vm.state.value.content as LoanListContent.Loaded
            assertEquals(listOf(LoanStatus.OVERDUE, LoanStatus.ACTIVE), loaded.sections.map { it.status })
            assertEquals(false, loaded.endReached)
        }

    @Test
    fun `initial load auto-retries and succeeds on the second attempt with asserted backoff`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            repository.failuresBeforeSuccess = 1
            val vm = viewModel()

            advanceUntilIdle()

            assertTrue(vm.state.value.content is LoanListContent.Loaded)
            assertEquals(2, repository.loansCalls.size)
            // The single retry waited exactly the first backoff step: 500ms of
            // VIRTUAL time (the wall clock spent none).
            assertEquals(500L, testScheduler.currentTime)
        }

    @Test
    fun `initial load retry is capped at the schedule length`() =
        runTest(mainDispatcher.dispatcher) {
            repository.alwaysFailWith = DomainError.Timeout
            val vm = viewModel()

            advanceUntilIdle()

            assertEquals(DomainError.Timeout, (vm.state.value.content as LoanListContent.Error).error)
            // 1 attempt + 2 retries, with 500ms + 1000ms between them.
            assertEquals(3, repository.loansCalls.size)
            assertEquals(1_500L, testScheduler.currentTime)
        }

    @Test
    fun `non-retryable initial failure is not retried`() =
        runTest(mainDispatcher.dispatcher) {
            repository.alwaysFailWith = DomainError.NotFound
            val vm = viewModel()

            advanceUntilIdle()

            assertEquals(1, repository.loansCalls.size)
            // No backoff elapsed — the only scheduled time was the search
            // pipeline's idle debounce window, never the 500ms retry delay.
            assertTrue(testScheduler.currentTime < 500L)
            assertTrue(vm.state.value.content is LoanListContent.Error)
        }

    @Test
    fun `retry loop is cancellable mid-backoff with no post-cancel writes`() =
        runTest(mainDispatcher.dispatcher) {
            repository.alwaysFailWith = DomainError.Timeout
            val vm = viewModel()
            // First attempt fails, the loop is now sleeping in its 500ms backoff.
            advanceTimeBy(100)
            runCurrent()

            vm.viewModelScope.cancel()
            advanceUntilIdle()

            // Still Loading: the cancelled Job never wrote Error state, and no
            // further repository calls happened.
            assertEquals(LoanListContent.Loading, vm.state.value.content)
            assertEquals(1, repository.loansCalls.size)
        }

    @Test
    fun `empty first page shows Empty`() =
        runTest(mainDispatcher.dispatcher) {
            repository.pages = mapOf(0 to Page(items = emptyList(), index = 0, isLast = true))
            val vm = viewModel()

            advanceUntilIdle()

            assertEquals(LoanListContent.Empty, vm.state.value.content)
        }

    @Test
    fun `pagination dedupe guard allows exactly one load per page`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            val vm = viewModel()
            advanceUntilIdle()

            // The list trigger is allowed to over-fire; the guard is strict.
            repository.loansDelayMillis = 200
            vm.onAction(LoanListAction.LoadNextPage)
            vm.onAction(LoanListAction.LoadNextPage)
            vm.onAction(LoanListAction.LoadNextPage)
            advanceUntilIdle()

            assertEquals(1, repository.loansCalls.count { it.index == 1 })
            val loaded = vm.state.value.content as LoanListContent.Loaded
            assertEquals(4, loaded.sections.sumOf { it.loans.size })
            assertTrue(loaded.endReached)
        }

    @Test
    fun `refresh resets pagination so the next page is fetched again`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            val vm = viewModel()
            advanceUntilIdle()
            vm.onAction(LoanListAction.LoadNextPage)
            advanceUntilIdle()

            vm.onAction(LoanListAction.Refresh)
            advanceUntilIdle()

            // Refresh re-fetched page 0…
            assertEquals(0, repository.loansCalls.last().index)
            // …and forgot page 1, so scrolling loads it again instead of skipping.
            vm.onAction(LoanListAction.LoadNextPage)
            advanceUntilIdle()
            assertEquals(2, repository.loansCalls.count { it.index == 1 })
        }

    @Test
    fun `search debounces rapid typing into exactly one query`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            repository.searchResults = listOf(testLoan("loan-9", deviceModel = "Nokia G42"))
            val vm = viewModel()
            advanceUntilIdle()

            vm.onAction(LoanListAction.QueryChanged("g"))
            advanceTimeBy(100)
            vm.onAction(LoanListAction.QueryChanged("ga"))
            advanceTimeBy(100)
            vm.onAction(LoanListAction.QueryChanged("gal"))
            advanceTimeBy(400)
            runCurrent()

            // Three keystrokes, ONE repository hit, for the final text only.
            assertEquals(listOf("gal"), repository.searchCalls)
            assertEquals(1, vm.state.value.search.results.size)
            // Successful searches remember device models as suggestions.
            assertEquals(listOf("Nokia G42"), vm.state.value.search.suggestions)
        }

    @Test
    fun `search flag gates the search UI state`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            flags.set(FeatureFlag.SEARCH, false)
            val vm = viewModel()
            advanceUntilIdle()

            assertEquals(false, vm.state.value.search.enabled)

            flags.set(FeatureFlag.SEARCH, true)
            advanceUntilIdle()
            assertEquals(true, vm.state.value.search.enabled)
        }

    @Test
    fun `swipe action enqueues a support callback to the outbox`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            val vm = viewModel()
            advanceUntilIdle()

            vm.onAction(LoanListAction.RequestCallback(LoanId("loan-2")))
            advanceUntilIdle()

            val payload = outbox.enqueued.single() as OutboxPayload.SupportCallbackRequest
            assertTrue(payload.topic.contains("loan-2"))
        }

    @Test
    fun `cache hit renders stale immediately, network refresh replaces it as fresh`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            // Cached 7 minutes before the fixed test clock's "now".
            snapshots.cachedFirstPage =
                repository.pages.getValue(0) to fixedTestClock.now().minusSeconds(7 * 60)
            repository.loansDelayMillis = 300
            val vm = viewModel()

            runCurrent()
            // The cached page is on screen BEFORE the network round-trip ends…
            val stale = vm.state.value.content as LoanListContent.Loaded
            assertEquals(Freshness.Stale(updatedMinutesAgo = 7), stale.freshness)

            advanceUntilIdle()
            // …and the refresh silently replaces it as fresh.
            val fresh = vm.state.value.content as LoanListContent.Loaded
            assertEquals(Freshness.Fresh, fresh.freshness)
        }

    @Test
    fun `network failure with a cache serves stale instead of an error`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            snapshots.cachedFirstPage =
                repository.pages.getValue(0) to fixedTestClock.now().minusSeconds(120)
            repository.alwaysFailWith = DomainError.Offline
            val vm = viewModel()

            advanceUntilIdle()

            // Stale data beats an error screen; no retry loop ran because the
            // flow completed instead of throwing.
            val loaded = vm.state.value.content as LoanListContent.Loaded
            assertEquals(Freshness.Stale(updatedMinutesAgo = 2), loaded.freshness)
            assertEquals(1, repository.loansCalls.size)
        }

    @Test
    fun `outbox states surface as sync-badge counts and retry re-arms failures`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            val vm = viewModel()
            advanceUntilIdle()

            outbox.operationsFlow.value =
                listOf(
                    outboxOperation("op-1", OutboxState.PENDING),
                    outboxOperation("op-2", OutboxState.IN_FLIGHT),
                    outboxOperation("op-3", OutboxState.FAILED),
                    outboxOperation("op-4", OutboxState.DONE),
                )
            advanceUntilIdle()

            assertEquals(2, vm.state.value.pendingSyncCount)
            assertEquals(1, vm.state.value.failedSyncCount)

            vm.onAction(LoanListAction.RetryFailedSync)
            advanceUntilIdle()

            // Only the FAILED operation is re-armed, then one drain runs.
            assertEquals(listOf("op-3"), outbox.retried.map { it.value })
            assertEquals(1, outbox.drains)
        }

    @Test
    fun `connectivity loss raises the offline flag`() =
        runTest(mainDispatcher.dispatcher) {
            seedTwoPages()
            val vm = viewModel()
            advanceUntilIdle()
            assertEquals(false, vm.state.value.isOffline)

            connectivity.online.value = false
            advanceUntilIdle()

            assertEquals(true, vm.state.value.isOffline)
        }

    @Test
    fun `summary fan-out is capped at four concurrent detail requests`() =
        runTest(mainDispatcher.dispatcher) {
            val loans = (1..8).map { testLoan("loan-$it") }
            repository.pages = mapOf(0 to Page(items = loans, index = 0, isLast = true))
            repository.detailDelayMillis = 100
            val vm = viewModel()

            advanceUntilIdle()

            assertEquals(4, repository.maxInFlightDetails)
            val loaded = vm.state.value.content as LoanListContent.Loaded
            assertTrue(loaded.summary is SummaryUiState.Ready)
        }

    @Test
    fun `summary tolerates partial failure and reports honest totals`() =
        runTest(mainDispatcher.dispatcher) {
            repository.pages =
                mapOf(
                    0 to
                        Page(
                            items =
                                listOf(
                                    testLoan("loan-1", outstanding = "100.00"),
                                    testLoan("loan-2", outstanding = "50.00"),
                                    testLoan("loan-3", LoanStatus.OVERDUE, outstanding = "25.00"),
                                ),
                            index = 0,
                            isLast = true,
                        ),
                )
            repository.failingDetailIds = setOf("loan-2")
            val vm = viewModel()

            advanceUntilIdle()

            val summary =
                ((vm.state.value.content as LoanListContent.Loaded).summary as SummaryUiState.Ready).summary
            assertEquals(1, summary.failedLoans)
            // Totals are the floor over the loans that DID load.
            assertEquals(Money.of("125.00", testCurrency), summary.totalOutstanding)
            assertEquals(Money.of("25.00", testCurrency), summary.totalOverdue)
        }
}
