package com.anhvu.loanpay.data.download

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.fake.FailureMode
import com.anhvu.loanpay.data.fake.FakeBackendConfig
import com.anhvu.loanpay.data.fake.FakeEndpoint
import com.anhvu.loanpay.data.fake.FakeGateway
import com.anhvu.loanpay.data.fake.TransportFailure
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The download behavior on the plain JVM: streaming to a temp file,
 * progress from Content-Length, atomic promotion, no partial artifacts on
 * failure, attempts owned by the request record. WorkManager scheduling
 * itself stays an instrumentation-test candidate per TESTING.md — the
 * Worker is a thin shell over this logic.
 */
class StatementDownloaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val config = FakeBackendConfig()
    private val gateway = FakeGateway(config)
    private val errorMapper = ErrorMapper()
    private val records = StatementDownloadRecords()
    private val downloader = StatementDownloader(FakeStatementSource(gateway, errorMapper), records, errorMapper)
    private val loanId = LoanId("loan-001")

    private fun destination(): File = File(folder.root, "statements/loan-001.pdf")

    @Test
    fun `streams the statement to disk with monotonic progress ending at 1`() =
        runTest {
            val progress = mutableListOf<Float>()

            val file = downloader.download(loanId, destination()) { progress += it }

            assertTrue(file.exists())
            val content = file.readText()
            assertTrue(content.startsWith("%PDF-1.4"))
            assertTrue(content.contains(loanId.value))
            // Progress only ever moves forward and lands exactly on done.
            assertEquals(progress, progress.sorted())
            assertEquals(1.0f, progress.last())
            assertEquals(1, records.attempts(loanId))
            assertEquals(
                StatementDownloadRecords.Outcome.COMPLETE,
                records.records.value
                    .getValue(loanId.value)
                    .outcome,
            )
        }

    @Test
    fun `a failed stream leaves no partial file and counts the attempt`() =
        runTest {
            config.setMode(FakeEndpoint.STATEMENT, FailureMode.Fail(TransportFailure.SERVER_ERROR))

            val error =
                runCatching { downloader.download(loanId, destination()) {} }.exceptionOrNull()

            assertEquals(DomainError.ServerError(code = 500), error)
            assertFalse(destination().exists())
            assertFalse(File(folder.root, "statements/loan-001.pdf.part").exists())
            assertEquals(1, records.attempts(loanId))
            assertEquals(
                StatementDownloadRecords.Outcome.FAILED,
                records.records.value
                    .getValue(loanId.value)
                    .outcome,
            )
        }

    @Test
    fun `attempts accumulate across retries and a success clears the failure`() =
        runTest {
            config.setMode(FakeEndpoint.STATEMENT, FailureMode.Fail(TransportFailure.TIMEOUT))
            runCatching { downloader.download(loanId, destination()) {} }
            runCatching { downloader.download(loanId, destination()) {} }

            config.setMode(FakeEndpoint.STATEMENT, FailureMode.None)
            downloader.download(loanId, destination()) {}

            // FINTECH-adjacent bookkeeping: the RECORD owns the attempt count
            // (the queue-owns-retry-state rule) — three attempts, last one
            // complete, and WorkManager's backoff never had a say.
            assertEquals(3, records.attempts(loanId))
            assertEquals(
                StatementDownloadRecords.Outcome.COMPLETE,
                records.records.value
                    .getValue(loanId.value)
                    .outcome,
            )
            assertTrue(destination().exists())
        }
}
