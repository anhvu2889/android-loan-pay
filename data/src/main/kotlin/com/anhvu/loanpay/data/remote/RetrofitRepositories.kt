package com.anhvu.loanpay.data.remote

import com.anhvu.loanpay.data.cache.ConditionalLoanReads
import com.anhvu.loanpay.data.cache.ConditionalResult
import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.data.mapper.toDomain
import com.anhvu.loanpay.data.outbox.OutboxDelivery
import com.anhvu.loanpay.data.payment.FeePolicy
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanApplication
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.model.PageRequest
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.payment.PaymentReceipt
import com.anhvu.loanpay.domain.payment.PaymentRequest
import com.anhvu.loanpay.domain.repository.ApplicationReceipt
import com.anhvu.loanpay.domain.repository.LoanApplicationRepository
import com.anhvu.loanpay.domain.repository.LoanRepository
import com.anhvu.loanpay.domain.repository.PaymentRepository
import com.anhvu.loanpay.domain.time.AppClock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * LoanRepository over json-server. Pages and search slice/filter the full
 * collection client-side (see LoanPayApi's WHY); every failure funnels
 * through the one ErrorMapper.
 */
@Singleton
class RetrofitLoanRepository
    @Inject
    constructor(
        private val api: LoanPayApi,
        private val errorMapper: ErrorMapper,
    ) : LoanRepository,
        ConditionalLoanReads {
        override suspend fun loans(page: PageRequest): Page<Loan> =
            mappingErrors(errorMapper) {
                val all = api.loans().map { it.toDomain() }
                val from = (page.index * page.size).coerceAtMost(all.size)
                val to = (from + page.size).coerceAtMost(all.size)
                Page(items = all.subList(from, to), index = page.index, isLast = to == all.size)
            }

        override suspend fun loan(id: LoanId): Loan =
            mappingErrors(errorMapper) {
                api.loan(id.value).toDomain()
            }

        override suspend fun firstPage(ifNoneMatch: String?): ConditionalResult<Page<Loan>> =
            mappingErrors(errorMapper) {
                conditional(api.loansIfChanged(ifNoneMatch)) { dtos ->
                    val all = dtos.map { it.toDomain() }
                    val to = PageRequest.first.size.coerceAtMost(all.size)
                    Page(items = all.subList(0, to), index = 0, isLast = to == all.size)
                }
            }

        override suspend fun loan(
            id: LoanId,
            ifNoneMatch: String?,
        ): ConditionalResult<Loan> =
            mappingErrors(errorMapper) {
                conditional(api.loanIfChanged(id.value, ifNoneMatch)) { it.toDomain() }
            }

        /**
         * Status gating by hand, because Response<T> opts out of Retrofit's:
         * 304 short-circuits BEFORE any body handling (there is none), a
         * non-2xx becomes the same HttpException the plain path throws, and
         * only a real 2xx body reaches the mapper.
         */
        @Suppress("MagicNumber")
        private fun <D, T> conditional(
            response: retrofit2.Response<D>,
            map: (D) -> T,
        ): ConditionalResult<T> =
            when {
                response.code() == 304 -> ConditionalResult.NotModified
                !response.isSuccessful -> throw retrofit2.HttpException(response)
                else ->
                    ConditionalResult.Changed(
                        value = map(requireNotNull(response.body())),
                        etag = response.headers()["ETag"],
                    )
            }

        override suspend fun search(query: String): List<Loan> =
            mappingErrors(errorMapper) {
                val needle = query.trim()
                if (needle.isEmpty()) {
                    emptyList()
                } else {
                    api.loans().map { it.toDomain() }.filter {
                        it.deviceModel.contains(needle, ignoreCase = true) ||
                            it.customerName.contains(needle, ignoreCase = true)
                    }
                }
            }
    }

@Singleton
class RetrofitPaymentRepository
    @Inject
    constructor(
        private val api: LoanPayApi,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : PaymentRepository {
        override suspend fun paymentMethods(): List<PaymentMethod> =
            mappingErrors(errorMapper) {
                api.paymentMethods().map { it.toDomain() }
            }

        override suspend fun feeQuote(
            loanId: LoanId,
            amount: Money,
        ): Money = FeePolicy.quote(amount)

        override suspend fun submit(request: PaymentRequest): PaymentReceipt =
            mappingErrors(errorMapper) {
                val response =
                    api.submitPayment(
                        idempotencyKey = request.idempotencyKey.value,
                        request =
                            PaymentRequestDto(
                                loanId = request.loanId.value,
                                methodId = request.methodId.value,
                                amount = request.amount.amount.toPlainString(),
                                currency = request.amount.currency.currencyCode,
                            ),
                    )
                PaymentReceipt(
                    receiptId = response.id ?: throw DomainError.InvalidData(keyPath = "payment.id"),
                    amount = request.amount,
                    paidAt = clock.now(),
                )
            }
    }

@Singleton
class RetrofitLoanApplicationRepository
    @Inject
    constructor(
        private val api: LoanPayApi,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : LoanApplicationRepository {
        override suspend fun submit(application: LoanApplication): ApplicationReceipt =
            mappingErrors(errorMapper) {
                val response =
                    api.submitApplication(
                        ApplicationRequestDto(
                            fullName = application.fullName,
                            nationalId = application.nationalId,
                            phoneNumber = application.phoneNumber,
                            deviceModel = application.deviceModel,
                            requestedAmount = application.requestedAmount.amount.toPlainString(),
                            currency = application.requestedAmount.currency.currencyCode,
                            termMonths = application.termMonths,
                        ),
                    )
                ApplicationReceipt(
                    applicationId = response.id ?: UUID.randomUUID().toString(),
                    submittedAt = clock.now(),
                )
            }
    }

/** Outbox delivery over the wire — the persisted key becomes the header. */
@Singleton
class RetrofitOutboxDelivery
    @Inject
    constructor(
        private val api: LoanPayApi,
        private val errorMapper: ErrorMapper,
    ) : OutboxDelivery {
        override suspend fun deliver(operation: OutboxOperation) {
            val callback = operation.payload as OutboxPayload.SupportCallbackRequest
            mappingErrors(errorMapper) {
                api.submitSupportCallback(
                    idempotencyKey = operation.idempotencyKey.value,
                    request = SupportCallbackDto(topic = callback.topic, phoneNumber = callback.phoneNumber),
                )
            }
        }
    }
