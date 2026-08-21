package com.anhvu.loanpay.data.remote

import com.anhvu.loanpay.data.cache.CacheEntry
import com.anhvu.loanpay.data.cache.LoanCache
import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.security.LogoutSweep
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page
import com.anhvu.loanpay.domain.model.PageRequest
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.outbox.Outbox
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import com.anhvu.loanpay.domain.outbox.OutboxOperationId
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import com.anhvu.loanpay.domain.payment.PaymentRequest
import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.repository.SessionToken
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.Instant
import java.util.Currency
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The single-flight refresh invariant, proven at the wire: N concurrent
 * 401s → exactly ONE recorded /token request, N replays, zero refresh
 * loops — and a rejected refresh lands in the legacy teardown
 * (Unauthorized + logout sweep), byte-for-byte the old behavior.
 *
 * Coordination uses latches on the SERVER side — the /token response is
 * gated until every client has taken its 401 — so overlap is forced, not
 * raced. Zero sleeps, zero real delays.
 */
class TokenRefreshAuthenticatorTest {
    private companion object {
        const val STALE = "stale-access"
        const val FRESH = "fresh-access"
        const val REFRESH = "refresh-token-0001-valid"
        const val ROTATED = "refresh-token-0002-next"
        const val WAIT_SECONDS = 10L
    }

    private lateinit var server: MockWebServer
    private lateinit var scripted: ScriptedServer
    private lateinit var sessionStore: SweepingSessionStore
    private lateinit var cache: CountingCache
    private lateinit var outbox: CountingOutbox
    private lateinit var api: LoanPayApi

    private val errorMapper = ErrorMapper()
    private val clock = AppClock { Instant.parse("2026-08-21T12:00:00Z") }
    private val usd = Currency.getInstance("USD")

