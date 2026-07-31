package com.anhvu.loanpay.domain.outbox

import com.anhvu.loanpay.domain.payment.IdempotencyKey
import java.time.Instant

data class OutboxOperation(
    val id: OutboxOperationId,
    val payload: OutboxPayload,
    /**
     * FINTECH: even non-monetary operations carry an idempotency key — the
     * outbox retries by design (connectivity regain, foreground, WorkManager),
     * so every drain attempt for one logical operation must be recognizable
     * as the same request on the server.
     */
    val idempotencyKey: IdempotencyKey,
    val state: OutboxState,
    val attempts: Int,
    val createdAt: Instant,
)

@JvmInline
value class OutboxOperationId(
    val value: String,
)
