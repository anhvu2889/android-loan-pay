package com.anhvu.loanpay.data.environment

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which backend the repositories talk to.
 *
 * ARCH: the FAKE is the runtime default — demos, tests and first checkout all
 * work with zero setup. RemoteLocalhost targets the json-server twin on the
 * host machine and is flipped from the debug menu only.
 */
enum class AppEnvironment {
    FAKE_IN_PROCESS,
    REMOTE_LOCALHOST,
}

@Singleton
class EnvironmentProvider
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
        appScope: CoroutineScope,
    ) {
        /**
         * KOTLIN: stateIn(Eagerly) — repositories read environment.value
         * synchronously per call; an environment switch is rare and a stale
         * read for one frame is harmless.
         */
        val environment: StateFlow<AppEnvironment> =
            dataStore.data
                .map { preferences ->
                    preferences[KEY]?.let { runCatching { AppEnvironment.valueOf(it) }.getOrNull() }
                        ?: AppEnvironment.FAKE_IN_PROCESS
                }.stateIn(appScope, SharingStarted.Eagerly, AppEnvironment.FAKE_IN_PROCESS)

        suspend fun set(environment: AppEnvironment) {
            dataStore.edit { it[KEY] = environment.name }
        }

        private companion object {
            val KEY = stringPreferencesKey("app_environment")
        }
    }
