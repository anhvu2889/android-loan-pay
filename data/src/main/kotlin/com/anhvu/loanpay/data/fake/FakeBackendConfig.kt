package com.anhvu.loanpay.data.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runtime knobs for the in-process fake backend, mutated by the debug menu.
 *
 * KOTLIN: state lives in a StateFlow so the debug menu UI observes the same
 * source of truth the gateway reads — no snapshot copies to drift apart.
 */
@Singleton
class FakeBackendConfig
    @Inject
    constructor() {
        private val mutableModes = MutableStateFlow<Map<FakeEndpoint, FailureMode>>(emptyMap())

        val modes: StateFlow<Map<FakeEndpoint, FailureMode>> = mutableModes

        /**
         * Base latency for every fake call. Non-zero by default because a
         * 0ms backend hides every loading state and race the real app has.
         */
        val baseLatencyMillis: Long = DEFAULT_LATENCY_MILLIS

        fun mode(endpoint: FakeEndpoint): FailureMode = mutableModes.value[endpoint] ?: FailureMode.None

        fun setMode(
            endpoint: FakeEndpoint,
            mode: FailureMode,
        ) {
            mutableModes.update { it + (endpoint to mode) }
        }

        fun reset() {
            mutableModes.value = emptyMap()
        }

        private companion object {
            const val DEFAULT_LATENCY_MILLIS = 600L
        }
    }
