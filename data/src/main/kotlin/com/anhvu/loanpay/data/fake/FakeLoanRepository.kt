package com.anhvu.loanpay.data.fake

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
    ) : LoanRepository {
        override suspend fun loans(page: PageRequest): Page<Loan> =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOANS) {
                    val from = (page.index * page.size).coerceAtMost(FakeSeed.loans.size)
                    val to = (from + page.size).coerceAtMost(FakeSeed.loans.size)
                    Page(
                        items = FakeSeed.loans.subList(from, to),
                        index = page.index,
                        isLast = to == FakeSeed.loans.size,
                    )
                }
            }

        override suspend fun loan(id: LoanId): Loan =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOAN_DETAIL) {
                    FakeSeed.loan(id) ?: throw DomainError.NotFound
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
