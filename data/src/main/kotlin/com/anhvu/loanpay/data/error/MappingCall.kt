package com.anhvu.loanpay.data.error

import kotlin.coroutines.cancellation.CancellationException

/**
 * Wraps a repository call so every failure leaves as DomainError.
 *
 * KOTLIN: CancellationException is rethrown UNMAPPED. It is not an error —
 * it is structured concurrency's control flow for "this coroutine's scope is
 * gone". Swallowing it (or mapping it to Unknown) would break cancellation:
 * a ViewModel-owned Job cancelled on screen exit would keep running its catch
 * branch and write state into a dead screen. // VS-IOS: the exact counterpart
 * of not catching Swift's CancellationError in a broad `catch`.
 */
suspend fun <T> mappingErrors(
    mapper: ErrorMapper,
    block: suspend () -> T,
): T =
    try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (
        @Suppress("TooGenericExceptionCaught") throwable: Throwable,
    ) {
        throw mapper.map(throwable)
    }
