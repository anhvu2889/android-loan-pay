package com.anhvu.loanpay.data.remote

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.PageRequest
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import com.anhvu.loanpay.domain.payment.PaymentRequest
import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.repository.SessionToken
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.Instant
import java.util.Currency

/**
 * The Retrofit stack against MockWebServer: real HTTP, real interceptors,
 * real (de)serialization — only the server is scripted.
 * // VS-IOS: MockWebServer is the twin of StubURLProtocol, with one
 * difference that matters: this test exercises a REAL socket and OkHttp's
 * actual connection code, while URLProtocol stubs swap the transport out
 * underneath URLSession.
 */
class RetrofitApiIntegrationTest {
    private lateinit var server: MockWebServer

    private class FakeSessionStore : SessionStore {
        private val tokenFlow =
            MutableStateFlow<SessionToken?>(
                SessionToken(value = "test-token", expiresAt = Instant.MAX),
            )

        override val token: Flow<SessionToken?> = tokenFlow

        override suspend fun save(token: SessionToken) {
            tokenFlow.value = token
        }

        override suspend fun clearToken() {
            tokenFlow.value = null
        }

        override suspend fun clearAll() {
            tokenFlow.value = null
        }
    }

    private lateinit var api: LoanPayApi
    private val errorMapper = ErrorMapper()
    private val clock = AppClock { Instant.parse("2026-07-30T12:00:00Z") }
    private val usd = Currency.getInstance("USD")

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor(AuthInterceptor(FakeSessionStore(), CoroutineScope(Dispatchers.Unconfined)))
                .addInterceptor(CorrelationIdInterceptor())
                .build()
        val json = Json { ignoreUnknownKeys = true }
        api =
            Retrofit
                .Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(LoanPayApi::class.java)
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun loansJson(): String =
        """
        [
          {
            "id": "loan-001",
            "customerName": "Amara Okafor",
            "deviceModel": "Samsung Galaxy A15",
            "deviceImageUrl": null,
            "currency": "USD",
            "principal": "299.99",
            "outstanding": "149.99",
            "status": "ACTIVE",
            "startDate": "2026-01-15",
            "installments": []
          }
        ]
        """.trimIndent()

    @Test
    fun `200 parses into domain and carries auth plus correlation headers`() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(200)
                    .body(loansJson())
                    .build(),
            )
            val repository = RetrofitLoanRepository(api, errorMapper)

            val page = repository.loans(PageRequest.first)

            assertEquals(
                "loan-001",
                page.items
                    .single()
                    .id.value,
            )
            assertEquals(Money.of("149.99", usd), page.items.single().outstanding)
            assertTrue(page.isLast)

            val recorded = server.takeRequest()
            assertEquals("Bearer test-token", recorded.headers["Authorization"])
            assertNotNull(recorded.headers["X-Correlation-ID"])
        }

    @Test
    fun `500 maps to ServerError before any deserialization`() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(500)
                    .body("boom")
                    .build(),
            )
            val repository = RetrofitLoanRepository(api, errorMapper)

            val error = runCatching { repository.loans(PageRequest.first) }.exceptionOrNull()

            assertEquals(DomainError.ServerError(code = 500), error)
        }

    @Test
    fun `401 maps to Unauthorized`() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(401)
                    .body("")
                    .build(),
            )
            val repository = RetrofitLoanRepository(api, errorMapper)

            val error = runCatching { repository.loan(LoanId("loan-001")) }.exceptionOrNull()

            assertEquals(DomainError.Unauthorized, error)
        }

    @Test
    fun `a dead server maps to Offline`() =
        runTest {
            server.close()
            val repository = RetrofitLoanRepository(api, errorMapper)

            val error = runCatching { repository.loans(PageRequest.first) }.exceptionOrNull()

            assertEquals(DomainError.Offline, error)
        }

    @Test
    fun `malformed json maps to InvalidData without payload contents`() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(200)
                    .body("{not json[")
                    .build(),
            )
            val repository = RetrofitLoanRepository(api, errorMapper)

            val error = runCatching { repository.loans(PageRequest.first) }.exceptionOrNull()

            assertTrue(error is DomainError.InvalidData)
            assertEquals("response", (error as DomainError.InvalidData).keyPath)
        }

    @Test
    fun `payment POST carries the Idempotency-Key header and the string amount`() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(201)
                    .body("""{"id":"pay-1","loanId":"loan-001","amount":"50.50","currency":"USD"}""")
                    .build(),
            )
            val repository = RetrofitPaymentRepository(api, errorMapper, clock)

            val receipt =
                repository.submit(
                    PaymentRequest(
                        loanId = LoanId("loan-001"),
                        methodId = PaymentMethodId("pm-1"),
                        amount = Money.of("50.50", usd),
                        idempotencyKey = IdempotencyKey("key-abc-123"),
                    ),
                )

            assertEquals("pay-1", receipt.receiptId)
            val recorded = server.takeRequest()
            assertEquals("key-abc-123", recorded.headers["Idempotency-Key"])
            val body = recorded.body?.utf8()
            assertTrue(body!!.contains("\"amount\":\"50.50\""))
        }
}
