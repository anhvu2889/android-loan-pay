package com.anhvu.loanpay.domain.repository

import com.anhvu.loanpay.domain.model.LoanId
import kotlinx.coroutines.flow.Flow

/**
 * ARCH: statement downloads as features see them. Requesting is
 * fire-and-forget — the platform queue owns execution — and status is a
 * flow the row renders. Everything else (worker, records, streaming) lives
 * in :data.
 */
interface StatementDownloads {
    fun request(loanId: LoanId)

    fun status(loanId: LoanId): Flow<StatementDownloadStatus>
}

sealed interface StatementDownloadStatus {
    data object NotRequested : StatementDownloadStatus

    /** Accepted by the queue, waiting for its constraints (network). */
    data object Queued : StatementDownloadStatus

    data class Downloading(
        val progress: Float,
    ) : StatementDownloadStatus

    data class Complete(
        val filePath: String,
    ) : StatementDownloadStatus

    data class Failed(
        val attempts: Int,
    ) : StatementDownloadStatus
}
