package com.anhvu.loanpay.data.outbox

import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.outbox.OutboxOperationId
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.outbox.OutboxState
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * Persistence seam for the outbox queue. Storage holds the whole list —
 * the queue is small (a handful of callbacks), so read-modify-write of the
 * full list keeps the format trivially inspectable.
 */
interface OutboxStorage {
    suspend fun read(): List<OutboxOperation>

    suspend fun write(operations: List<OutboxOperation>)

    suspend fun clear()
}

/** Wire/disk shape of one operation. */
@Serializable
internal data class StoredOperation(
    val id: String,
    val type: String,
    val topic: String,
    val phoneNumber: String,
    val idempotencyKey: String,
    val state: String,
    val attempts: Int,
    val createdAtEpochMillis: Long,
) {
    companion object {
        const val TYPE_SUPPORT_CALLBACK = "support_callback"
    }
}

internal fun OutboxOperation.toStored(): StoredOperation {
    val callback = payload as OutboxPayload.SupportCallbackRequest
    return StoredOperation(
        id = id.value,
        type = StoredOperation.TYPE_SUPPORT_CALLBACK,
        topic = callback.topic,
        phoneNumber = callback.phoneNumber,
        idempotencyKey = idempotencyKey.value,
        state = state.name,
        attempts = attempts,
        createdAtEpochMillis = createdAt.toEpochMilli(),
    )
}

internal fun StoredOperation.toDomain(): OutboxOperation =
    OutboxOperation(
        id = OutboxOperationId(id),
        payload = OutboxPayload.SupportCallbackRequest(topic = topic, phoneNumber = phoneNumber),
        idempotencyKey = IdempotencyKey(idempotencyKey),
        state = OutboxState.valueOf(state),
        attempts = attempts,
        createdAt = Instant.ofEpochMilli(createdAtEpochMillis),
    )
