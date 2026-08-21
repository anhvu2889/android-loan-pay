package com.anhvu.loanpay.data.oauth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class PkceTest {
    @Test
    fun `verifier is high-entropy URL-safe and inside RFC 7636 length bounds`() {
        val pair = PkcePair.generate(SecureRandom())

        assertTrue(pair.verifier.length in 43..128)
        assertTrue(pair.verifier.matches(Regex("[A-Za-z0-9._~-]+")))
    }

    @Test
    fun `challenge is the RFC 7636 S256 transform`() {
        // The worked example from RFC 7636 appendix B — pins BASE64URL(SHA256)
        // exactly, padding stripped, URL-safe alphabet.
        val challenge = PkcePair.challengeFor("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")

        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", challenge)
    }

    @Test
    fun `every pair is fresh`() {
        val random = SecureRandom()
        val first = PkcePair.generate(random)
        val second = PkcePair.generate(random)

        assertNotEquals(first.verifier, second.verifier)
        assertNotEquals(first.challenge, second.challenge)
    }
}
