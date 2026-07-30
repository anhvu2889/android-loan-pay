package com.anhvu.loanpay.feature.payment.di

import com.anhvu.loanpay.feature.payment.PaymentFeatureEntry
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PaymentModule {
    @Binds
    @IntoSet
    abstract fun bindEntry(impl: PaymentFeatureEntry): FeatureEntry
}
