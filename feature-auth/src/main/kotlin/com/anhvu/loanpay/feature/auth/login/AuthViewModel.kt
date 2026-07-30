package com.anhvu.loanpay.feature.auth.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.repository.AuthRepository
import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.session.SessionController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val sessionStore: SessionStore,
        private val sessionController: SessionController,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow<AuthUiState>(AuthUiState.LoginForm())
        val state: StateFlow<AuthUiState> = mutableState

        init {
            viewModelScope.launch {
                // A persisted token means this process is LOCKED, not logged
                // out — skip the form, go straight to the biometric gate.
                if (sessionStore.token.first() != null) {
                    mutableState.value = AuthUiState.BiometricGate()
                }
            }
        }

        fun onAction(action: AuthAction) {
            when (action) {
                is AuthAction.UsernameChanged ->
                    updateForm { it.copy(username = action.value, error = null) }
                is AuthAction.PasswordChanged ->
                    updateForm { it.copy(password = action.value, error = null) }
                AuthAction.Submit -> submit()
                AuthAction.BiometricSucceeded -> unlock()
                is AuthAction.BiometricFailed ->
                    mutableState.value = AuthUiState.BiometricGate(failureMessage = action.message)
                AuthAction.BiometricUnavailable -> unlock()
            }
        }

        private fun submit() {
            val form = mutableState.value as? AuthUiState.LoginForm ?: return
            if (!form.canSubmit) return
            mutableState.value = form.copy(submitting = true, error = null)
            viewModelScope.launch {
                try {
                    val token = authRepository.login(form.username.trim(), form.password)
                    // FINTECH: the token goes into Keystore-backed storage the
                    // moment it exists — it never sits in a plain field longer
                    // than this call. // VS-IOS: same rule as writing straight
                    // into the Keychain.
                    sessionStore.save(token)
                    mutableState.value = AuthUiState.BiometricGate()
                } catch (error: DomainError) {
                    updateForm { it.copy(submitting = false, error = error) }
                }
            }
        }

        private fun unlock() {
            sessionController.unlock()
            mutableState.value = AuthUiState.Done
        }

        private fun updateForm(transform: (AuthUiState.LoginForm) -> AuthUiState.LoginForm) {
            mutableState.update { current ->
                if (current is AuthUiState.LoginForm) transform(current) else current
            }
        }
    }
