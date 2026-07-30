package com.anhvu.loanpay.feature.support.di

import com.anhvu.loanpay.feature.support.SupportFeatureEntry
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SupportModule {
    @Binds
    @IntoSet
    abstract fun bindEntry(impl: SupportFeatureEntry): FeatureEntry
}
