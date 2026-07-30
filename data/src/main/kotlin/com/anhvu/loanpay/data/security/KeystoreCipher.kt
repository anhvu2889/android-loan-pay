package com.anhvu.loanpay.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AES/GCM encryption with a key that lives in the Android Keystore.
 *
 * FINTECH: the key is generated INSIDE the hardware-backed keystore and is
 * non-exportable by construction — no API exists to read it back, so a
 * compromised process can use the key while the app runs but can never
 * exfiltrate it. // VS-IOS: the Keychain equivalent is
 * kSecAttrAccessibleWhenUnlockedThisDeviceOnly — device-only, never in
 * backups; Keystore keys are device-only by nature.
 */
@Singleton
class KeystoreCipher
    @Inject
    constructor() {
        fun encrypt(plaintext: ByteArray): EncryptedPayload {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, obtainKey())
            return EncryptedPayload(iv = cipher.iv, ciphertext = cipher.doFinal(plaintext))
        }

        fun decrypt(payload: EncryptedPayload): ByteArray {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, obtainKey(), GCMParameterSpec(GCM_TAG_BITS, payload.iv))
            return cipher.doFinal(payload.ciphertext)
        }

        private fun obtainKey(): SecretKey {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec
                    .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    // WHY: not auth-bound (setUserAuthenticationRequired) — the
                    // app gates with BiometricPrompt at the SESSION level instead
                    // of per-operation. The trade-off (usability vs per-use auth)
                    // is documented in SECURITY.md.
                    .build(),
            )
            return generator.generateKey()
        }

        private companion object {
            const val ANDROID_KEYSTORE = "AndroidKeyStore"
            const val KEY_ALIAS = "loanpay_session_key"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val GCM_TAG_BITS = 128
        }
    }

class EncryptedPayload(
    val iv: ByteArray,
    val ciphertext: ByteArray,
)
