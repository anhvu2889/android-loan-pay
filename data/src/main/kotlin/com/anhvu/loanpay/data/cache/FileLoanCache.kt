package com.anhvu.loanpay.data.cache

import android.content.Context
import android.util.Base64
import com.anhvu.loanpay.data.dto.LoanDto
import com.anhvu.loanpay.data.mapper.toDomain
import com.anhvu.loanpay.data.mapper.toDto
import com.anhvu.loanpay.data.security.EncryptedPayload
import com.anhvu.loanpay.data.security.KeystoreCipher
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
 * Persistent tier: one ENCRYPTED JSON file of wire-shape DTOs in app-private
 * storage.
 *
 * WHY a file, not Room: the cache holds exactly two shapes (the first page,
 * loans by id) read and written whole. A database earns its migration
 * machinery when there are queries; a snapshot has none.
 *
 * FINTECH: the plaintext is a loan book — names, balances, device ids — so
 * it is AES/GCM ciphertext at rest under the same Keystore-held key as the
 * session token. WHY not Jetpack EncryptedFile: security-crypto is in
 * maintenance-deprecation and would add a SECOND crypto path; one
 * KeystoreCipher, reviewed once, covers both secrets. The two-tier wrapper
 * means decryption happens once per process, not once per read.
 */
@Singleton
class FileLoanCache
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val cipher: KeystoreCipher,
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
                    etag = page.etag,
                )
            }.getOrNull() // A corrupt cache is a cache MISS, never a crash.
        }

        override suspend fun writeFirstPage(
            page: Page<Loan>,
            storedAt: Instant,
            etag: String?,
        ) {
            val store = readStore() ?: CacheStore()
            writeStore(
                store.copy(
                    firstPage =
                        CachedPage(
                            loans = page.items.map { it.toDto() },
                            isLast = page.isLast,
                            storedAtEpochMillis = storedAt.toEpochMilli(),
                            etag = etag,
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
                    etag = cached.etag,
                )
            }.getOrNull()
        }

        override suspend fun writeLoan(
            loan: Loan,
            storedAt: Instant,
            etag: String?,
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
                                        etag = etag,
                                    )
                            ),
                ),
            )
        }

        override suspend fun touchFirstPage(freshAt: Instant) {
            val store = readStore() ?: return
            val page = store.firstPage ?: return
            // Only the timestamp moves — the cached DTOs are re-encrypted as
            // they are; no response body existed to deserialize.
            writeStore(store.copy(firstPage = page.copy(storedAtEpochMillis = freshAt.toEpochMilli())))
        }

        override suspend fun touchLoan(
            id: LoanId,
            freshAt: Instant,
        ) {
            val store = readStore() ?: return
            val cached = store.loans[id.value] ?: return
            writeStore(
                store.copy(
                    loans = store.loans + (id.value to cached.copy(storedAtEpochMillis = freshAt.toEpochMilli())),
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
                runCatching {
                    val envelope = json.decodeFromString<EncryptedEnvelope>(file.readText())
                    val plaintext =
                        cipher.decrypt(
                            EncryptedPayload(
                                iv = Base64.decode(envelope.iv, Base64.NO_WRAP),
                                ciphertext = Base64.decode(envelope.data, Base64.NO_WRAP),
                            ),
                        )
                    json.decodeFromString<CacheStore>(plaintext.decodeToString())
                }.getOrNull() // Undecryptable (key rotated) or corrupt ⇒ cache miss.
            }

        private suspend fun writeStore(store: CacheStore) {
            withContext(Dispatchers.IO) {
                val plaintext = json.encodeToString(CacheStore.serializer(), store)
                val encrypted = cipher.encrypt(plaintext.encodeToByteArray())
                val envelope =
                    EncryptedEnvelope(
                        iv = Base64.encodeToString(encrypted.iv, Base64.NO_WRAP),
                        data = Base64.encodeToString(encrypted.ciphertext, Base64.NO_WRAP),
                    )
                file.writeText(json.encodeToString(EncryptedEnvelope.serializer(), envelope))
            }
        }

        private companion object {
            const val FILE_NAME = "loan_cache.enc"
        }
    }

@Serializable
internal data class EncryptedEnvelope(
    val iv: String,
    val data: String,
)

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
    /** Defaulted so caches written before validators existed still decode. */
    val etag: String? = null,
)

@Serializable
internal data class CachedLoan(
    val loan: LoanDto,
    val storedAtEpochMillis: Long,
    val etag: String? = null,
)
