package com.anhvu.loanpay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anhvu.loanpay.domain.session.SessionController
import com.anhvu.loanpay.domain.session.SessionState
import com.anhvu.loanpay.featurekit.navigation.PendingDestinationStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Session state for the app shell.
 *
 * KOTLIN: stateIn turns the cold session flow into a hot StateFlow scoped to
 * this ViewModel. WhileSubscribed(5s) keeps it warm across configuration
 * changes but lets it stop when the UI is really gone — the standard
 * cold-to-hot bridge. // VS-IOS: an @Observable object holding a published
 * property is "hot" by default; Kotlin makes the sharing policy an explicit,
 * tunable argument.
 */
@HiltViewModel
class AppSessionViewModel
    @Inject
    constructor(
        sessionController: SessionController,
        private val pendingDestinations: PendingDestinationStore,
    ) : ViewModel() {
        val sessionState: StateFlow<SessionState> =
            sessionController.state.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = SessionState.LOGGED_OUT,
            )

        /** Consumed exactly once — see PendingDestinationStore. */
        fun consumePendingDestination(): Any? = pendingDestinations.consume()

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
