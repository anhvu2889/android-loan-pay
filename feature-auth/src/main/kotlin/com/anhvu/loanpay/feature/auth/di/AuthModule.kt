package com.anhvu.loanpay.feature.auth.di

import com.anhvu.loanpay.feature.auth.AuthFeatureEntry
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class AuthModule {
    @Binds
    @IntoSet
    abstract fun bindEntry(impl: AuthFeatureEntry): FeatureEntry
}
