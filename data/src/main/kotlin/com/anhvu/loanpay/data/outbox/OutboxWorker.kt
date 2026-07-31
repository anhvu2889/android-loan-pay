package com.anhvu.loanpay.data.outbox

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.anhvu.loanpay.domain.outbox.Outbox
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager entry point for draining the outbox.
 *
 * // VS-IOS: THE flagship platform divergence of this codebase. WorkManager
 * GUARANTEES this work: it survives process death and reboot, honors the
 * network constraint, backs off and retries on failure — the OS treats the
 * request as a contract. iOS's BGTaskScheduler is OPPORTUNISTIC: the app
 * REQUESTS background time and the system grants it when it feels like it —
 * maybe tonight, maybe never on a low-battery device. The twin therefore
 * cannot promise "your callback request WILL sync"; this app can. That one
 * word — guarantee vs opportunity — reshapes the whole offline-write design:
 * Android leans on the scheduled drain as the primary path, while iOS must
 * treat foreground drains as primary and background ones as a bonus.
 */
@HiltWorker
class OutboxWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val outbox: Outbox,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            outbox.drain()
            // The queue owns per-operation retry/backoff state; the worker
            // itself always "succeeds" so WorkManager's own backoff doesn't
            // fight the queue's.
            return Result.success()
        }

        companion object {
            const val PERIODIC_WORK_NAME = "outbox_periodic_drain"
            const val IMMEDIATE_WORK_NAME = "outbox_immediate_drain"
        }
    }
