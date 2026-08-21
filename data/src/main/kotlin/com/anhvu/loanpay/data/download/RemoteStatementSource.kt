package com.anhvu.loanpay.data.download

import com.anhvu.loanpay.data.di.REMOTE_BASE_URL
import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.domain.model.LoanId
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * GET /statement/{loanId} over the SHARED OkHttp client — the download
 * carries the bearer token, the pinner, and the single-flight 401 recovery
 * exactly like every API call; a statement is loan PII and travels under
 * the same rules.
 */
@Singleton
class RemoteStatementSource
    @Inject
    constructor(
        private val client: OkHttpClient,
        private val errorMapper: ErrorMapper,
    ) : StatementSource {
        override suspend fun statement(loanId: LoanId): StatementStream =
            mappingErrors(errorMapper) {
                val request = Request.Builder().url("${REMOTE_BASE_URL}statement/${loanId.value}").build()
                val response = client.newCall(request).await()
                if (!response.isSuccessful) {
                    val code = response.code
                    response.close()
                    throw retrofit2.HttpException(retrofit2.Response.error<Any>(code, "".toResponseBody()))
                }
                val body = requireNotNull(response.body)
                StatementStream(
                    totalBytes = body.contentLength().takeIf { it >= 0 },
                    chunks =
                        flow {
                            body.byteStream().use { input ->
                                val buffer = ByteArray(CHUNK_BYTES)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    if (read > 0) emit(buffer.copyOf(read))
                                }
                            }
                        },
                )
            }

        private companion object {
            const val CHUNK_BYTES = 8 * 1024
        }
    }

/** KOTLIN: the enqueue-based Call bridged to a suspend point, cancellation wired both ways. */
private suspend fun Call.await(): Response =
    suspendCancellableCoroutine { continuation ->
        enqueue(
            object : Callback {
                override fun onResponse(
                    call: Call,
                    response: Response,
                ) {
                    continuation.resume(response)
                }

                override fun onFailure(
                    call: Call,
                    e: IOException,
                ) {
                    continuation.resumeWithException(e)
                }
            },
        )
        continuation.invokeOnCancellation { cancel() }
    }
