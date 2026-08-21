package com.anhvu.loanpay.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.anhvu.loanpay.data.cache.FileLoanCache
import com.anhvu.loanpay.data.cache.LoanCache
import com.anhvu.loanpay.data.cache.TwoTierLoanCache
import com.anhvu.loanpay.data.session.SessionPolicy
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import com.anhvu.loanpay.domain.payment.IdempotencyKeyGenerator
import com.anhvu.loanpay.domain.retry.RetryPolicy
import com.anhvu.loanpay.domain.time.AppClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DataProvidersModule {
    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create {
            context.preferencesDataStoreFile("loanpay_settings")
        }

    /** The production clock. Tests inject fixed clocks instead. */
    @Provides
    @Singleton
    fun provideClock(): AppClock = AppClock { Instant.now() }

    /** One CSPRNG for PKCE verifiers and OAuth state — the seam tests replace. */
    @Provides
    @Singleton
    fun provideSecureRandom(): SecureRandom = SecureRandom()

    /**
     * FINTECH: UUIDv4 per key — unguessable and collision-free. The generator
     * is the injection seam; the VALUE's lifecycle rules live where the key
     * is held (the payment ViewModel).
     */
    @Provides
    @Singleton
    fun provideIdempotencyKeyGenerator(): IdempotencyKeyGenerator =
        IdempotencyKeyGenerator { IdempotencyKey(UUID.randomUUID().toString()) }

    @Provides
    @Singleton
    fun provideRetryPolicy(): RetryPolicy = RetryPolicy.initialLoad

    @Provides
    @Singleton
    fun provideSessionPolicy(): SessionPolicy = SessionPolicy.default

    /** Two-tier assembly: memory in front, the file as the cold-start source. */
    @Provides
    @Singleton
    fun provideLoanCache(persistent: FileLoanCache): LoanCache = TwoTierLoanCache(persistent)

    /**
     * App-lifetime scope for work no screen owns (outbox drains). SupervisorJob:
     * one failed drain must not kill the scope.
     */
    @Provides
    @Singleton
    fun provideAppScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
