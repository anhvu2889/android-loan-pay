package com.anhvu.loanpay.data.outbox

import com.anhvu.loanpay.domain.outbox.Outbox
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.outbox.OutboxOperationId
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.outbox.OutboxState
import com.anhvu.loanpay.domain.payment.IdempotencyKeyGenerator
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ARCH: interim in-memory Outbox so features can enqueue against the real
 * interface today. The persistent, WorkManager-drained implementation
 * replaces this binding without touching a single call site — which is the
 * entire point of putting the interface in :domain.
 */
@Singleton
class InMemoryOutbox
    @Inject
    constructor(
        private val keyGenerator: IdempotencyKeyGenerator,
        private val clock: AppClock,
    ) : Outbox {
        private val operations = MutableStateFlow<List<OutboxOperation>>(emptyList())

        override suspend fun enqueue(payload: OutboxPayload): OutboxOperation {
            val operation =
                OutboxOperation(
                    id = OutboxOperationId(UUID.randomUUID().toString()),
                    payload = payload,
                    // FINTECH: the key is minted at ENQUEUE time, not at send
                    // time — every future drain attempt of this operation must
                    // present the same key.
                    idempotencyKey = keyGenerator.next(),
                    state = OutboxState.PENDING,
                    attempts = 0,
                    createdAt = clock.now(),
                )
            operations.update { it + operation }
            return operation
        }

        override fun operations(): Flow<List<OutboxOperation>> = operations

        override suspend fun retry(id: OutboxOperationId) {
            operations.update { list ->
                list.map {
                    if (it.id == id &&
                        it.state == OutboxState.FAILED
                    ) {
                        it.copy(state = OutboxState.PENDING)
                    } else {
                        it
                    }
                }
            }
        }

        override suspend fun drain() {
            // Draining arrives with the persistent implementation.
        }

        override suspend fun clear() {
            operations.value = emptyList()
        }
    }
