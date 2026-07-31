package com.anhvu.loanpay.data.outbox

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerOutboxScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : OutboxWorkScheduler {
        private val networkConstraint =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        override fun scheduleImmediateDrain() {
            val request =
                OneTimeWorkRequestBuilder<OutboxWorker>()
                    .setConstraints(networkConstraint)
                    // Expedited: run as soon as the OS allows; degrade to a
                    // regular request when the expedited quota is spent.
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(OutboxWorker.IMMEDIATE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        override fun ensurePeriodicDrain() {
            val request =
                PeriodicWorkRequestBuilder<OutboxWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                    .setConstraints(networkConstraint)
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(
                    OutboxWorker.PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
        }

        private companion object {
            /** WorkManager's floor for periodic work. */
            const val PERIOD_MINUTES = 15L
        }
    }
