package com.anhvu.loanpay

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
}