    @Before
    fun setUp() {
        server = MockWebServer()
        scripted = ScriptedServer()
        server.dispatcher = scripted
        server.start()
        cache = CountingCache()
        outbox = CountingOutbox()
        sessionStore =
            SweepingSessionStore(
                initial = SessionToken(value = STALE, expiresAt = Instant.MAX, refreshValue = REFRESH),
                sweep = LogoutSweep(cache) { outbox },
            )
        val converter =
            Json { ignoreUnknownKeys = true }
                .asConverterFactory("application/json".toMediaType())
        val tokenApi =
            Retrofit
                .Builder()
                .baseUrl(server.url("/"))
                .client(OkHttpClient.Builder().build())
                .addConverterFactory(converter)
                .build()
                .create(TokenApi::class.java)
        val authenticator =
            TokenRefreshAuthenticator(
                sessionStore = sessionStore,
                tokenRefresher = RemoteTokenRefresher(tokenApi, errorMapper, clock),
                logger = SilentLogger,
            )
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor(AuthInterceptor(sessionStore, CoroutineScope(Dispatchers.Unconfined)))
                .addInterceptor(CorrelationIdInterceptor())
                .authenticator(authenticator)
                .build()
        api =
            Retrofit
                .Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .addConverterFactory(converter)
                .build()
                .create(LoanPayApi::class.java)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `N concurrent 401s produce exactly one token refresh and N replays`() {
        // /token answers only after all three clients have taken their 401 —
        // the refresh overlaps every caller by construction.
        scripted.gate401s = CountDownLatch(3)
        val repository = RetrofitLoanRepository(api, errorMapper)

        val pages =
            runBlocking {
                (1..3)
                    .map { async(Dispatchers.IO) { repository.loans(PageRequest.first) } }
                    .map { it.await() }
            }

        pages.forEach { page ->
            assertEquals(
                "loan-001",
                page.items
                    .single()
                    .id.value,
            )
        }
        assertEquals(1, scripted.tokenRequests.get())
        // The session now holds the rotated pair.
        assertEquals(FRESH, sessionStore.current?.value)
        assertEquals(ROTATED, sessionStore.current?.refreshValue)
    }

    @Test
    fun `refresh rejection surfaces Unauthorized to all callers and runs the logout sweep`() {
        scripted.refreshSucceeds = false
        scripted.gate401s = CountDownLatch(2)
        val repository = RetrofitLoanRepository(api, errorMapper)

        val errors =
            runBlocking {
                (1..2)
                    .map {
                        async(Dispatchers.IO) {
                            runCatching { repository.loans(PageRequest.first) }.exceptionOrNull()
                        }
                    }.map { it.await() }
            }

        errors.forEach { assertEquals(DomainError.Unauthorized, it) }
        assertEquals(1, scripted.tokenRequests.get())
        // End to end: the rejected refresh ran the ONE logout sweep — token,
        // cached loans (PII), outbox — exactly the legacy teardown.
        assertEquals(1, cache.clears.get())
        assertEquals(1, outbox.clears.get())
        assertNull(sessionStore.current)
    }

    @Test
    fun `replayed payment carries the byte-identical Idempotency-Key`() {
        val repository = RetrofitPaymentRepository(api, errorMapper, clock)

        val receipt =
            runBlocking {
                repository.submit(
                    PaymentRequest(
                        loanId = LoanId("loan-001"),
                        methodId = PaymentMethodId("pm-1"),
                        amount = Money.of("50.50", usd),
                        idempotencyKey = IdempotencyKey("key-abc-123"),
                    ),
                )
            }

        assertEquals("pay-1", receipt.receiptId)
        val recorded = scripted.paymentRequests.toList()
        assertEquals(2, recorded.size)
        // FINTECH: the replay is the SAME payment attempt — the Authenticator
        // re-sends the original request, so the key (and body) match byte for
        // byte and the server dedupes instead of charging twice.
        assertEquals("key-abc-123", recorded[0].headers["Idempotency-Key"])
        assertEquals("key-abc-123", recorded[1].headers["Idempotency-Key"])
        assertEquals(recorded[0].body?.utf8(), recorded[1].body?.utf8())
        assertEquals("Bearer $FRESH", recorded[1].headers["Authorization"])
    }

    @Test
    fun `a second 401 after a successful refresh is terminal - no refresh loop`() {
        // The refresh succeeds but the server STILL rejects the fresh token —
        // a permissions problem no amount of refreshing can fix.
        scripted.acceptFreshToken = false
        val repository = RetrofitLoanRepository(api, errorMapper)

        val error =
            runBlocking { runCatching { repository.loans(PageRequest.first) }.exceptionOrNull() }

        assertEquals(DomainError.Unauthorized, error)
        assertEquals(1, scripted.tokenRequests.get())
    }

    @Test
    fun `cancelling one caller does not poison the shared refresh`() {
        val cancelDone = CountDownLatch(1)
        scripted.gate401s = CountDownLatch(3)
        scripted.extraTokenGate = cancelDone
        val repository = RetrofitLoanRepository(api, errorMapper)

        val survivors =
            runBlocking {
                val doomed = async(Dispatchers.IO) { repository.loans(PageRequest.first) }
                val jobs = (1..2).map { async(Dispatchers.IO) { repository.loans(PageRequest.first) } }
                // All three callers are parked in 401 recovery; kill one, then
                // let the shared refresh answer.
                check(scripted.gate401s.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "401s never arrived" }
                doomed.cancel()
                cancelDone.countDown()
                jobs.map { it.await() }
            }

        survivors.forEach { page ->
            assertEquals(
                "loan-001",
                page.items
                    .single()
                    .id.value,
            )
        }
        assertEquals(1, scripted.tokenRequests.get())
    }

    /**
     * The scripted backend. Data requests 401 unless they carry the current
     * valid token; /token waits for [gate401s] (counted down once per served
     * 401) and [extraTokenGate] before answering, so tests can force every
     * client through its 401 while the refresh is still in flight.
     */
    private class ScriptedServer : Dispatcher() {
        @Volatile var refreshSucceeds: Boolean = true

        @Volatile var acceptFreshToken: Boolean = true

        @Volatile var gate401s: CountDownLatch = CountDownLatch(0)

        @Volatile var extraTokenGate: CountDownLatch = CountDownLatch(0)

        /**
         * The server is AHEAD of the client from the first request — the
         * client's token is stale by construction, exactly the wake-after-
         * expiry scenario the refresh exists for.
         */
        @Volatile private var validToken: String = FRESH

        val tokenRequests = AtomicInteger(0)
        val paymentRequests = ConcurrentLinkedQueue<RecordedRequest>()

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.url.encodedPath
            if (path == "/token") return dispatchToken()
            if (path == "/payments") paymentRequests.add(request)
            val bearer = request.headers["Authorization"]?.removePrefix("Bearer ")
            if (bearer != validToken || !acceptFreshToken) {
                gate401s.countDown()
                return MockResponse
                    .Builder()
                    .code(401)
                    .body("")
                    .build()
            }
            return when (path) {
                "/payments" ->
                    MockResponse
                        .Builder()
                        .code(201)
                        .body("""{"id":"pay-1","loanId":"loan-001","amount":"50.50","currency":"USD"}""")
                        .build()
                else ->
                    MockResponse
                        .Builder()
                        .code(200)
                        .body(LOANS_JSON)
                        .build()
            }
        }

        private fun dispatchToken(): MockResponse {
            tokenRequests.incrementAndGet()
            check(gate401s.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "401 gate never opened" }
            check(extraTokenGate.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "extra gate never opened" }
            return if (refreshSucceeds) {
                validToken = FRESH
                MockResponse
                    .Builder()
                    .code(200)
                    .body("""{"access_token":"$FRESH","refresh_token":"$ROTATED","expires_in":300}""")
                    .build()
            } else {
                MockResponse
                    .Builder()
                    .code(401)
                    .body("""{"error":"invalid_grant"}""")
                    .build()
            }
        }
    }

