package com.anhvu.loanpay.feature.auth.login

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.repository.AuthRepository
import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.repository.SessionToken
import com.anhvu.loanpay.domain.session.SessionController
import com.anhvu.loanpay.domain.session.SessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeAuthRepository : AuthRepository {
        var failWith: DomainError? = null
        var logins = 0

        override suspend fun login(
            username: String,
            password: String,
        ): SessionToken {
            logins++
            failWith?.let { throw it }
            return SessionToken(value = "token-$username", expiresAt = Instant.EPOCH)
        }

        override suspend fun refresh(refreshToken: String): SessionToken =
            SessionToken(value = "refreshed", expiresAt = Instant.EPOCH)
    }

    private class FakeSessionStore : SessionStore {
        private val tokenFlow = MutableStateFlow<SessionToken?>(null)
        val saved = mutableListOf<SessionToken>()

        override val token: Flow<SessionToken?> = tokenFlow

        override suspend fun save(token: SessionToken) {
            saved += token
            tokenFlow.value = token
        }

        override suspend fun clearToken() {
            tokenFlow.value = null
        }

        override suspend fun clearAll() {
            tokenFlow.value = null
        }

        fun preload(token: SessionToken) {
            tokenFlow.value = token
        }
    }

    private class FakeSessionController : SessionController {
        var unlocks = 0

        override val state: Flow<SessionState> = flowOf(SessionState.LOGGED_OUT)

        override fun unlock() {
            unlocks++
        }

        override suspend fun logout() = Unit

        override fun appBackgrounded() = Unit

        override suspend fun appForegrounded() = Unit
    }

    private val authRepository = FakeAuthRepository()
    private val sessionStore = FakeSessionStore()
    private val sessionController = FakeSessionController()

    private fun viewModel() = AuthViewModel(authRepository, sessionStore, sessionController)

    @Test
    fun `successful login saves the token and moves to the biometric gate`() =
        runTest(dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()
            vm.onAction(AuthAction.UsernameChanged("amara"))
            vm.onAction(AuthAction.PasswordChanged("secret"))

            vm.onAction(AuthAction.Submit)
            advanceUntilIdle()

            assertTrue(vm.state.value is AuthUiState.BiometricGate)
            assertEquals("token-amara", sessionStore.saved.single().value)
            // Not unlocked yet — the gate hasn't passed.
            assertEquals(0, sessionController.unlocks)
        }

    @Test
    fun `failed login keeps the form with the error`() =
        runTest(dispatcher) {
            authRepository.failWith = DomainError.Timeout
            val vm = viewModel()
            advanceUntilIdle()
            vm.onAction(AuthAction.UsernameChanged("amara"))
            vm.onAction(AuthAction.PasswordChanged("secret"))

            vm.onAction(AuthAction.Submit)
            advanceUntilIdle()

            val form = vm.state.value as AuthUiState.LoginForm
            assertEquals(DomainError.Timeout, form.error)
            assertEquals("amara", form.username)
        }

    @Test
    fun `blank credentials cannot submit`() =
        runTest(dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()

            vm.onAction(AuthAction.Submit)
            advanceUntilIdle()

            assertEquals(0, authRepository.logins)
        }

    @Test
    fun `biometric success unlocks the session exactly once`() =
        runTest(dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()
            vm.onAction(AuthAction.UsernameChanged("amara"))
            vm.onAction(AuthAction.PasswordChanged("secret"))
            vm.onAction(AuthAction.Submit)
            advanceUntilIdle()

            vm.onAction(AuthAction.BiometricSucceeded)

            assertEquals(1, sessionController.unlocks)
            assertEquals(AuthUiState.Done, vm.state.value)
        }

    @Test
    fun `biometric failure stays on the gate with the message`() =
        runTest(dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()
            vm.onAction(AuthAction.UsernameChanged("a"))
            vm.onAction(AuthAction.PasswordChanged("b"))
            vm.onAction(AuthAction.Submit)
            advanceUntilIdle()

            vm.onAction(AuthAction.BiometricFailed("Too many attempts"))

            val gate = vm.state.value as AuthUiState.BiometricGate
            assertEquals("Too many attempts", gate.failureMessage)
            assertEquals(0, sessionController.unlocks)
        }

    @Test
    fun `biometric unavailable falls back to unlocking`() =
        runTest(dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()
            vm.onAction(AuthAction.UsernameChanged("a"))
            vm.onAction(AuthAction.PasswordChanged("b"))
            vm.onAction(AuthAction.Submit)
            advanceUntilIdle()

            vm.onAction(AuthAction.BiometricUnavailable)

            assertEquals(1, sessionController.unlocks)
            assertEquals(AuthUiState.Done, vm.state.value)
        }

    @Test
    fun `a persisted token skips the form and starts at the gate`() =
        runTest(dispatcher) {
            sessionStore.preload(SessionToken(value = "existing", expiresAt = Instant.EPOCH))

            val vm = viewModel()
            advanceUntilIdle()

            assertTrue(vm.state.value is AuthUiState.BiometricGate)
        }
}
