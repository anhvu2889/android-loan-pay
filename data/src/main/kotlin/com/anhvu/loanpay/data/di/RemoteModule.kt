package com.anhvu.loanpay.data.di

import com.anhvu.loanpay.data.remote.AuthInterceptor
import com.anhvu.loanpay.data.remote.CorrelationIdInterceptor
import com.anhvu.loanpay.data.remote.LoanPayApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.CertificatePinner
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object RemoteModule {
    /**
     * 10.0.2.2 is the emulator's alias for the host machine's localhost —
     * where scripts/mock-server runs json-server on :3000.
     */
    private const val BASE_URL = "http://10.0.2.2:3000/"

    /**
     * FINTECH: certificate pinning via SPKI hashes. Two pins ALWAYS — the
     * active key and a backup whose private key sits offline. Pinning without
     * a rotation plan is a scheduled outage: the day the cert rotates without
     * the new pin already shipped, every install bricks its own networking.
     * The rotation runbook lives in SECURITY.md.
     *
     * The DEBUG "bypass" is scoping, not a flag: CertificatePinner pins BY
     * HOSTNAME, and only the production host is listed — the 10.0.2.2 mock
     * server is untouched because it is simply not pinned. A pin mismatch
     * surfaces as SSLPeerUnverifiedException → DomainError.PinningFailure,
     * its own case, never mistaken for a flaky connection.
     * // VS-IOS: OkHttp makes this declarative; the twin implements the same
     * checks by hand in a URLSession delegate's challenge handler.
     */
    private val certificatePinner =
        CertificatePinner
            .Builder()
            .add(PRODUCTION_HOST, "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
            .add(PRODUCTION_HOST, "sha256/BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=")
            .build()

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        correlationIdInterceptor: CorrelationIdInterceptor,
    ): OkHttpClient =
        OkHttpClient
            .Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(correlationIdInterceptor)
            .certificatePinner(certificatePinner)
            // WHY: no body-logging interceptor even in debug — response bodies
            // are loan books full of PII; logcat is not a place for them.
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun provideLoanPayApi(client: OkHttpClient): LoanPayApi {
        val json = Json { ignoreUnknownKeys = true }
        return Retrofit
            .Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(LoanPayApi::class.java)
    }

    private const val CALL_TIMEOUT_SECONDS = 10L

    /** Placeholder production host — pins are per-host, so only this one is pinned. */
    private const val PRODUCTION_HOST = "api.loanpay.example"
}
