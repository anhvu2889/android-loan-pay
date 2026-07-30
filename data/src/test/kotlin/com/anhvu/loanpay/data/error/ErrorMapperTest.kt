package com.anhvu.loanpay.data.error

import com.anhvu.loanpay.domain.error.DomainError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLPeerUnverifiedException

class ErrorMapperTest {
    private val mapper = ErrorMapper()

    @Test
    fun `maps connectivity exceptions to Offline`() {
        assertEquals(DomainError.Offline, mapper.map(UnknownHostException()))
        assertEquals(DomainError.Offline, mapper.map(ConnectException()))
        assertEquals(DomainError.Offline, mapper.map(IOException("broken pipe")))
    }

    @Test
    fun `maps socket timeout to Timeout`() {
        assertEquals(DomainError.Timeout, mapper.map(SocketTimeoutException()))
    }

    @Test
    fun `maps http codes to their domain cases`() {
        assertEquals(DomainError.Unauthorized, mapper.map(http(401)))
        assertEquals(DomainError.NotFound, mapper.map(http(404)))
        assertEquals(DomainError.ServerError(code = 500), mapper.map(http(500)))
        assertEquals(DomainError.ServerError(code = 503), mapper.map(http(503)))
        // 4xx codes without specific meaning stay Unknown rather than inventing one.
        assertEquals(DomainError.Unknown, mapper.map(http(418)))
    }

    @Test
    fun `maps serialization failure to InvalidData without payload contents`() {
        val mapped = mapper.map(SerializationException("Unexpected JSON token at offset 12: 'Nguyen Van A'"))

        assertTrue(mapped is DomainError.InvalidData)
        // FINTECH: the key path must not echo the exception message, which can
        // contain payload fragments (names, balances).
        assertEquals("response", (mapped as DomainError.InvalidData).keyPath)
    }

    @Test
    fun `maps pinning failure to its distinct case`() {
        assertEquals(DomainError.PinningFailure, mapper.map(SSLPeerUnverifiedException("pin mismatch")))
    }

    @Test
    fun `passes through an already-mapped DomainError`() {
        val original = DomainError.InvalidData(keyPath = "loan.principal")

        assertEquals(original, mapper.map(original))
    }

    @Test
    fun `maps anything else to Unknown`() {
        assertEquals(DomainError.Unknown, mapper.map(IllegalStateException("boom")))
    }

    @Test
    fun `mappingErrors rethrows CancellationException unmapped`() =
        runTest {
            // KOTLIN: cancellation is control flow, not failure — mapping it to a
            // DomainError would break structured concurrency (see MappingCall).
            val thrown =
                runCatching {
                    mappingErrors(mapper) { throw CancellationException("scope left") }
                }.exceptionOrNull()

            assertTrue(thrown is CancellationException)
            assertEquals("scope left", thrown?.message)
        }

    @Test
    fun `mappingErrors maps transport failures`() =
        runTest {
            val thrown =
                runCatching {
                    mappingErrors(mapper) { throw UnknownHostException() }
                }.exceptionOrNull()

            assertEquals(DomainError.Offline, thrown)
            assertTrue((thrown as DomainError).isRetryable)
        }

    private fun http(code: Int): HttpException = HttpException(Response.error<Any>(code, "".toResponseBody()))
}
