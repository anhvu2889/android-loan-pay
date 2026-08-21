package com.anhvu.loanpay.feature.auth.oauth

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

data class OAuthCallback(
    val code: String,
    val state: String,
)

/**
 * Hands a validated OAuth callback from the deep-link handler to whichever
 * login screen is waiting.
 *
 * KOTLIN: a buffered Channel, same reasoning as the deep-link router — the
 * callback can arrive while the collector recomposes, and replaying an
 * auth code on recomposition would be actively dangerous. Exactly-once,
 * order-preserving, consumed by the ViewModel.
 */
@Singleton
class OAuthCallbackStore
    @Inject
    constructor() {
        private val channel = Channel<OAuthCallback>(Channel.BUFFERED)

        val callbacks: Flow<OAuthCallback> = channel.receiveAsFlow()

        fun publish(callback: OAuthCallback) {
            channel.trySend(callback)
        }
    }
