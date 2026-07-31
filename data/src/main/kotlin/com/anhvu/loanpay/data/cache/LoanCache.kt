package com.anhvu.loanpay.data.cache

import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import java.time.Instant

/**
 * Timestamped storage for the loan book's read paths. Implementations are
 * tiered: an in-memory map answers repeat reads, a persistent file survives
 * process death.
 */
interface LoanCache {
    suspend fun readFirstPage(): CacheEntry<Page<Loan>>?

    suspend fun writeFirstPage(
        page: Page<Loan>,
        storedAt: Instant,
    )

    suspend fun readLoan(id: LoanId): CacheEntry<Loan>?

    suspend fun writeLoan(
        loan: Loan,
        storedAt: Instant,
    )

    /** FINTECH: cached loans are PII — the logout sweep calls this. */
    suspend fun clear()
}

data class CacheEntry<T>(
    val value: T,
    val storedAt: Instant,
)
