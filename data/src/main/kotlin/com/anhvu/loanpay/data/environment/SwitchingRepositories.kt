package com.anhvu.loanpay.data.environment

import com.anhvu.loanpay.data.cache.ConditionalLoanReads
import com.anhvu.loanpay.data.cache.ConditionalResult
import com.anhvu.loanpay.data.fake.FakeLoanApplicationRepository
import com.anhvu.loanpay.data.fake.FakeLoanRepository
import com.anhvu.loanpay.data.fake.FakePaymentRepository
import com.anhvu.loanpay.data.outbox.FakeOutboxDelivery
import com.anhvu.loanpay.data.outbox.OutboxDelivery
import com.anhvu.loanpay.data.remote.RetrofitLoanApplicationRepository
import com.anhvu.loanpay.data.remote.RetrofitLoanRepository
import com.anhvu.loanpay.data.remote.RetrofitOutboxDelivery
import com.anhvu.loanpay.data.remote.RetrofitPaymentRepository
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanApplication
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.model.PageRequest
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.payment.PaymentReceipt
import com.anhvu.loanpay.domain.payment.PaymentRequest
import com.anhvu.loanpay.domain.repository.ApplicationReceipt
import com.anhvu.loanpay.domain.repository.LoanApplicationRepository
import com.anhvu.loanpay.domain.repository.LoanRepository
import com.anhvu.loanpay.domain.repository.PaymentRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ARCH: per-call delegation to whichever backend the environment selects.
 * Repositories above this point never learn a switch exists; the SWR
 * decorator wraps THIS, so caching behaves identically in both environments.
 */
@Singleton
class SwitchingLoanRepository
    @Inject
    constructor(
        private val fake: FakeLoanRepository,
        private val remote: RetrofitLoanRepository,
        private val environment: EnvironmentProvider,
    ) : LoanRepository,
        ConditionalLoanReads {
        private val current: LoanRepository
            get() =
                when (environment.environment.value) {
                    AppEnvironment.FAKE_IN_PROCESS -> fake
                    AppEnvironment.REMOTE_LOCALHOST -> remote
                }

        // Both backends serve the conditional shape, so the SWR decorator's
        // revalidation works identically against either — the environment
        // switch cannot change caching semantics.
        private val currentConditional: ConditionalLoanReads
            get() =
                when (environment.environment.value) {
                    AppEnvironment.FAKE_IN_PROCESS -> fake
                    AppEnvironment.REMOTE_LOCALHOST -> remote
                }

        override suspend fun loans(page: PageRequest): Page<Loan> = current.loans(page)

        override suspend fun loan(id: LoanId): Loan = current.loan(id)

        override suspend fun search(query: String): List<Loan> = current.search(query)

        override suspend fun firstPage(ifNoneMatch: String?): ConditionalResult<Page<Loan>> =
            currentConditional.firstPage(ifNoneMatch)

        override suspend fun loan(
            id: LoanId,
            ifNoneMatch: String?,
        ): ConditionalResult<Loan> = currentConditional.loan(id, ifNoneMatch)
    }

@Singleton
class SwitchingPaymentRepository
    @Inject
    constructor(
        private val fake: FakePaymentRepository,
        private val remote: RetrofitPaymentRepository,
        private val environment: EnvironmentProvider,
    ) : PaymentRepository {
        private val current: PaymentRepository
            get() =
                when (environment.environment.value) {
                    AppEnvironment.FAKE_IN_PROCESS -> fake
                    AppEnvironment.REMOTE_LOCALHOST -> remote
                }

        override suspend fun paymentMethods(): List<PaymentMethod> = current.paymentMethods()

        override suspend fun feeQuote(
            loanId: LoanId,
            amount: Money,
        ): Money = current.feeQuote(loanId, amount)

        override suspend fun submit(request: PaymentRequest): PaymentReceipt = current.submit(request)
    }

@Singleton
class SwitchingLoanApplicationRepository
    @Inject
    constructor(
        private val fake: FakeLoanApplicationRepository,
        private val remote: RetrofitLoanApplicationRepository,
        private val environment: EnvironmentProvider,
    ) : LoanApplicationRepository {
        private val current: LoanApplicationRepository
            get() =
                when (environment.environment.value) {
                    AppEnvironment.FAKE_IN_PROCESS -> fake
                    AppEnvironment.REMOTE_LOCALHOST -> remote
                }

        override suspend fun submit(application: LoanApplication): ApplicationReceipt = current.submit(application)
    }

@Singleton
class SwitchingOutboxDelivery
    @Inject
    constructor(
        private val fake: FakeOutboxDelivery,
        private val remote: RetrofitOutboxDelivery,
        private val environment: EnvironmentProvider,
    ) : OutboxDelivery {
        override suspend fun deliver(operation: OutboxOperation) {
            val current =
                when (environment.environment.value) {
                    AppEnvironment.FAKE_IN_PROCESS -> fake
                    AppEnvironment.REMOTE_LOCALHOST -> remote
                }
            current.deliver(operation)
        }
    }
