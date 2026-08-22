package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.data.cache.ConditionalLoanReads
import com.anhvu.loanpay.data.cache.ConditionalResult
import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.model.PageRequest
import com.anhvu.loanpay.domain.repository.LoanRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FakeLoanRepository
    @Inject
    constructor(
        private val gateway: FakeGateway,
        private val errorMapper: ErrorMapper,
    ) : LoanRepository,
        ConditionalLoanReads {
        override suspend fun loans(page: PageRequest): Page<Loan> =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOANS) { slice(page) }
            }

        override suspend fun loan(id: LoanId): Loan =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOAN_DETAIL) {
                    FakeSeed.loan(id) ?: throw DomainError.NotFound
                }
            }

        override suspend fun firstPage(ifNoneMatch: String?): ConditionalResult<Page<Loan>> =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOANS) {
                    conditional(slice(PageRequest.first), ifNoneMatch)
                }
            }

        override suspend fun loan(
            id: LoanId,
            ifNoneMatch: String?,
        ): ConditionalResult<Loan> =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOAN_DETAIL) {
                    conditional(FakeSeed.loan(id) ?: throw DomainError.NotFound, ifNoneMatch)
                }
            }

        private fun slice(page: PageRequest): Page<Loan> {
            val from = (page.index * page.size).coerceAtMost(FakeSeed.loans.size)
            val to = (from + page.size).coerceAtMost(FakeSeed.loans.size)
            return Page(
                items = FakeSeed.loans.subList(from, to),
                index = page.index,
                isLast = to == FakeSeed.loans.size,
            )
        }

        /**
         * The fake serves ETag/304 the way a real server would: the validator
         * is derived from the CONTENT, so it holds exactly as long as the
         * bytes it names.
         */
        private fun <T> conditional(
            value: T,
            ifNoneMatch: String?,
        ): ConditionalResult<T> {
            val etag = "W/\"fake-${value.hashCode()}\""
            return if (etag == ifNoneMatch) {
                ConditionalResult.NotModified
            } else {
                ConditionalResult.Changed(value, etag)
            }
        }

        override suspend fun search(query: String): List<Loan> =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.SEARCH) {
                    val needle = query.trim()
                    if (needle.isEmpty()) {
                        emptyList()
                    } else {
                        FakeSeed.loans.filter {
                            it.deviceModel.contains(needle, ignoreCase = true) ||
                                it.customerName.contains(needle, ignoreCase = true)
                        }
                    }
                }
            }
    }
