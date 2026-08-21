package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.Instant

/**
 * The fake identity server behaves like a real one: pairs are issued,
 * refresh tokens are single-use, and rejections travel as real transport
 * exceptions through the real ErrorMapper.
 */
class FakeAuthRepositoryTest {
    private val clock = AppClock { Instant.parse("2026-08-21T12:00:00Z") }

    private fun repository() = FakeAuthRepository(FakeGateway(FakeBackendConfig()), ErrorMapper(), clock)

    @Test
    fun `login issues an access plus refresh pair`() =
        runTest {
            val token = repository().login("user", "pass")

            assertNotNull(token.refreshValue)
            assertEquals(clock.now().plusSeconds(300), token.expiresAt)
        }

    @Test
    fun `refresh rotates the pair - the old refresh token is consumed`() =
        runTest {
            val repository = repository()
            val first = repository.login("user", "pass")

            val second = repository.refresh(requireNotNull(first.refreshValue))

            assertNotEquals(first.value, second.value)
            assertNotEquals(first.refreshValue, second.refreshValue)
            // FINTECH: single-use — replaying the consumed token is exactly a
            // stolen-token replay, and it dies as Unauthorized.
            val replayed =
                runCatching { repository.refresh(requireNotNull(first.refreshValue)) }.exceptionOrNull()
            assertEquals(DomainError.Unauthorized, replayed)
        }

    @Test
    fun `a never-issued refresh token is rejected as Unauthorized`() =
        runTest {
            val error =
                runCatching { repository().refresh("forged-refresh-token") }.exceptionOrNull()

            assertEquals(DomainError.Unauthorized, error)
        }
}
