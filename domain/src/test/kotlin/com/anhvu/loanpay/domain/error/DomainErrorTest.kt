package com.anhvu.loanpay.domain.error

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainErrorTest {
    @Test
    fun `retryability matrix`() {
        // FINTECH: this matrix is product policy, not an implementation detail —
        // it decides which failures may show a Retry button.
        val expected =
            mapOf<DomainError, Boolean>(
                DomainError.Offline to true,
                DomainError.Timeout to true,
                DomainError.ServerError(code = 500) to true,
                DomainError.Unauthorized to false,
                DomainError.NotFound to false,
                DomainError.InvalidData(keyPath = "loans[0].outstanding") to false,
                DomainError.PinningFailure to false,
                DomainError.Unknown to false,
            )

        expected.forEach { (error, retryable) ->
            assertEquals("$error retryable", retryable, error.isRetryable)
        }
    }

    @Test
    fun `every error has a human user message`() {
        val all =
            listOf(
                DomainError.Offline,
                DomainError.Timeout,
                DomainError.Unauthorized,
                DomainError.NotFound,
                DomainError.ServerError(code = 503),
                DomainError.InvalidData(keyPath = "loan.principal"),
                DomainError.PinningFailure,
                DomainError.Unknown,
            )

        all.forEach { error ->
            assertTrue("$error must have a user message", error.userMessage.isNotBlank())
        }
    }

    @Test
    fun `invalid data carries the key path only`() {
        val error = DomainError.InvalidData(keyPath = "loans[3].outstanding")

        assertEquals("loans[3].outstanding", error.keyPath)
    }
}
