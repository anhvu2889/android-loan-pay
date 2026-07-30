package com.anhvu.loanpay

import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import com.anhvu.loanpay.featurekit.navigation.DeepLinkDispatcher
import com.anhvu.loanpay.featurekit.navigation.PendingDestinationStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object AppModule {
    /** Provided here because :feature-kit deliberately carries no DI runtime. */
    @Provides
    @Singleton
    fun providePendingDestinationStore(): PendingDestinationStore = PendingDestinationStore()

    /**
     * ARCH: the dispatcher's prefix table is ASSEMBLED from FeatureEntry
     * registrations — a feature that ships a handler is linkable, one that
     * doesn't isn't, and the app module edits nothing either way.
     */
    @Provides
    @Singleton
    fun provideDeepLinkDispatcher(
        entries: Set<@JvmSuppressWildcards FeatureEntry>,
        logger: AppLogger,
    ): DeepLinkDispatcher = DeepLinkDispatcher(entries.mapNotNull { it.deepLinkHandler }, logger)
}
