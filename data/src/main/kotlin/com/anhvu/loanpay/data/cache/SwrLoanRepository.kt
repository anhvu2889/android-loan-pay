package com.anhvu.loanpay.data.cache

import com.anhvu.loanpay.domain.cache.Origin
import com.anhvu.loanpay.domain.cache.Snapshot
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.repository.LoanSnapshots
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The stale-while-revalidate DECORATOR: LoanSnapshots implemented over the
 * conditional read seam plus a cache. The network repository doesn't know
 * it's being cached; the ViewModel doesn't know where snapshots come from —
 * the decorator is the only place both truths meet.
 * // VS-IOS: the iOS twin decorates its repository protocol identically; the
 * pattern survives translation untouched.
 */
@Singleton
class SwrLoanRepository
    @Inject
    constructor(
        private val network: ConditionalLoanReads,
        private val cache: LoanCache,
        private val clock: AppClock,
        private val logger: AppLogger,
    ) : LoanSnapshots {
        override fun firstPage(): Flow<Snapshot<Page<Loan>>> =
            swr(
                readCache = { cache.readFirstPage() },
                fetch = { etag -> network.firstPage(ifNoneMatch = etag) },
                writeCache = { page, etag -> cache.writeFirstPage(page, clock.now(), etag) },
                touchCache = { cache.touchFirstPage(clock.now()) },
            )

        override fun loan(id: LoanId): Flow<Snapshot<Loan>> =
            swr(
                readCache = { cache.readLoan(id) },
                fetch = { etag -> network.loan(id, ifNoneMatch = etag) },
                writeCache = { loan, etag -> cache.writeLoan(loan, clock.now(), etag) },
                touchCache = { cache.touchLoan(id, clock.now()) },
            )

        override suspend fun invalidate() {
            cache.clear()
        }

        /**
         * KOTLIN: a cold flow — the SWR sequence runs per COLLECTION, so every
         * screen entry re-checks the cache and re-fetches. Nothing here is hot
         * state; the freshest truth lives on the server.
         */
        private fun <T> swr(
            readCache: suspend () -> CacheEntry<T>?,
            fetch: suspend (String?) -> ConditionalResult<T>,
            writeCache: suspend (T, String?) -> Unit,
            touchCache: suspend () -> Unit,
        ): Flow<Snapshot<T>> =
            flow {
                val cached = readCache()
                if (cached != null) {
                    emit(Snapshot(cached.value, Origin.Cache(cached.storedAt)))
                }
                try {
                    // The cached entry's validator rides as If-None-Match; a
                    // cache miss (or a validator-less entry) degrades to a
                    // plain fetch.
                    when (val result = fetch(cached?.etag)) {
                        is ConditionalResult.Changed -> {
                            writeCache(result.value, result.etag)
                            emit(Snapshot(result.value, Origin.Network))
                        }
                        ConditionalResult.NotModified -> {
                            // WHY: 304 — the server confirmed the bytes we
                            // already hold. Freshness advances, no body was
                            // shipped, the serializer never ran, and the flow
                            // emits nothing new: the cached emission above IS
                            // the current truth.
                            touchCache()
                        }
                    }
                } catch (error: DomainError) {
                    // WHY: stale-if-error. With a cached emission already out,
                    // an error screen would REPLACE data with noise; without
                    // one, the error is all we have and the caller handles it.
                    if (cached == null) throw error
                    logger.warn(
                        LogCategory.NETWORK,
                        "refresh failed, serving stale: ${error.javaClass.simpleName}",
                    )
                }
            }
    }
