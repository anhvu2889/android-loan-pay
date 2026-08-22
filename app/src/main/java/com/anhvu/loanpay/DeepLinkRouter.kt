package com.anhvu.loanpay

import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.session.SessionController
import com.anhvu.loanpay.domain.session.SessionState
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import com.anhvu.loanpay.featurekit.contracts.NavigationIntent
import com.anhvu.loanpay.featurekit.navigation.DeepLinkDispatcher
import com.anhvu.loanpay.featurekit.navigation.PendingDestinationStore
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides what happens to a dispatched deep link:
 *  - Handled → navigate now (public screen);
 *  - RequiresAuth + ACTIVE session → navigate now;
 *  - RequiresAuth otherwise → park in the pending-destination store; the auth
 *    flow consumes it exactly once after unlock;
 *  - NotRecognized → already logged and dropped by the dispatcher.
 */
@Singleton
class DeepLinkRouter
    @Inject
    constructor(
        private val dispatcher: DeepLinkDispatcher,
        private val sessionController: SessionController,
        private val pendingDestinations: PendingDestinationStore,
        private val logger: AppLogger,
    ) {
        // KOTLIN: a Channel, not a SharedFlow — a cold-start link can arrive
        // BEFORE the shell's collector attaches. The channel buffers it until
        // consumed; replay-based alternatives would re-navigate on every
        // recomposition of the collector.
        private val channel = Channel<NavigationIntent>(Channel.BUFFERED)

        /** Collected by the app shell, which owns the NavController. */
        val intents: Flow<NavigationIntent> = channel.receiveAsFlow()

        suspend fun handle(raw: String?) {
            raw ?: return
            when (val result = dispatcher.dispatch(raw)) {
                is DeepLinkResult.Handled -> channel.send(result.intent)
                is DeepLinkResult.RequiresAuth ->
                    if (sessionController.state.first() == SessionState.ACTIVE) {
                        channel.send(result.intent)
                    } else {
                        logger.debug(LogCategory.UI, "deep link parked until auth")
                        pendingDestinations.set(result.intent.route)
                    }
                DeepLinkResult.Consumed -> Unit
                DeepLinkResult.NotRecognized -> Unit
            }
        }
    }
