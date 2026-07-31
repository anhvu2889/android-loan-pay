package com.anhvu.loanpay.feature.payment.flow

import com.anhvu.loanpay.domain.analytics.AnalyticsClient
import com.anhvu.loanpay.domain.analytics.AnalyticsEvent
import com.anhvu.loanpay.domain.cache.Snapshot
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.flags.FeatureFlag
import com.anhvu.loanpay.domain.flags.FeatureFlagProvider
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.model.Installment
import com.anhvu.loanpay.domain.model.InstallmentStatus
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.model.PageRequest
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import com.anhvu.loanpay.domain.payment.IdempotencyKeyGenerator
import com.anhvu.loanpay.domain.payment.PaymentReceipt
import com.anhvu.loanpay.domain.payment.PaymentRequest
import com.anhvu.loanpay.domain.repository.LoanRepository
import com.anhvu.loanpay.domain.repository.LoanSnapshots
import com.anhvu.loanpay.domain.repository.PaymentRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

val usd: Currency = Currency.getInstance("USD")

fun paymentTestLoan(id: String = "loan-001"): Loan =
    Loan(
        id = LoanId(id),
        customerName = "Test Customer",
        deviceModel = "Samsung Galaxy A15",
        deviceImageUrl = null,
        principal = Money.of("300.00", usd),
        outstanding = Money.of("150.00", usd),
        status = LoanStatus.ACTIVE,
        startDate = LocalDate.of(2026, 1, 1),
        installments =
            listOf(
                Installment(1, LocalDate.of(2026, 8, 1), Money.of("50.00", usd), InstallmentStatus.DUE, null),
            ),
    )

class ScriptedLoanRepository : LoanRepository {
    var loan: Loan = paymentTestLoan()
    var failWith: DomainError? = null
    var delayMillis = 0L
    var calls = 0

    override suspend fun loans(page: PageRequest): Page<Loan> = Page(listOf(loan), 0, true)

    override suspend fun loan(id: LoanId): Loan {
        calls++
        if (delayMillis > 0) delay(delayMillis)
        failWith?.let { throw it }
        return loan
    }

    override suspend fun search(query: String): List<Loan> = emptyList()
}

class ScriptedPaymentRepository : PaymentRepository {
    val methods =
        listOf(
            PaymentMethod(PaymentMethodId("pm-1"), "Visa card", PaymentMethod.Kind.CARD, "4242"),
            PaymentMethod(PaymentMethodId("pm-2"), "Mobile wallet", PaymentMethod.Kind.MOBILE_WALLET, null),
        )
    var methodsFailWith: DomainError? = null
    var feeFailWith: DomainError? = null

    /** Submit outcomes consumed in order; empty ⇒ success. */
    val submitFailures = ArrayDeque<DomainError>()
    val submitted = mutableListOf<PaymentRequest>()
    var submitDelayMillis = 0L

    override suspend fun paymentMethods(): List<PaymentMethod> {
        methodsFailWith?.let { throw it }
        return methods
    }

    override suspend fun feeQuote(
        loanId: LoanId,
        amount: Money,
    ): Money {
        feeFailWith?.let { throw it }
        return Money.of("0.50", usd)
    }

    override suspend fun submit(request: PaymentRequest): PaymentReceipt {
        if (submitDelayMillis > 0) delay(submitDelayMillis)
        submitted += request
        submitFailures.removeFirstOrNull()?.let { throw it }
        return PaymentReceipt(
            receiptId = "rcpt-${submitted.size}",
            amount = request.amount,
            paidAt = Instant.EPOCH,
        )
    }
}

class RecordingLoanSnapshots : LoanSnapshots {
    var invalidations = 0
        private set

    override fun firstPage(): Flow<Snapshot<Page<Loan>>> = emptyFlow()

    override fun loan(id: LoanId): Flow<Snapshot<Loan>> = emptyFlow()

    override suspend fun invalidate() {
        invalidations++
    }
}

/** Deterministic key sequence so byte-identity is assertable. */
class SequenceKeyGenerator : IdempotencyKeyGenerator {
    var minted = 0
        private set

    override fun next(): IdempotencyKey {
        minted++
        return IdempotencyKey("key-$minted")
    }
}

class PaymentTestFlags : FeatureFlagProvider {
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

class RecordingAnalytics : AnalyticsClient {
    val events = mutableListOf<AnalyticsEvent>()

    override fun track(event: AnalyticsEvent) {
        events += event
    }
}

object SilentLogger : AppLogger {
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
