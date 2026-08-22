package com.anhvu.loanpay.data.download

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanId
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File

/**
 * WorkManager entry point for a statement download.
 *
 * // VS-IOS: the flagship divergence, extended. iOS hands a background
 * URLSession delegate its own resurrection choreography — the app is
 * relaunched into a delegate callback and must rebuild enough world to
 * finish the transfer. Here WorkManager GUARANTEES execution (constraints,
 * process death, reboot), so the design point moves from "who wakes us" to
 * "who owns retry state" — and per the house rule the answer is the request
 * record, not the scheduler: this worker always returns success, attempts
 * and outcome live in StatementDownloadRecords, exactly as OutboxWorker
 * defers to its queue.
 */
@HiltWorker
class StatementDownloadWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val downloader: StatementDownloader,
        private val records: StatementDownloadRecords,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            val loanId = LoanId(requireNotNull(inputData.getString(KEY_LOAN_ID)) { "loanId is required" })
            val destination = statementFile(applicationContext, loanId)
            return try {
                val file =
                    downloader.download(loanId, destination) { fraction ->
                        setProgress(workDataOf(KEY_PROGRESS to fraction))
                    }
                Result.success(workDataOf(KEY_OUTCOME to OUTCOME_COMPLETE, KEY_PATH to file.path))
            } catch (_: DomainError) {
                // The queue owns retry state: the record has already counted
                // the attempt and the outcome; WorkManager sees "success" so
                // its own backoff never fights the record's bookkeeping.
                Result.success(
                    workDataOf(
                        KEY_OUTCOME to OUTCOME_FAILED,
                        KEY_ATTEMPTS to records.attempts(loanId),
                    ),
                )
            }
        }

        companion object {
            const val KEY_LOAN_ID = "loanId"
            const val KEY_PROGRESS = "progress"
            const val KEY_OUTCOME = "outcome"
            const val KEY_PATH = "path"
            const val KEY_ATTEMPTS = "attempts"
            const val OUTCOME_COMPLETE = "complete"
            const val OUTCOME_FAILED = "failed"

            fun uniqueName(loanId: LoanId): String = "statement_download_${loanId.value}"

            fun statementFile(
                context: Context,
                loanId: LoanId,
            ): File = File(File(context.filesDir, "statements"), "${loanId.value}.pdf")
        }
    }
