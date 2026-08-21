package com.anhvu.loanpay.data.download

import com.anhvu.loanpay.data.environment.AppEnvironment
import com.anhvu.loanpay.data.environment.EnvironmentProvider
import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.data.fake.FakeEndpoint
import com.anhvu.loanpay.data.fake.FakeGateway
import com.anhvu.loanpay.domain.model.LoanId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A statement PDF as a stream: total size up front (when the server names
 * it), then chunks. Streaming, not a ByteArray return, because statements
 * are the one payload in this app with no size ceiling — a loan with years
 * of history must not be buffered whole on a 512 MB device.
 */
class StatementStream(
    val totalBytes: Long?,
    val chunks: Flow<ByteArray>,
)

interface StatementSource {
    suspend fun statement(loanId: LoanId): StatementStream
}

/**
 * The fake statement endpoint: a deterministic, well-formed-enough PDF per
 * loan, served in chunks through the same gateway (latency + failure
 * knobs) and the same ErrorMapper as every other fake endpoint.
 */
@Singleton
class FakeStatementSource
    @Inject
    constructor(
        private val gateway: FakeGateway,
        private val errorMapper: ErrorMapper,
    ) : StatementSource {
        override suspend fun statement(loanId: LoanId): StatementStream =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.STATEMENT) {
                    val bytes = statementPdf(loanId)
                    StatementStream(
                        totalBytes = bytes.size.toLong(),
                        chunks =
                            flow {
                                bytes.toList().chunked(CHUNK_BYTES).forEach { chunk ->
                                    emit(chunk.toByteArray())
                                }
                            },
                    )
                }
            }

        private fun statementPdf(loanId: LoanId): ByteArray {
            val header = "%PDF-1.4\n% LoanPay statement for ${loanId.value}\n"
            val filler = "% ".plus("statement-line\n").repeat(FILLER_LINES)
            return (header + filler + "%%EOF\n").encodeToByteArray()
        }

        private companion object {
            const val CHUNK_BYTES = 1024
            const val FILLER_LINES = 200
        }
    }

/** Per-call delegation, same shape as the switching repositories. */
@Singleton
class SwitchingStatementSource
    @Inject
    constructor(
        private val fake: FakeStatementSource,
        private val remote: RemoteStatementSource,
        private val environment: EnvironmentProvider,
    ) : StatementSource {
        override suspend fun statement(loanId: LoanId): StatementStream =
            when (environment.environment.value) {
                AppEnvironment.FAKE_IN_PROCESS -> fake.statement(loanId)
                AppEnvironment.REMOTE_LOCALHOST -> remote.statement(loanId)
            }
    }
