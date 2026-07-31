package com.anhvu.loanpay.data.outbox

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.data.fake.FakeEndpoint
import com.anhvu.loanpay.data.fake.FakeGateway
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import javax.inject.Inject
import javax.inject.Singleton

/**
 * How one outbox operation reaches the server. The Retrofit implementation
 * puts the operation's idempotency key on the wire as a header; the fake
 * routes through the shared gateway so the debug menu's SUPPORT_CALLBACK
 * knob can break draining realistically.
 */
interface OutboxDelivery {
    /** Throws DomainError on failure; returning means the server accepted it. */
    suspend fun deliver(operation: OutboxOperation)
}

@Singleton
class FakeOutboxDelivery
    @Inject
    constructor(
        private val gateway: FakeGateway,
        private val errorMapper: ErrorMapper,
        private val logger: AppLogger,
    ) : OutboxDelivery {
        override suspend fun deliver(operation: OutboxOperation) {
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.SUPPORT_CALLBACK) {
                    // FINTECH: the key travels with EVERY attempt — logged here
                    // as the delivery the real transport will make, key and all.
                    logger.debug(
                        LogCategory.OUTBOX,
                        "delivered ${operation.id.value} (key=${operation.idempotencyKey.value})",
                    )
                }
            }
        }
    }
