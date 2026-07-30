package com.anhvu.loanpay.domain.outbox

import kotlinx.coroutines.flow.Flow

/**
 * ARCH: the write-side twin of the read cache. Features enqueue and observe;
 * HOW operations persist and drain (WorkManager, connectivity callbacks,
 * foreground sweeps) is entirely the data layer's business.
 */
interface Outbox {
    suspend fun enqueue(payload: OutboxPayload): OutboxOperation

    /**
     * KOTLIN: a cold Flow — each collector gets the current queue and every
     * subsequent change. The sync badge collects this; nothing polls.
     */
    fun operations(): Flow<List<OutboxOperation>>

    /** Manual retry of a FAILED operation from the sync badge. */
    suspend fun retry(id: OutboxOperationId)

    /** Drain everything drainable now (connectivity regained, app foregrounded). */
    suspend fun drain()

    /** FINTECH: queued payloads reference the customer — logout must wipe them. */
    suspend fun clear()
}
