package com.anhvu.loanpay.data.cache

import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.money.Money
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

class TwoTierLoanCacheTest {
    private val usd = Currency.getInstance("USD")

    private fun loan(id: String): Loan =
        Loan(
            id = LoanId(id),
            customerName = "Test",
            deviceModel = "Device",
            deviceImageUrl = null,
            principal = Money.of("100.00", usd),
            outstanding = Money.of("50.00", usd),
            status = LoanStatus.ACTIVE,
            startDate = LocalDate.of(2026, 1, 1),
            installments = emptyList(),
        )

    /** Spy persistent tier — counts reads so "memory hit skips disk" is assertable. */
    private class SpyPersistentCache : LoanCache {
        var firstPage: CacheEntry<Page<Loan>>? = null
        val loans = mutableMapOf<LoanId, CacheEntry<Loan>>()
        var firstPageReads = 0
        var loanReads = 0
        var clears = 0

        override suspend fun readFirstPage(): CacheEntry<Page<Loan>>? {
            firstPageReads++
            return firstPage
        }

        override suspend fun writeFirstPage(
            page: Page<Loan>,
            storedAt: Instant,
            etag: String?,
        ) {
            firstPage = CacheEntry(page, storedAt, etag)
        }

        override suspend fun readLoan(id: LoanId): CacheEntry<Loan>? {
            loanReads++
            return loans[id]
        }

        override suspend fun writeLoan(
            loan: Loan,
            storedAt: Instant,
            etag: String?,
        ) {
            loans[loan.id] = CacheEntry(loan, storedAt, etag)
        }

        override suspend fun touchFirstPage(freshAt: Instant) {
            firstPage = firstPage?.copy(storedAt = freshAt)
        }

        override suspend fun touchLoan(
            id: LoanId,
            freshAt: Instant,
        ) {
            loans[id]?.let { loans[id] = it.copy(storedAt = freshAt) }
        }

        override suspend fun clear() {
            clears++
            firstPage = null
            loans.clear()
        }
    }

    private val disk = SpyPersistentCache()
    private val cache = TwoTierLoanCache(disk)
    private val now = Instant.parse("2026-07-30T12:00:00Z")
    private val page = Page(items = listOf(loan("loan-1")), index = 0, isLast = true)

    @Test
    fun `a memory hit never touches the disk`() =
        runTest {
            cache.writeFirstPage(page, now)

            repeat(3) { cache.readFirstPage() }

            // Writes went to both tiers, but every read was answered from
            // memory — zero disk reads.
            assertEquals(0, disk.firstPageReads)
        }

    @Test
    fun `a cold start reads the persistent store and warms memory`() =
        runTest {
            // Simulate a previous process: data only on disk.
            disk.firstPage = CacheEntry(page, now)

            val first = cache.readFirstPage()
            val second = cache.readFirstPage()

            assertEquals(page, first!!.value)
            assertEquals(page, second!!.value)
            // Disk was consulted exactly ONCE; the second read hit memory.
            assertEquals(1, disk.firstPageReads)
        }

    @Test
    fun `per-loan reads follow the same tiering`() =
        runTest {
            disk.loans[LoanId("loan-1")] = CacheEntry(loan("loan-1"), now)

            cache.readLoan(LoanId("loan-1"))
            cache.readLoan(LoanId("loan-1"))

            assertEquals(1, disk.loanReads)
        }

    @Test
    fun `touch re-dates both tiers and keeps the validator`() =
        runTest {
            val later = now.plusSeconds(300)
            cache.writeFirstPage(page, now, etag = "W/\"v1\"")

            cache.touchFirstPage(later)

            val memory = cache.readFirstPage()!!
            assertEquals(later, memory.storedAt)
            assertEquals("W/\"v1\"", memory.etag)
            assertEquals(later, disk.firstPage!!.storedAt)
        }

    @Test
    fun `clear wipes both tiers`() =
        runTest {
            cache.writeFirstPage(page, now)

            cache.clear()

            assertEquals(1, disk.clears)
            assertNull(cache.readFirstPage())
        }
}
