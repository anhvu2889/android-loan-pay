package com.anhvu.loanpay.domain.flags

import kotlinx.coroutines.flow.Flow

interface FeatureFlagProvider {
    /**
     * KOTLIN: a Flow, not a snapshot Boolean — the payments kill switch must
     * take effect on screens that are ALREADY open, so consumers observe
     * rather than read-once.
     */
    fun isEnabled(flag: FeatureFlag): Flow<Boolean>

    suspend fun setEnabled(
        flag: FeatureFlag,
        enabled: Boolean,
    )
}
