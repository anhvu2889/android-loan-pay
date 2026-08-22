package com.anhvu.loanpay.data.security

import android.content.Context
import android.util.Base64
import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.repository.SessionToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SessionStore backed by Keystore-encrypted SharedPreferences.
 *
 * FINTECH: the token VALUE is ciphertext at rest; only the Keystore key —
 * which never leaves hardware — can read it back. The expiry timestamp is
 * stored in the clear because it is not a secret. // VS-IOS: the Keychain
 * handles both encryption and storage as one API; Android splits them into
 * Keystore (keys) + your own storage (ciphertext).
 */
@Singleton
class KeystoreSessionStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val cipher: KeystoreCipher,
        private val logoutSweep: LogoutSweep,
    ) : SessionStore {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private val tokenFlow = MutableStateFlow(readToken())

        override val token: Flow<SessionToken?> = tokenFlow

        override suspend fun save(token: SessionToken) {
            val encrypted = cipher.encrypt(token.value.encodeToByteArray())
            // FINTECH: the refresh token can mint whole sessions, so it gets
            // the same at-rest treatment as the access token — its own IV,
            // same non-exportable Keystore key.
            val encryptedRefresh = token.refreshValue?.let { cipher.encrypt(it.encodeToByteArray()) }
            val editor =
                prefs
                    .edit()
                    .putString(KEY_IV, Base64.encodeToString(encrypted.iv, Base64.NO_WRAP))
                    .putString(KEY_CIPHERTEXT, Base64.encodeToString(encrypted.ciphertext, Base64.NO_WRAP))
                    .putLong(KEY_EXPIRES_AT, token.expiresAt.toEpochMilli())
            if (encryptedRefresh != null) {
                editor
                    .putString(KEY_REFRESH_IV, Base64.encodeToString(encryptedRefresh.iv, Base64.NO_WRAP))
                    .putString(
                        KEY_REFRESH_CIPHERTEXT,
                        Base64.encodeToString(encryptedRefresh.ciphertext, Base64.NO_WRAP),
                    )
            } else {
                editor.remove(KEY_REFRESH_IV).remove(KEY_REFRESH_CIPHERTEXT)
            }
            editor.apply()
            tokenFlow.value = token
        }

        override suspend fun clearToken() {
            prefs.edit().clear().apply()
            tokenFlow.value = null
        }

        override suspend fun clearAll() {
            // FINTECH: the logout sweep — token, cached loans (PII) and queued
            // outbox operations all belong to the departing user, wiped in one
            // call so no call site can forget a tier.
            clearToken()
            logoutSweep.wipeUserData()
        }

        private fun readToken(): SessionToken? {
            val iv = prefs.getString(KEY_IV, null)
            val ciphertext = prefs.getString(KEY_CIPHERTEXT, null)
            if (iv == null || ciphertext == null) return null
            val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
            return runCatching {
                val plaintext =
                    cipher.decrypt(
                        EncryptedPayload(
                            iv = Base64.decode(iv, Base64.NO_WRAP),
                            ciphertext = Base64.decode(ciphertext, Base64.NO_WRAP),
                        ),
                    )
                SessionToken(
                    value = plaintext.decodeToString(),
                    expiresAt = Instant.ofEpochMilli(expiresAt),
                    refreshValue = readRefreshValue(),
                )
            }.getOrNull() // An undecryptable token (key rotated, backup restore) is just "logged out".
        }

        private fun readRefreshValue(): String? {
            val iv = prefs.getString(KEY_REFRESH_IV, null) ?: return null
            val ciphertext = prefs.getString(KEY_REFRESH_CIPHERTEXT, null) ?: return null
            // An undecryptable refresh token degrades to "no recovery path" —
            // the access token still works until it expires.
            return runCatching {
                cipher
                    .decrypt(
                        EncryptedPayload(
                            iv = Base64.decode(iv, Base64.NO_WRAP),
                            ciphertext = Base64.decode(ciphertext, Base64.NO_WRAP),
                        ),
                    ).decodeToString()
            }.getOrNull()
        }

        private companion object {
            const val PREFS_NAME = "loanpay_session"
            const val KEY_IV = "token_iv"
            const val KEY_CIPHERTEXT = "token_ciphertext"
            const val KEY_EXPIRES_AT = "token_expires_at"
            const val KEY_REFRESH_IV = "refresh_token_iv"
            const val KEY_REFRESH_CIPHERTEXT = "refresh_token_ciphertext"
        }
    }
