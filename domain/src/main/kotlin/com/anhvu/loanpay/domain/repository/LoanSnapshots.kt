package com.anhvu.loanpay.domain.repository

import com.anhvu.loanpay.domain.cache.Snapshot
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import kotlinx.coroutines.flow.Flow

/**
 * Stale-while-revalidate reads over the loan book.
 *
 * ARCH: a separate interface from LoanRepository on purpose — one-shot
 * network reads (pagination, search) stay suspend functions; SWR reads are
 * FLOWS because they deliver up to two values (cache now, network soon).
 * The implementation is a decorator over LoanRepository; callers cannot tell.
 *
 * Contract per collection:
 *  - cache hit → emit Snapshot(Origin.Cache) immediately, then refresh;
 *  - network success → emit Snapshot(Origin.Network) and rewrite the cache;
 *  - network failure WITH a cached emission → complete quietly (stale data
 *    beats an error screen);
 *  - network failure with NO cache → throw the DomainError.
 */
interface LoanSnapshots {
    fun firstPage(): Flow<Snapshot<Page<Loan>>>

    fun loan(id: LoanId): Flow<Snapshot<Loan>>

    /**
     * FINTECH: a successful payment makes every cached balance a LIE — the
     * payment feature calls this so the next read starts from the network.
     */
    suspend fun invalidate()
}
