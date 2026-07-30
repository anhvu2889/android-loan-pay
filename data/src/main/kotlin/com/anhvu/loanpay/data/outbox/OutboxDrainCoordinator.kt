package com.anhvu.loanpay.data.outbox

import com.anhvu.loanpay.domain.connectivity.ConnectivityMonitor
import com.anhvu.loanpay.domain.outbox.Outbox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the three drain triggers: connectivity regain (observed here),
 * foreground (reported by the activity), and the WorkManager schedule
 * (armed here). The queue itself never knows WHY it's draining.
 */
@Singleton
class OutboxDrainCoordinator
    @Inject
    constructor(
        private val outbox: Outbox,
        private val connectivity: ConnectivityMonitor,
        private val scheduler: OutboxWorkScheduler,
        private val appScope: CoroutineScope,
    ) {
        fun start() {
            scheduler.ensurePeriodicDrain()
            appScope.launch {
                connectivity.isOnline.distinctUntilChanged().collect { online ->
                    // Regaining the network is the moment queued work becomes
                    // deliverable — drain immediately instead of waiting out
                    // the periodic interval.
                    if (online) outbox.drain()
                }
            }
        }

        fun onForeground() {
            appScope.launch { outbox.drain() }
        }
    }
