package com.anhvu.loanpay.domain.outbox

/**
 * What may travel through the offline outbox.
 *
 * FINTECH: the outbox NEVER carries money. A queued payment that drains hours
 * later — after the balance changed, after the user assumed it failed and
 * paid another way — is a double charge built into the architecture. Only
 * idempotent, non-monetary requests (like a support callback) belong here,
 * and the sealed hierarchy makes that a compile-time rule: there is simply no
 * payload case a payment could fit into.
 */
sealed interface OutboxPayload {
    data class SupportCallbackRequest(
        val topic: String,
        val phoneNumber: String,
    ) : OutboxPayload
}
