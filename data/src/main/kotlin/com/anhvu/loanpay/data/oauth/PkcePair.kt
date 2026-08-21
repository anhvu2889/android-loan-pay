package com.anhvu.loanpay.data.oauth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * RFC 7636 (PKCE) pair: a high-entropy verifier the app KEEPS, and the
 * challenge — BASE64URL(SHA256(verifier)) — that travels to /authorize.
 *
 * FINTECH: PKCE exists because the authorization code comes back through a
 * redirect any app on the device could try to claim. A stolen code is
 * worthless without the verifier, and the verifier never leaves the
 * process until the direct token exchange.
 */
class PkcePair private constructor(
    val verifier: String,
    val challenge: String,
) {
    companion object {
        private const val VERIFIER_BYTES = 64

        fun generate(random: SecureRandom): PkcePair {
            val bytes = ByteArray(VERIFIER_BYTES)
            random.nextBytes(bytes)
            // 64 random bytes → 86 URL-safe chars, inside RFC 7636's 43..128.
            val verifier = base64Url(bytes)
            return PkcePair(verifier = verifier, challenge = challengeFor(verifier))
        }

        /** The S256 transform — the ONLY method the mock IdP (or any real one) should accept. */
        fun challengeFor(verifier: String): String =
            base64Url(
                MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray()),
            )

        private fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
