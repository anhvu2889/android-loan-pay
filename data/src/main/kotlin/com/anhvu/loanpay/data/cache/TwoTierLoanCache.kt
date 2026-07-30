package com.anhvu.loanpay.data.cache

import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import java.time.Instant

/**
 * Memory in front of the persistent store.
 *
 * WHY two tiers: the memory map makes repeat reads free within a process;
 * the disk file remains the COLD-START source of truth after process death.
 * Reads fill the memory tier from disk; writes go to both; clear wipes both.
 * FINTECH: the memory tier also means the DECRYPTED cache (once the file is
 * encrypted) is materialized once per process, not once per read.
 *
 * KOTLIN: constructed by the DI module (not @Inject) so the persistent tier
 * stays an interface — tests hand it a spy.
 */
class TwoTierLoanCache(
    private val persistent: LoanCache,
) : LoanCache {
    private var memoryFirstPage: CacheEntry<Page<Loan>>? = null
    private val memoryLoans = mutableMapOf<LoanId, CacheEntry<Loan>>()

    override suspend fun readFirstPage(): CacheEntry<Page<Loan>>? {
        memoryFirstPage?.let { return it }
        return persistent.readFirstPage()?.also { memoryFirstPage = it }
    }

    override suspend fun writeFirstPage(
        page: Page<Loan>,
        storedAt: Instant,
    ) {
        memoryFirstPage = CacheEntry(page, storedAt)
        persistent.writeFirstPage(page, storedAt)
    }

    override suspend fun readLoan(id: LoanId): CacheEntry<Loan>? {
        memoryLoans[id]?.let { return it }
        return persistent.readLoan(id)?.also { memoryLoans[id] = it }
    }

    override suspend fun writeLoan(
        loan: Loan,
        storedAt: Instant,
    ) {
        memoryLoans[loan.id] = CacheEntry(loan, storedAt)
        persistent.writeLoan(loan, storedAt)
    }

    override suspend fun clear() {
        memoryFirstPage = null
        memoryLoans.clear()
        persistent.clear()
    }
}
