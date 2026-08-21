package com.anhvu.loanpay.data.di

import com.anhvu.loanpay.data.analytics.ConsoleAnalytics
import com.anhvu.loanpay.data.cache.ConditionalLoanReads
import com.anhvu.loanpay.data.cache.SwrLoanRepository
import com.anhvu.loanpay.data.connectivity.AndroidConnectivityMonitor
import com.anhvu.loanpay.data.download.StatementSource
import com.anhvu.loanpay.data.download.SwitchingStatementSource
import com.anhvu.loanpay.data.download.WorkManagerStatementDownloads
import com.anhvu.loanpay.data.environment.SwitchingLoanApplicationRepository
import com.anhvu.loanpay.data.environment.SwitchingLoanRepository
import com.anhvu.loanpay.data.environment.SwitchingOutboxDelivery
import com.anhvu.loanpay.data.environment.SwitchingPaymentRepository
import com.anhvu.loanpay.data.fake.FakeAuthRepository
import com.anhvu.loanpay.data.flags.DataStoreFeatureFlagProvider
import com.anhvu.loanpay.data.logging.LogcatLogger
import com.anhvu.loanpay.data.oauth.DataStoreLoginModeProvider
import com.anhvu.loanpay.data.oauth.OAuthFlowCoordinator
import com.anhvu.loanpay.data.oauth.SwitchingTokenExchanger
import com.anhvu.loanpay.data.oauth.TokenExchanger
import com.anhvu.loanpay.data.outbox.FileOutboxStorage
import com.anhvu.loanpay.data.outbox.OutboxDelivery
import com.anhvu.loanpay.data.outbox.OutboxStorage
import com.anhvu.loanpay.data.outbox.OutboxWorkScheduler
import com.anhvu.loanpay.data.outbox.PersistentOutbox
import com.anhvu.loanpay.data.outbox.WorkManagerOutboxScheduler
import com.anhvu.loanpay.data.security.KeystoreSessionStore
import com.anhvu.loanpay.data.session.SessionManager
import com.anhvu.loanpay.domain.analytics.AnalyticsClient
import com.anhvu.loanpay.domain.auth.LoginModeProvider
import com.anhvu.loanpay.domain.auth.OAuthClient
import com.anhvu.loanpay.domain.connectivity.ConnectivityMonitor
import com.anhvu.loanpay.domain.flags.FeatureFlagProvider
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.outbox.Outbox
import com.anhvu.loanpay.domain.repository.AuthRepository
import com.anhvu.loanpay.domain.repository.LoanApplicationRepository
import com.anhvu.loanpay.domain.repository.LoanRepository
import com.anhvu.loanpay.domain.repository.LoanSnapshots
import com.anhvu.loanpay.domain.repository.PaymentRepository
import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.repository.StatementDownloads
import com.anhvu.loanpay.domain.session.SessionController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * ARCH: the fake backend is the RUNTIME DEFAULT, not a test double — the app
 * boots against it, demos run on it, and the Retrofit implementations slot in
 * later behind the same interfaces via the debug menu's environment switch.
 */
@Module
@InstallIn(SingletonComponent::class)
// A Hilt module IS a list of bindings; counting them as "functions" measures
// the object graph's size, not this class's complexity.
@Suppress("TooManyFunctions")
internal abstract class DataModule {
    @Binds
    abstract fun bindLoanRepository(impl: SwitchingLoanRepository): LoanRepository

    @Binds
    abstract fun bindPaymentRepository(impl: SwitchingPaymentRepository): PaymentRepository

    @Binds
    abstract fun bindAuthRepository(impl: FakeAuthRepository): AuthRepository

    @Binds
    abstract fun bindLoanApplicationRepository(impl: SwitchingLoanApplicationRepository): LoanApplicationRepository

    @Binds
    abstract fun bindFeatureFlagProvider(impl: DataStoreFeatureFlagProvider): FeatureFlagProvider

    @Binds
    abstract fun bindLogger(impl: LogcatLogger): AppLogger

    @Binds
    abstract fun bindAnalytics(impl: ConsoleAnalytics): AnalyticsClient

    @Binds
    abstract fun bindOutbox(impl: PersistentOutbox): Outbox

    @Binds
    abstract fun bindOutboxStorage(impl: FileOutboxStorage): OutboxStorage

    @Binds
    abstract fun bindOutboxDelivery(impl: SwitchingOutboxDelivery): OutboxDelivery

    @Binds
    abstract fun bindOutboxWorkScheduler(impl: WorkManagerOutboxScheduler): OutboxWorkScheduler

    @Binds
    abstract fun bindSessionStore(impl: KeystoreSessionStore): SessionStore

    @Binds
    abstract fun bindSessionController(impl: SessionManager): SessionController

    @Binds
    abstract fun bindLoanSnapshots(impl: SwrLoanRepository): LoanSnapshots

    @Binds
    abstract fun bindConditionalLoanReads(impl: SwitchingLoanRepository): ConditionalLoanReads

    @Binds
    abstract fun bindStatementSource(impl: SwitchingStatementSource): StatementSource

    @Binds
    abstract fun bindStatementDownloads(impl: WorkManagerStatementDownloads): StatementDownloads

    @Binds
    abstract fun bindOAuthClient(impl: OAuthFlowCoordinator): OAuthClient

    @Binds
    abstract fun bindTokenExchanger(impl: SwitchingTokenExchanger): TokenExchanger

    @Binds
    abstract fun bindLoginModeProvider(impl: DataStoreLoginModeProvider): LoginModeProvider

    @Binds
    abstract fun bindConnectivityMonitor(impl: AndroidConnectivityMonitor): ConnectivityMonitor
}
