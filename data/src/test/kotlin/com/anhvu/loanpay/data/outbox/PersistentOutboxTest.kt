package com.anhvu.loanpay.data.outbox

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.outbox.OutboxState
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import com.anhvu.loanpay.domain.payment.IdempotencyKeyGenerator
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PersistentOutboxTest {
    private class InMemoryStorage : OutboxStorage {
        var stored: List<OutboxOperation> = emptyList()
        var writes = 0

        override suspend fun read(): List<OutboxOperation> = stored

        override suspend fun write(operations: List<OutboxOperation>) {
            writes++
            stored = operations
        }

        override suspend fun clear() {
            stored = emptyList()
        }
    }

    private class ScriptedDelivery : OutboxDelivery {
        val delivered = mutableListOf<OutboxOperation>()
        val failures = ArrayDeque<DomainError>()
        var alwaysFailWith: DomainError? = null

        override suspend fun deliver(operation: OutboxOperation) {
            delivered += operation
            alwaysFailWith?.let { throw it }
            failures.removeFirstOrNull()?.let { throw it }
        }
    }

    private object NoOpScheduler : OutboxWorkScheduler {
        override fun scheduleImmediateDrain() = Unit

        override fun ensurePeriodicDrain() = Unit
    }

    private object NoOpLogger : com.anhvu.loanpay.domain.logging.AppLogger {
        override fun debug(
            category: com.anhvu.loanpay.domain.logging.LogCategory,
            message: String,
        ) = Unit

        override fun warn(
            category: com.anhvu.loanpay.domain.logging.LogCategory,
            message: String,
        ) = Unit

        override fun error(
            category: com.anhvu.loanpay.domain.logging.LogCategory,
            message: String,
            throwable: Throwable?,
        ) = Unit
    }

    private val storage = InMemoryStorage()
    private val delivery = ScriptedDelivery()
    private var keyCounter = 0
    private val keys = IdempotencyKeyGenerator { IdempotencyKey("key-${++keyCounter}") }
    private val clock = AppClock { Instant.parse("2026-07-30T12:00:00Z") }

    private fun outbox() =
        PersistentOutbox(
            storage = storage,
            delivery = delivery,
            keyGenerator = keys,
            clock = clock,
            scheduler = NoOpScheduler,
            logger = NoOpLogger,
        )

    private val payload = OutboxPayload.SupportCallbackRequest(topic = "billing", phoneNumber = "+2348012345678")

    @Test
    fun `enqueue persists the operation with a key minted at enqueue time`() =
        runTest {
            val outbox = outbox()
            val operation = outbox.enqueue(payload)

            assertEquals(OutboxState.PENDING, operation.state)
            assertEquals("key-1", operation.idempotencyKey.value)

            // A NEW instance over the same storage sees the operation —
            // the queue survives process death.
            val revived = outbox()
            val persisted = revived.operations().first().single()
            assertEquals(operation.id, persisted.id)
            assertEquals("key-1", persisted.idempotencyKey.value)
        }

    @Test
    fun `drain delivers pending operations and marks them done`() =
        runTest {
            val outbox = outbox()
            outbox.enqueue(payload)

            outbox.drain()

            val operation = outbox.operations().first().single()
            assertEquals(OutboxState.DONE, operation.state)
            assertEquals(1, operation.attempts)
            assertEquals(
                "key-1",
                delivery.delivered
                    .single()
                    .idempotencyKey.value,
            )
        }

    @Test
    fun `every drain attempt presents the byte-identical persisted key`() =
        runTest {
            val outbox = outbox()
            outbox.enqueue(payload)
            delivery.failures += DomainError.Timeout

            outbox.drain()
            // First attempt failed — back to PENDING, attempts recorded.
            assertEquals(
                OutboxState.PENDING,
                outbox
                    .operations()
                    .first()
                    .single()
                    .state,
            )

            outbox.drain()
            assertEquals(
                OutboxState.DONE,
                outbox
                    .operations()
                    .first()
                    .single()
                    .state,
            )

            // Two wire attempts, ONE key — the server can deduplicate.
            assertEquals(2, delivery.delivered.size)
            assertEquals(
                delivery.delivered[0].idempotencyKey,
                delivery.delivered[1].idempotencyKey,
            )
        }

    @Test
    fun `an operation fails permanently after three attempts and stops draining`() =
        runTest {
            val outbox = outbox()
            outbox.enqueue(payload)
            delivery.alwaysFailWith = DomainError.ServerError(code = 500)

            repeat(3) { outbox.drain() }
            assertEquals(
                OutboxState.FAILED,
                outbox
                    .operations()
                    .first()
                    .single()
                    .state,
            )
            assertEquals(
                3,
                outbox
                    .operations()
                    .first()
                    .single()
                    .attempts,
            )

            // FAILED operations are NOT retried automatically.
            outbox.drain()
            assertEquals(3, delivery.delivered.size)
        }

    @Test
    fun `manual retry re-arms a failed operation`() =
        runTest {
            val outbox = outbox()
            val operation = outbox.enqueue(payload)
            delivery.alwaysFailWith = DomainError.ServerError(code = 500)
            repeat(3) { outbox.drain() }

            delivery.alwaysFailWith = null
            outbox.retry(operation.id)
            outbox.drain()

            val final = outbox.operations().first().single()
            assertEquals(OutboxState.DONE, final.state)
            assertEquals(4, final.attempts)
            // Still the original key, four attempts later.
            assertEquals(
                "key-1",
                delivery.delivered
                    .last()
                    .idempotencyKey.value,
            )
        }

    @Test
    fun `clear wipes the queue`() =
        runTest {
            val outbox = outbox()
            outbox.enqueue(payload)

            outbox.clear()

            assertTrue(outbox.operations().first().isEmpty())
            assertTrue(storage.stored.isEmpty())
        }

    @Test
    fun `multiple operations drain independently`() =
        runTest {
            val outbox = outbox()
            outbox.enqueue(payload)
            outbox.enqueue(OutboxPayload.SupportCallbackRequest(topic = "device", phoneNumber = "+15551234567"))
            delivery.failures += DomainError.Timeout

            outbox.drain()

            val states =
                outbox
                    .operations()
                    .first()
                    .map { it.state }
                    .sorted()
            // One failed (back to PENDING), one delivered.
            assertEquals(listOf(OutboxState.PENDING, OutboxState.DONE).sorted(), states)
        }
}
