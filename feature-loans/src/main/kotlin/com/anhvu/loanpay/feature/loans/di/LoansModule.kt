package com.anhvu.loanpay.feature.loans.di

import com.anhvu.loanpay.feature.loans.LoansFeatureEntry
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * KOTLIN: @IntoSet multibinding — every feature contributes its entry to one
 * Set<FeatureEntry> the app consumes. Adding a feature module never edits app
 * code; deleting one removes its routes atomically.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class LoansModule {
    @Binds
    @IntoSet
    abstract fun bindEntry(impl: LoansFeatureEntry): FeatureEntry
}
