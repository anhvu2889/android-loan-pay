package com.anhvu.loanpay.domain.payment

/**
 * FINTECH: the idempotency key is the only thing standing between a network
 * timeout and a double charge. Its lifecycle is strict:
 *  - created once, when the user first taps Pay;
 *  - reused BYTE-IDENTICALLY on every retry of that same attempt, so the
 *    server can recognize and deduplicate the resubmission;
 *  - cleared only on confirmed success or explicit dismissal — a new key means
 *    "this is a new payment", and minting one on retry would re-open the
 *    double-charge window the key exists to close.
 */
@JvmInline
value class IdempotencyKey(
    val value: String,
)

/**
 * KOTLIN: key creation sits behind an interface so tests can assert the
 * byte-identical-reuse rule against a deterministic sequence instead of
 * asserting "some UUID happened".
 */
fun interface IdempotencyKeyGenerator {
    fun next(): IdempotencyKey
}
