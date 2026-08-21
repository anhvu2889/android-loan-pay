package com.anhvu.loanpay.data.remote

import com.anhvu.loanpay.data.dto.LoanDto
import com.anhvu.loanpay.data.dto.PaymentMethodDto
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * The json-server surface. Endpoints mirror db.json's top-level collections.
 *
 * WHY: /loans returns the WHOLE collection and the repository slices pages
 * client-side — json-server's pagination envelope changed across major
 * versions, and pinning the wire to "a plain array" keeps db.json portable
 * between the twins. The manual pagination machinery upstream neither knows
 * nor cares where slicing happens.
 *
 * KOTLIN: suspend functions returning DTOs directly — Retrofit throws
 * HttpException for any non-2xx BEFORE deserialization runs (status gating),
 * and the coroutine adapter turns IO failures into IOExceptions. Both funnel
 * into the one ErrorMapper.
 */
interface LoanPayApi {
    @GET("loans")
    suspend fun loans(): List<LoanDto>

    /**
     * The revalidation shape: Response<T> (not T) because a 304 has NO body —
     * the repository must see the status code and the ETag header, and the
     * converter must never run. Retrofit omits the header when
     * [ifNoneMatch] is null, which is exactly the plain-fetch degradation.
     */
    @GET("loans")
    suspend fun loansIfChanged(
        @Header("If-None-Match") ifNoneMatch: String?,
    ): Response<List<LoanDto>>

    @GET("loans/{id}")
    suspend fun loan(
        @Path("id") id: String,
    ): LoanDto

    @GET("loans/{id}")
    suspend fun loanIfChanged(
        @Path("id") id: String,
        @Header("If-None-Match") ifNoneMatch: String?,
    ): Response<LoanDto>

    @GET("paymentMethods")
    suspend fun paymentMethods(): List<PaymentMethodDto>

    @POST("payments")
    suspend fun submitPayment(
        // FINTECH: the idempotency key rides as a HEADER — visible to
        // gateways and dedup layers without parsing the body.
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: PaymentRequestDto,
    ): PaymentReceiptDto

    @POST("applications")
    suspend fun submitApplication(
        @Body request: ApplicationRequestDto,
    ): ApplicationReceiptDto

    @POST("supportCallbacks")
    suspend fun submitSupportCallback(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: SupportCallbackDto,
    ): SupportCallbackDto
}

@Serializable
data class PaymentRequestDto(
    val loanId: String,
    val methodId: String,
    /** FINTECH: money as a decimal string on the wire, here as everywhere. */
    val amount: String,
    val currency: String,
)

@Serializable
data class PaymentReceiptDto(
    val id: String? = null,
    val loanId: String? = null,
    val amount: String? = null,
    val currency: String? = null,
)

@Serializable
data class ApplicationRequestDto(
    val fullName: String,
    val nationalId: String,
    val phoneNumber: String,
    val deviceModel: String,
    val requestedAmount: String,
    val currency: String,
    val termMonths: Int,
)

@Serializable
data class ApplicationReceiptDto(
    val id: String? = null,
)

@Serializable
data class SupportCallbackDto(
    val topic: String,
    val phoneNumber: String,
    val id: String? = null,
)
