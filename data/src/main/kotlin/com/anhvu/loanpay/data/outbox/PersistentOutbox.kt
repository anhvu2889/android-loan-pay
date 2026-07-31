package com.anhvu.loanpay.data.outbox

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.outbox.Outbox
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.outbox.OutboxOperationId
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.outbox.OutboxState
import com.anhvu.loanpay.domain.payment.IdempotencyKeyGenerator
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The durable write queue. Operations survive process death in storage and
 * drain on connectivity regain, on foreground, and under WorkManager.
 *
 * FINTECH: every operation's idempotency key is minted at ENQUEUE time and
 * persisted with it — a drain attempt after three crashes still presents the
 * SAME key, so the server can deduplicate across process lifetimes, not just
 * within one.
 */
@Singleton
class PersistentOutbox
    @Inject
    constructor(
        private val storage: OutboxStorage,
        private val delivery: OutboxDelivery,
        private val keyGenerator: IdempotencyKeyGenerator,
        private val clock: AppClock,
        private val scheduler: OutboxWorkScheduler,
        private val logger: AppLogger,
    ) : Outbox {
        private val mutex = Mutex()
        private val operationsFlow = MutableStateFlow<List<OutboxOperation>?>(null)

        override suspend fun enqueue(payload: OutboxPayload): OutboxOperation {
            val operation =
                OutboxOperation(
                    id = OutboxOperationId(UUID.randomUUID().toString()),
                    payload = payload,
                    idempotencyKey = keyGenerator.next(),
                    state = OutboxState.PENDING,
                    attempts = 0,
                    createdAt = clock.now(),
                )
            mutate { it + operation }
            // An expedited drain when the OS allows; the periodic pass is the
            // guarantee, this is the fast path.
            scheduler.scheduleImmediateDrain()
            return operation
        }

        override fun operations(): Flow<List<OutboxOperation>> =
            kotlinx.coroutines.flow.flow {
                if (operationsFlow.value == null) {
                    mutate { it } // Warm the state flow from storage once.
                }
                operationsFlow.collect { it?.let { list -> emit(list) } }
            }

        override suspend fun retry(id: OutboxOperationId) {
            mutate { list ->
                list.map {
                    if (it.id == id && it.state == OutboxState.FAILED) it.copy(state = OutboxState.PENDING) else it
                }
            }
            scheduler.scheduleImmediateDrain()
        }

        override suspend fun drain() {
            val pending =
                mutate { list ->
                    list.map { if (it.state == OutboxState.PENDING) it.copy(state = OutboxState.IN_FLIGHT) else it }
                }.filter { it.state == OutboxState.IN_FLIGHT }
            pending.forEach { operation ->
                try {
                    delivery.deliver(operation)
                    mutate { list ->
                        list.map {
                            if (it.id ==
                                operation.id
                            ) {
                                it.copy(state = OutboxState.DONE, attempts = it.attempts + 1)
                            } else {
                                it
                            }
                        }
                    }
                } catch (error: DomainError) {
                    logger.warn(
                        LogCategory.OUTBOX,
                        "drain failed for ${operation.id.value}: ${error.javaClass.simpleName}",
                    )
                    mutate { list ->
                        list.map {
                            if (it.id == operation.id) {
                                val attempts = it.attempts + 1
                                it.copy(
                                    // WHY: after MAX_ATTEMPTS the queue stops trying
                                    // by itself — FAILED is surfaced on the sync
                                    // badge and only a human retry re-arms it.
                                    state =
                                        if (attempts >= MAX_ATTEMPTS) OutboxState.FAILED else OutboxState.PENDING,
                                    attempts = attempts,
                                )
                            } else {
                                it
                            }
                        }
                    }
                }
            }
        }

        override suspend fun clear() {
            mutex.withLock {
                storage.clear()
                operationsFlow.value = emptyList()
            }
        }

        /** All queue mutations are read-modify-write under one mutex, then persisted. */
        private suspend fun mutate(transform: (List<OutboxOperation>) -> List<OutboxOperation>): List<OutboxOperation> =
            mutex.withLock {
                val current = operationsFlow.value ?: storage.read()
                val updated = transform(current)
                storage.write(updated)
                operationsFlow.value = updated
                updated
            }

        private companion object {
            const val MAX_ATTEMPTS = 3
        }
    }

/**
 * Seam to WorkManager so the queue itself stays JVM-testable. The real
 * implementation enqueues an expedited unique work request; tests no-op.
 */
interface OutboxWorkScheduler {
    fun scheduleImmediateDrain()

    fun ensurePeriodicDrain()
}
