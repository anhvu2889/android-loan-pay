package com.anhvu.loanpay.data.oauth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.anhvu.loanpay.domain.auth.LoginMode
import com.anhvu.loanpay.domain.auth.LoginModeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** STUB unless the debug menu says otherwise; persists like the environment switch. */
@Singleton
class DataStoreLoginModeProvider
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : LoginModeProvider {
        override val mode: Flow<LoginMode> =
            dataStore.data.map { preferences ->
                preferences[KEY]?.let { runCatching { LoginMode.valueOf(it) }.getOrNull() }
                    ?: LoginMode.STUB
            }

        override suspend fun set(mode: LoginMode) {
            dataStore.edit { it[KEY] = mode.name }
        }

        private companion object {
            val KEY = stringPreferencesKey("login_mode")
        }
    }
