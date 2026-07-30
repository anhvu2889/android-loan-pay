package com.anhvu.loanpay.data.flags

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.anhvu.loanpay.domain.flags.FeatureFlag
import com.anhvu.loanpay.domain.flags.FeatureFlagProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Flag state persisted in Preferences DataStore, so a kill switch flipped in
 * the debug menu survives process death — an incident control that resets
 * itself on restart is not a control.
 *
 * WHY: no remote-config SDK on purpose; the provider interface is where one
 * would plug in. The DataStore layer would then become the local override /
 * cache tier under the remote source.
 */
@Singleton
class DataStoreFeatureFlagProvider
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : FeatureFlagProvider {
        override fun isEnabled(flag: FeatureFlag): Flow<Boolean> =
            dataStore.data
                .map { preferences -> preferences[flag.preferenceKey] ?: flag.defaultValue }
                // KOTLIN: DataStore emits on EVERY preferences change; without
                // distinctUntilChanged, toggling an unrelated flag would re-emit
                // (and recompose) every flag consumer in the app.
                .distinctUntilChanged()

        override suspend fun setEnabled(
            flag: FeatureFlag,
            enabled: Boolean,
        ) {
            dataStore.edit { preferences -> preferences[flag.preferenceKey] = enabled }
        }

        private val FeatureFlag.preferenceKey: Preferences.Key<Boolean>
            get() = booleanPreferencesKey("flag_$key")
    }
