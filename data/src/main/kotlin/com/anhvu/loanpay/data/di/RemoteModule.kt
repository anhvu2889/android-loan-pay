package com.anhvu.loanpay.data.di

import com.anhvu.loanpay.data.remote.AuthInterceptor
import com.anhvu.loanpay.data.remote.CorrelationIdInterceptor
import com.anhvu.loanpay.data.remote.LoanPayApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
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
}
