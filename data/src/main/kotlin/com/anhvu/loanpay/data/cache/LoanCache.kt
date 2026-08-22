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
        etag: String? = null,
    )

    suspend fun readLoan(id: LoanId): CacheEntry<Loan>?

    suspend fun writeLoan(
        loan: Loan,
        storedAt: Instant,
        etag: String? = null,
    )

    /**
     * Re-dates an entry after a 304: the server confirmed the cached bytes
     * are current, so freshness advances WITHOUT a new value passing through
     * mapper or serializer. A miss is a no-op.
     */
    suspend fun touchFirstPage(freshAt: Instant)

    suspend fun touchLoan(
        id: LoanId,
        freshAt: Instant,
    )

    /** FINTECH: cached loans are PII — the logout sweep calls this. */
    suspend fun clear()
}

/**
 * [etag] is the server's validator for exactly these bytes, stored beside
 * the entry so the next revalidation can ask "has THIS changed?" instead of
 * re-shipping the loan book.
 */
data class CacheEntry<T>(
    val value: T,
    val storedAt: Instant,
    val etag: String? = null,
)
