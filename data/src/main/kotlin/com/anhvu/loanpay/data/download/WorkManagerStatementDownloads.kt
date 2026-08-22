package com.anhvu.loanpay.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.repository.StatementDownloadStatus
import com.anhvu.loanpay.domain.repository.StatementDownloads
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * StatementDownloads over WorkManager: one-time, network-constrained,
 * expedited where the quota allows. Progress and terminal state surface
 * through WorkInfo — the UI observes the queue's own truth rather than a
 * parallel status store.
 */
@Singleton
class WorkManagerStatementDownloads
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : StatementDownloads {
        private val networkConstraint =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        override fun request(loanId: LoanId) {
            val request =
                OneTimeWorkRequestBuilder<StatementDownloadWorker>()
                    .setConstraints(networkConstraint)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .setInputData(workDataOf(StatementDownloadWorker.KEY_LOAN_ID to loanId.value))
                    .build()
            // KEEP: a second tap while a download runs joins it instead of
            // racing two writers toward the same file.
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(StatementDownloadWorker.uniqueName(loanId), ExistingWorkPolicy.KEEP, request)
        }

        override fun status(loanId: LoanId): Flow<StatementDownloadStatus> =
            WorkManager
                .getInstance(context)
                .getWorkInfosForUniqueWorkFlow(StatementDownloadWorker.uniqueName(loanId))
                .map { infos -> infos.firstOrNull().toStatus() }

        private fun WorkInfo?.toStatus(): StatementDownloadStatus {
            if (this == null) return StatementDownloadStatus.NotRequested
            return when (state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> StatementDownloadStatus.Queued
                WorkInfo.State.RUNNING ->
                    StatementDownloadStatus.Downloading(
                        progress = progress.getFloat(StatementDownloadWorker.KEY_PROGRESS, 0f),
                    )
                WorkInfo.State.SUCCEEDED -> terminalStatus()
                WorkInfo.State.FAILED, WorkInfo.State.CANCELLED ->
                    StatementDownloadStatus.Failed(attempts = 0)
            }
        }

        /** The worker always "succeeds"; the real outcome rides its output data. */
        private fun WorkInfo.terminalStatus(): StatementDownloadStatus {
            val path = outputData.getString(StatementDownloadWorker.KEY_PATH)
            return if (
                outputData.getString(StatementDownloadWorker.KEY_OUTCOME) ==
                StatementDownloadWorker.OUTCOME_COMPLETE &&
                path != null
            ) {
                StatementDownloadStatus.Complete(filePath = path)
            } else {
                StatementDownloadStatus.Failed(
                    attempts = outputData.getInt(StatementDownloadWorker.KEY_ATTEMPTS, 1),
                )
            }
        }
    }
