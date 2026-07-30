package com.anhvu.loanpay.feature.loans.list

import com.anhvu.loanpay.domain.cache.Origin
import com.anhvu.loanpay.domain.cache.Snapshot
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
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.outbox.Outbox
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.outbox.OutboxOperationId
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.outbox.OutboxState
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import com.anhvu.loanpay.domain.repository.LoanRepository
import com.anhvu.loanpay.domain.repository.LoanSnapshots
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

val testCurrency: Currency = Currency.getInstance("USD")

fun testLoan(
    id: String,
    status: LoanStatus = LoanStatus.ACTIVE,
    outstanding: String = "100.00",
    deviceModel: String = "Samsung Galaxy A15",
): Loan =
    Loan(
        id = LoanId(id),
        customerName = "Test Customer",
        deviceModel = deviceModel,
        deviceImageUrl = null,
        principal = Money.of("300.00", testCurrency),
        outstanding = Money.of(outstanding, testCurrency),
        status = status,
        startDate = LocalDate.of(2026, 1, 1),
        installments = emptyList(),
    )

/** Scriptable LoanRepository double with call recording and latency knobs. */
class TestLoanRepository : LoanRepository {
    val loansCalls = mutableListOf<PageRequest>()
    var pages: Map<Int, Page<Loan>> = emptyMap()
    var failuresBeforeSuccess = 0
    var alwaysFailWith: DomainError? = null
    var failWith: DomainError = DomainError.Timeout
    var loansDelayMillis = 0L

    var detailDelayMillis = 0L
    var failingDetailIds: Set<String> = emptySet()
    private var inFlightDetails = 0
    var maxInFlightDetails = 0
        private set

    val searchCalls = mutableListOf<String>()
    var searchResults: List<Loan> = emptyList()

    override suspend fun loans(page: PageRequest): Page<Loan> {
        loansCalls += page
        if (loansDelayMillis > 0) delay(loansDelayMillis)
        alwaysFailWith?.let { throw it }
        if (failuresBeforeSuccess > 0) {
            failuresBeforeSuccess--
            throw failWith
        }
        return pages[page.index] ?: Page(items = emptyList(), index = page.index, isLast = true)
    }

    override suspend fun loan(id: LoanId): Loan {
        inFlightDetails++
        maxInFlightDetails = maxOf(maxInFlightDetails, inFlightDetails)
        try {
            if (detailDelayMillis > 0) delay(detailDelayMillis)
            if (id.value in failingDetailIds) throw DomainError.ServerError(code = 500)
            return pages.values
                .flatMap { it.items }
                .firstOrNull { it.id == id }
                ?: throw DomainError.NotFound
        } finally {
            inFlightDetails--
        }
    }

    override suspend fun search(query: String): List<Loan> {
        searchCalls += query
        return searchResults
    }
}

/**
 * SWR double sharing the scripted network repository, so call-count and
 * retry assertions keep pointing at one place.
 */
class TestLoanSnapshots(
    private val repository: TestLoanRepository,
) : LoanSnapshots {
    var cachedFirstPage: Pair<Page<Loan>, Instant>? = null
    var invalidations = 0
        private set

    override fun firstPage(): Flow<Snapshot<Page<Loan>>> =
        flow {
            val cached = cachedFirstPage
            if (cached != null) emit(Snapshot(cached.first, Origin.Cache(cached.second)))
            try {
                val fresh = repository.loans(PageRequest.first)
                emit(Snapshot(fresh, Origin.Network))
            } catch (error: DomainError) {
                if (cached == null) throw error
            }
        }

    override fun loan(id: LoanId): Flow<Snapshot<Loan>> =
        flow {
            emit(Snapshot(repository.loan(id), Origin.Network))
        }

    override suspend fun invalidate() {
        invalidations++
    }
}

class TestConnectivity : ConnectivityMonitor {
    val online = MutableStateFlow(true)

    override val isOnline: Flow<Boolean> = online
}

val fixedTestClock: AppClock = AppClock { Instant.parse("2026-07-30T12:00:00Z") }

class TestFlagProvider : FeatureFlagProvider {
    private val flags = MutableStateFlow(FeatureFlag.entries.associateWith { it.defaultValue })

    override fun isEnabled(flag: FeatureFlag): Flow<Boolean> = flags.map { it.getValue(flag) }

    override suspend fun setEnabled(
        flag: FeatureFlag,
        enabled: Boolean,
    ) {
        set(flag, enabled)
    }

    fun set(
        flag: FeatureFlag,
        enabled: Boolean,
    ) {
        flags.update { it + (flag to enabled) }
    }
}

class RecordingOutbox : Outbox {
    val enqueued = mutableListOf<OutboxPayload>()
    val operationsFlow = MutableStateFlow<List<OutboxOperation>>(emptyList())
    val retried = mutableListOf<OutboxOperationId>()
    var drains = 0

    override suspend fun enqueue(payload: OutboxPayload): OutboxOperation {
        enqueued += payload
        return OutboxOperation(
            id = OutboxOperationId("op-${enqueued.size}"),
            payload = payload,
            idempotencyKey = IdempotencyKey("key-${enqueued.size}"),
            state = OutboxState.PENDING,
            attempts = 0,
            createdAt = Instant.EPOCH,
        )
    }

    override fun operations(): Flow<List<OutboxOperation>> = operationsFlow

    override suspend fun retry(id: OutboxOperationId) {
        retried += id
    }

    override suspend fun drain() {
        drains++
    }

    override suspend fun clear() = Unit
}

fun outboxOperation(
    id: String,
    state: OutboxState,
): OutboxOperation =
    OutboxOperation(
        id = OutboxOperationId(id),
        payload = OutboxPayload.SupportCallbackRequest(topic = "billing", phoneNumber = "+15551234567"),
        idempotencyKey = IdempotencyKey("key-$id"),
        state = state,
        attempts = 0,
        createdAt = Instant.EPOCH,
    )

object NoOpLogger : AppLogger {
    override fun debug(
        category: LogCategory,
        message: String,
    ) = Unit

    override fun warn(
        category: LogCategory,
        message: String,
    ) = Unit

    override fun error(
        category: LogCategory,
        message: String,
        throwable: Throwable?,
    ) = Unit
}
