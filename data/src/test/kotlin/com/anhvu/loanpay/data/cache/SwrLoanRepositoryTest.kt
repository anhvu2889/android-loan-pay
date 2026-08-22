package com.anhvu.loanpay.data.cache

import app.cash.turbine.test
import com.anhvu.loanpay.domain.cache.Origin
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.money.Money
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

class SwrLoanRepositoryTest {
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

    private class InMemoryCache : LoanCache {
        var firstPage: CacheEntry<Page<Loan>>? = null
        val loans = mutableMapOf<LoanId, CacheEntry<Loan>>()
        var cleared = 0
        var touches = 0

        override suspend fun readFirstPage() = firstPage

        override suspend fun writeFirstPage(
            page: Page<Loan>,
            storedAt: Instant,
            etag: String?,
        ) {
            firstPage = CacheEntry(page, storedAt, etag)
        }

        override suspend fun readLoan(id: LoanId) = loans[id]

        override suspend fun writeLoan(
            loan: Loan,
            storedAt: Instant,
            etag: String?,
        ) {
            loans[loan.id] = CacheEntry(loan, storedAt, etag)
        }

        override suspend fun touchFirstPage(freshAt: Instant) {
            touches++
            firstPage = firstPage?.copy(storedAt = freshAt)
        }

        override suspend fun touchLoan(
            id: LoanId,
            freshAt: Instant,
        ) {
            touches++
            loans[id]?.let { loans[id] = it.copy(storedAt = freshAt) }
        }

        override suspend fun clear() {
            cleared++
            firstPage = null
            loans.clear()
        }
    }

    /**
     * The conditional read seam, scripted: [matchEtag] is the validator the
     * "server" currently honors — presenting it earns a NotModified, anything
     * else ships [page] tagged with [servedEtag].
     */
    private class ScriptedNetwork : ConditionalLoanReads {
        var page: Page<Loan>? = null
        var failWith: DomainError? = null
        var matchEtag: String? = null
        var servedEtag: String? = null
        val receivedValidators = mutableListOf<String?>()

        override suspend fun firstPage(ifNoneMatch: String?): ConditionalResult<Page<Loan>> {
            failWith?.let { throw it }
            receivedValidators += ifNoneMatch
            if (matchEtag != null && ifNoneMatch == matchEtag) return ConditionalResult.NotModified
            return ConditionalResult.Changed(requireNotNull(page), servedEtag)
        }

        override suspend fun loan(
            id: LoanId,
            ifNoneMatch: String?,
        ): ConditionalResult<Loan> {
            failWith?.let { throw it }
            receivedValidators += ifNoneMatch
            if (matchEtag != null && ifNoneMatch == matchEtag) return ConditionalResult.NotModified
            return ConditionalResult.Changed(requireNotNull(page).items.first { it.id == id }, servedEtag)
        }
    }

    private object SilentLogger : AppLogger {
        override fun debug(
            category: LogCategory,
            message: String,
        ) = Unit

        override fun warn(
            category: LogCategory,
            message: String,
        ) = Unit

        override fun error(
            category: LogCategory,
            message: String,
            throwable: Throwable?,
        ) = Unit
    }

    private val cache = InMemoryCache()
    private val network = ScriptedNetwork()
    private val now = Instant.parse("2026-07-30T12:00:00Z")
    private val swr = SwrLoanRepository(network, cache, { now }, SilentLogger)

    private val freshPage = Page(items = listOf(loan("loan-1")), index = 0, isLast = true)
    private val cachedPage = Page(items = listOf(loan("loan-cached")), index = 0, isLast = true)

    // FINTECH/ARCH: the four-way matrix — cache hit/miss × network ok/fail —
    // is the complete behavior space of the decorator, and each cell has a
    // distinct correct answer.