    /** In-memory store whose clearAll runs the REAL LogoutSweep — end to end. */
    private class SweepingSessionStore(
        initial: SessionToken?,
        private val sweep: LogoutSweep,
    ) : SessionStore {
        private val tokenFlow = MutableStateFlow(initial)

        val current: SessionToken? get() = tokenFlow.value

        override val token: Flow<SessionToken?> = tokenFlow

        override suspend fun save(token: SessionToken) {
            tokenFlow.value = token
        }

        override suspend fun clearToken() {
            tokenFlow.value = null
        }

        override suspend fun clearAll() {
            clearToken()
            sweep.wipeUserData()
        }
    }

    private class CountingCache : LoanCache {
        val clears = AtomicInteger(0)

        override suspend fun readFirstPage(): CacheEntry<Page<Loan>>? = null

        override suspend fun writeFirstPage(
            page: Page<Loan>,
            storedAt: Instant,
            etag: String?,
        ) = Unit

        override suspend fun readLoan(id: LoanId): CacheEntry<Loan>? = null

        override suspend fun writeLoan(
            loan: Loan,
            storedAt: Instant,
            etag: String?,
        ) = Unit

        override suspend fun touchFirstPage(freshAt: Instant) = Unit

        override suspend fun touchLoan(
            id: LoanId,
            freshAt: Instant,
        ) = Unit

        override suspend fun clear() {
            clears.incrementAndGet()
        }
    }

    private class CountingOutbox : Outbox {
        val clears = AtomicInteger(0)

        override suspend fun enqueue(payload: OutboxPayload): OutboxOperation = error("unused")

        override fun operations(): Flow<List<OutboxOperation>> = MutableStateFlow(emptyList())

        override suspend fun retry(id: OutboxOperationId) = Unit

        override suspend fun drain() = Unit

        override suspend fun clear() {
            clears.incrementAndGet()
        }
    }

    private object SilentLogger : AppLogger {
        override fun debug(
            category: LogCategory,
            message: String,
        ) = Unit

        override fun warn(
            category: LogCategory,
            message: String,
        ) = Unit

        override fun error(
            category: LogCategory,
            message: String,
            throwable: Throwable?,
        ) = Unit
    }
}

private const val LOANS_JSON =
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
    """
