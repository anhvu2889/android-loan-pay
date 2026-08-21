package com.anhvu.loanpay.data.remote

import com.anhvu.loanpay.data.cache.ConditionalResult
import com.anhvu.loanpay.data.error.ErrorMapper
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Converter
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.lang.reflect.Type
import java.util.concurrent.atomic.AtomicInteger

/**
 * The conditional GET at the wire: a 304 crosses with NO body and the
 * serializer NEVER runs — proven with a counting converter, not assumed.
 */
class ConditionalGetWireTest {
    /** Spy: counts every response body that reaches the deserializer. */
    private class CountingConverterFactory(
        private val delegate: Converter.Factory,
    ) : Converter.Factory() {
        val responseBodiesDeserialized = AtomicInteger(0)

        override fun responseBodyConverter(
            type: Type,
            annotations: Array<out Annotation>,
            retrofit: Retrofit,
        ): Converter<ResponseBody, *>? {
            val inner = delegate.responseBodyConverter(type, annotations, retrofit) ?: return null
            return Converter<ResponseBody, Any?> { body ->
                responseBodiesDeserialized.incrementAndGet()
                inner.convert(body)
            }
        }

        override fun requestBodyConverter(
            type: Type,
            parameterAnnotations: Array<out Annotation>,
            methodAnnotations: Array<out Annotation>,
            retrofit: Retrofit,
        ): Converter<*, okhttp3.RequestBody>? =
            delegate.requestBodyConverter(type, parameterAnnotations, methodAnnotations, retrofit)
    }

    private lateinit var server: MockWebServer
    private lateinit var converterSpy: CountingConverterFactory
    private lateinit var repository: RetrofitLoanRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        converterSpy =
            CountingConverterFactory(
                Json { ignoreUnknownKeys = true }
                    .asConverterFactory("application/json".toMediaType()),
            )
        val api =
            Retrofit
                .Builder()
                .baseUrl(server.url("/"))
                .client(OkHttpClient.Builder().build())
                .addConverterFactory(converterSpy)
                .build()
                .create(LoanPayApi::class.java)
        repository = RetrofitLoanRepository(api, ErrorMapper())
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `a 304 never touches the serializer`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(304).build())

            val result = repository.firstPage(ifNoneMatch = "W/\"v7\"")

            assertEquals(ConditionalResult.NotModified, result)
            assertEquals(0, converterSpy.responseBodiesDeserialized.get())
            assertEquals("W/\"v7\"", server.takeRequest().headers["If-None-Match"])
        }

    @Test
    fun `a 200 with an ETag returns the body tagged with its validator`() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(200)
                    .setHeader("ETag", "W/\"v8\"")
                    .body(LOANS_BODY)
                    .build(),
            )

            val result = repository.firstPage(ifNoneMatch = "W/\"v7\"")

            val changed = result as ConditionalResult.Changed
            assertEquals("W/\"v8\"", changed.etag)
            assertEquals(
                "loan-001",
                changed.value.items
                    .single()
                    .id.value,
            )
            assertEquals(1, converterSpy.responseBodiesDeserialized.get())
        }

    @Test
    fun `an absent ETag degrades to a plain fetch`() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(200)
                    .body(LOANS_BODY)
                    .build(),
            )

            val result = repository.firstPage(ifNoneMatch = null)

            // No validator offered, none returned: the NEXT fetch is plain too.
            val changed = result as ConditionalResult.Changed
            assertNull(changed.etag)
            assertTrue("If-None-Match" !in server.takeRequest().headers.names())
        }
}

private const val LOANS_BODY =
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
