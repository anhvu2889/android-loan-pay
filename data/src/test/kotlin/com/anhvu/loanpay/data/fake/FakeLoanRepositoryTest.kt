package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.PageRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class FakeLoanRepositoryTest {
    private val config = FakeBackendConfig()
    private val gateway = FakeGateway(config)
    private val repository = FakeLoanRepository(gateway, ErrorMapper())

    @Test
    fun `pages through the whole book and marks the last page`() =
        runTest {
            val first = repository.loans(PageRequest(index = 0))
            val second = repository.loans(PageRequest(index = 1))
            val third = repository.loans(PageRequest(index = 2))

            assertEquals(PageRequest.DEFAULT_SIZE, first.items.size)
            assertFalse(first.isLast)
            assertFalse(second.isLast)
            // 45 loans at page size 20: the third page holds the remaining 5.
            assertEquals(5, third.items.size)
            assertTrue(third.isLast)
            // Stable order: no loan appears on two pages.
            val ids = (first.items + second.items + third.items).map { it.id }
            assertEquals(ids.distinct().size, ids.size)
        }

    @Test
    fun `offline knob surfaces as DomainError Offline`() =
        runTest {
            config.setMode(FakeEndpoint.LOANS, FailureMode.Fail(TransportFailure.OFFLINE))

            val error = runCatching { repository.loans(PageRequest.first) }.exceptionOrNull()

            assertEquals(DomainError.Offline, error)
        }

    @Test
    fun `failure knobs are per endpoint`() =
        runTest {
            config.setMode(FakeEndpoint.LOANS, FailureMode.Fail(TransportFailure.SERVER_ERROR))

            // LOAN_DETAIL is unaffected by the LOANS knob.
            val loan = repository.loan(LoanId("loan-001"))
            assertEquals("loan-001", loan.id.value)
        }

    @Test
    fun `flaky failure rate of one always fails, of zero never fails`() =
        runTest {
            config.setMode(FakeEndpoint.LOANS, FailureMode.Flaky(failureRate = 1.0))
            val error = runCatching { repository.loans(PageRequest.first) }.exceptionOrNull()
            assertTrue(error is DomainError.ServerError)

            config.setMode(FakeEndpoint.LOANS, FailureMode.Flaky(failureRate = 0.0))
            assertEquals(PageRequest.DEFAULT_SIZE, repository.loans(PageRequest.first).items.size)
        }

    @Test
    fun `flaky is deterministic under a seeded random`() =
        runTest {
            gateway.random = Random(seed = 7)
            config.setMode(FakeEndpoint.LOANS, FailureMode.Flaky(failureRate = 0.5))

            val outcomes =
                (1..6).map {
                    runCatching { repository.loans(PageRequest.first) }.isSuccess
                }

            gateway.random = Random(seed = 7)
            val replayed =
                (1..6).map {
                    runCatching { repository.loans(PageRequest.first) }.isSuccess
                }
            assertEquals(outcomes, replayed)
        }

    @Test
    fun `slow knob adds virtual time, not real time`() =
        runTest {
            config.setMode(FakeEndpoint.LOANS, FailureMode.Slow(extraMillis = 5_000))

            val before = testScheduler.currentTime
            repository.loans(PageRequest.first)
            val elapsed = testScheduler.currentTime - before

            // KOTLIN: runTest's virtual clock — 5.6s of delay() cost this test
            // no wall-clock waiting. // VS-IOS: the iOS twin gates continuations
            // by hand to get the same determinism.
            assertEquals(5_600, elapsed)
        }

    @Test
    fun `unknown loan id maps to NotFound`() =
        runTest {
            val error = runCatching { repository.loan(LoanId("loan-999")) }.exceptionOrNull()

            assertEquals(DomainError.NotFound, error)
        }

    @Test
    fun `search matches device model and customer name case-insensitively`() =
        runTest {
            val byDevice = repository.search("galaxy")
            val byName = repository.search("amara")

            assertTrue(byDevice.isNotEmpty())
            assertTrue(byDevice.all { it.deviceModel.contains("Galaxy") })
            assertTrue(byName.isNotEmpty())
            assertTrue(byName.all { it.customerName.contains("Amara") })
            assertTrue(repository.search("  ").isEmpty())
        }
}
