package com.anhvu.loanpay.data.security

import com.anhvu.loanpay.data.cache.CacheEntry
import com.anhvu.loanpay.data.cache.LoanCache
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.outbox.Outbox
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.outbox.OutboxOperationId
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class LogoutSweepTest {
    private class CountingCache : LoanCache {
        var clears = 0

        override suspend fun readFirstPage(): CacheEntry<Page<Loan>>? = null

        override suspend fun writeFirstPage(
            page: Page<Loan>,
            storedAt: Instant,
            etag: String?,
        ) = Unit

        override suspend fun readLoan(id: LoanId): CacheEntry<Loan>? = null

        override suspend fun writeLoan(
            loan: Loan,
            storedAt: Instant,
            etag: String?,
        ) = Unit

        override suspend fun touchFirstPage(freshAt: Instant) = Unit

        override suspend fun touchLoan(
            id: LoanId,
            freshAt: Instant,
        ) = Unit

        override suspend fun clear() {
            clears++
        }
    }

    private class CountingOutbox : Outbox {
        var clears = 0

        override suspend fun enqueue(payload: OutboxPayload): OutboxOperation = error("unused")

        override fun operations(): Flow<List<OutboxOperation>> = MutableStateFlow(emptyList())

        override suspend fun retry(id: OutboxOperationId) = Unit

        override suspend fun drain() = Unit

        override suspend fun clear() {
            clears++
        }
    }

    @Test
    fun `the sweep wipes cache and outbox in one call`() =
        runTest {
            val cache = CountingCache()
            val outbox = CountingOutbox()
            val sweep = LogoutSweep(cache) { outbox }

            sweep.wipeUserData()

            // FINTECH: the logout sweep — every user-data tier, one call.
            // (The token tier is asserted at the SessionManager level; its
            // Keystore-bound implementation cannot run on the JVM.)
            assertEquals(1, cache.clears)
            assertEquals(1, outbox.clears)
        }
}
