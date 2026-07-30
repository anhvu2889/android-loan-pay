package com.anhvu.loanpay.domain.repository

import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.model.PageRequest

/**
 * ARCH: the seam between features and the outside world. Implementations
 * (fake, Retrofit, caching decorator) live in :data and throw DomainError
 * exclusively — a ViewModel can `catch (e: DomainError)` and be provably
 * exhaustive about failure handling.
 */
interface LoanRepository {
    suspend fun loans(page: PageRequest): Page<Loan>

    suspend fun loan(id: LoanId): Loan

    suspend fun search(query: String): List<Loan>
}