    @Test
    fun `cache hit, network ok — stale then fresh, cache rewritten`() =
        runTest {
            cache.firstPage = CacheEntry(cachedPage, now.minusSeconds(600))
            network.page = freshPage

            swr.firstPage().test {
                val stale = awaitItem()
                assertTrue(stale.origin is Origin.Cache)
                assertEquals(
                    "loan-cached",
                    stale.value.items
                        .single()
                        .id.value,
                )

                val fresh = awaitItem()
                assertEquals(Origin.Network, fresh.origin)
                assertEquals(
                    "loan-1",
                    fresh.value.items
                        .single()
                        .id.value,
                )
                awaitComplete()
            }
            assertEquals(
                "loan-1",
                cache.firstPage!!
                    .value.items
                    .single()
                    .id.value,
            )
            assertEquals(now, cache.firstPage!!.storedAt)
        }

    @Test
    fun `cache miss, network ok — single fresh emission`() =
        runTest {
            network.page = freshPage

            swr.firstPage().test {
                assertEquals(Origin.Network, awaitItem().origin)
                awaitComplete()
            }
        }

    @Test
    fun `cache hit, network fail — stale only, no error`() =
        runTest {
            cache.firstPage = CacheEntry(cachedPage, now.minusSeconds(600))
            network.failWith = DomainError.Offline

            swr.firstPage().test {
                assertTrue(awaitItem().origin is Origin.Cache)
                awaitComplete()
            }
        }

    @Test
    fun `cache miss, network fail — the error propagates`() =
        runTest {
            network.failWith = DomainError.Timeout

            swr.firstPage().test {
                assertEquals(DomainError.Timeout, awaitError())
            }
        }

    @Test
    fun `loan by id follows the same contract`() =
        runTest {
            network.page = freshPage
            cache.loans[LoanId("loan-1")] = CacheEntry(loan("loan-1"), now.minusSeconds(60))

            swr.loan(LoanId("loan-1")).test {
                assertTrue(awaitItem().origin is Origin.Cache)
                assertEquals(Origin.Network, awaitItem().origin)
                awaitComplete()
            }
        }

    // The conditional-GET contract: 304 re-dates, a changed validator
    // re-ships, no validator degrades to a plain fetch.

    @Test
    fun `a 304 advances freshness without a second emission`() =
        runTest {
            cache.firstPage = CacheEntry(cachedPage, now.minusSeconds(600), etag = "W/\"v1\"")
            network.matchEtag = "W/\"v1\""

            swr.firstPage().test {
                // One emission only: the cached value IS current — the 304
                // confirmed it, and nothing new was shipped or re-decoded.
                assertTrue(awaitItem().origin is Origin.Cache)
                awaitComplete()
            }
            assertEquals(listOf<String?>("W/\"v1\""), network.receivedValidators)
            assertEquals(1, cache.touches)
            assertEquals(now, cache.firstPage!!.storedAt)
            assertEquals("W/\"v1\"", cache.firstPage!!.etag)
        }

    @Test
    fun `a changed validator invalidates and re-emits`() =
        runTest {
            cache.firstPage = CacheEntry(cachedPage, now.minusSeconds(600), etag = "W/\"v1\"")
            network.matchEtag = "W/\"v2\"" // the server has moved on
            network.page = freshPage
            network.servedEtag = "W/\"v2\""

            swr.firstPage().test {
                assertTrue(awaitItem().origin is Origin.Cache)
                assertEquals(Origin.Network, awaitItem().origin)
                awaitComplete()
            }
            assertEquals("W/\"v2\"", cache.firstPage!!.etag)
            assertEquals(0, cache.touches)
        }

    @Test
    fun `a validator-less entry degrades to a plain fetch`() =
        runTest {
            cache.firstPage = CacheEntry(cachedPage, now.minusSeconds(600), etag = null)
            network.page = freshPage

            swr.firstPage().test {
                assertTrue(awaitItem().origin is Origin.Cache)
                assertEquals(Origin.Network, awaitItem().origin)
                awaitComplete()
            }
            // No validator was offered — the fetch was unconditional.
            assertEquals(listOf<String?>(null), network.receivedValidators)
        }

    @Test
    fun `invalidate clears every tier so the next read starts from the network`() =
        runTest {
            cache.firstPage = CacheEntry(cachedPage, now)
            network.page = freshPage

            swr.invalidate()

            assertEquals(1, cache.cleared)
            assertNull(cache.firstPage)
            swr.firstPage().test {
                // No cache emission — straight to the network.
                assertEquals(Origin.Network, awaitItem().origin)
                awaitComplete()
            }
        }
}
