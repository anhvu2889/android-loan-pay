package com.anhvu.loanpay.data.download

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.domain.model.LoanId
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The download itself, separated from the Worker so the logic runs on the
 * plain JVM: stream to a temp file, report progress, promote atomically.
 * The Worker is a thin shell around this (WorkManager scheduling stays an
 * instrumentation-test candidate per TESTING.md; this class is where the
 * behavior lives and is unit-tested).
 */
@Singleton
class StatementDownloader
    @Inject
    constructor(
        private val source: StatementSource,
        private val records: StatementDownloadRecords,
        private val errorMapper: ErrorMapper,
    ) {
        /**
         * Streams the statement into [destination]. Progress lands in
         * [onProgress] as a 0..1 fraction whenever the server named a total.
         * A failed stream leaves NO partial file — the temp sibling is
         * deleted and the previous statement (if any) stays untouched.
         */
        suspend fun download(
            loanId: LoanId,
            destination: File,
            onProgress: suspend (Float) -> Unit,
        ): File {
            val attempt = records.beginAttempt(loanId)
            val temp = File(destination.parentFile, "${destination.name}.part")
            var promoted = false
            try {
                return mappingErrors(errorMapper) {
                    val stream = source.statement(loanId)
                    destination.parentFile?.mkdirs()
                    var received = 0L
                    temp.outputStream().use { output ->
                        stream.chunks.collect { chunk ->
                            output.write(chunk)
                            received += chunk.size
                            stream.totalBytes?.let { total ->
                                onProgress((received.toDouble() / total).toFloat().coerceIn(0f, 1f))
                            }
                        }
                    }
                    check(temp.renameTo(destination)) { "could not move statement into place" }
                    promoted = true
                    records.complete(loanId)
                    destination
                }
            } finally {
                if (!promoted) {
                    temp.delete()
                    records.fail(loanId, attempt)
                }
            }
        }
    }
