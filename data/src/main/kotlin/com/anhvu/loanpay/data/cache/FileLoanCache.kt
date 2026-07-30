package com.anhvu.loanpay.data.cache

import android.content.Context
import com.anhvu.loanpay.data.dto.LoanDto
import com.anhvu.loanpay.data.mapper.toDomain
import com.anhvu.loanpay.data.mapper.toDto
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persistent tier: one JSON file of wire-shape DTOs in app-private storage.
 *
 * WHY a file, not Room: the cache holds exactly two shapes (the first page,
 * loans by id) read and written whole. A database earns its migration
 * machinery when there are queries; a snapshot has none. The security layer
 * upgrades this file to EncryptedFile without touching callers.
 */
@Singleton
class FileLoanCache
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : LoanCache {
        private val file = File(context.filesDir, FILE_NAME)
        private val json = Json { ignoreUnknownKeys = true }

        override suspend fun readFirstPage(): CacheEntry<Page<Loan>>? {
            val store = readStore() ?: return null
            val page = store.firstPage ?: return null
            return runCatching {
                CacheEntry(
                    value =
                        Page(
                            items = page.loans.map { it.toDomain() },
                            index = 0,
                            isLast = page.isLast,
                        ),
                    storedAt = Instant.ofEpochMilli(page.storedAtEpochMillis),
                )
            }.getOrNull() // A corrupt cache is a cache MISS, never a crash.
        }

        override suspend fun writeFirstPage(
            page: Page<Loan>,
            storedAt: Instant,
        ) {
            val store = readStore() ?: CacheStore()
            writeStore(
                store.copy(
                    firstPage =
                        CachedPage(
                            loans = page.items.map { it.toDto() },
                            isLast = page.isLast,
                            storedAtEpochMillis = storedAt.toEpochMilli(),
                        ),
                ),
            )
        }

        override suspend fun readLoan(id: LoanId): CacheEntry<Loan>? {
            val cached = readStore()?.loans?.get(id.value) ?: return null
            return runCatching {
                CacheEntry(
                    value = cached.loan.toDomain(),
                    storedAt = Instant.ofEpochMilli(cached.storedAtEpochMillis),
                )
            }.getOrNull()
        }

        override suspend fun writeLoan(
            loan: Loan,
            storedAt: Instant,
        ) {
            val store = readStore() ?: CacheStore()
            writeStore(
                store.copy(
                    loans =
                        store.loans +
                            (
                                loan.id.value to
                                    CachedLoan(
                                        loan = loan.toDto(),
                                        storedAtEpochMillis = storedAt.toEpochMilli(),
                                    )
                            ),
                ),
            )
        }

        override suspend fun clear() {
            withContext(Dispatchers.IO) {
                file.delete()
            }
        }

        private suspend fun readStore(): CacheStore? =
            withContext(Dispatchers.IO) {
                if (!file.exists()) return@withContext null
                runCatching { json.decodeFromString<CacheStore>(file.readText()) }.getOrNull()
            }

        private suspend fun writeStore(store: CacheStore) {
            withContext(Dispatchers.IO) {
                file.writeText(json.encodeToString(CacheStore.serializer(), store))
            }
        }

        private companion object {
            const val FILE_NAME = "loan_cache.json"
        }
    }

@Serializable
internal data class CacheStore(
    val firstPage: CachedPage? = null,
    val loans: Map<String, CachedLoan> = emptyMap(),
)

@Serializable
internal data class CachedPage(
    val loans: List<LoanDto>,
    val isLast: Boolean,
    val storedAtEpochMillis: Long,
)

@Serializable
internal data class CachedLoan(
    val loan: LoanDto,
    val storedAtEpochMillis: Long,
)
