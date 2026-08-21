package com.anhvu.loanpay.feature.auth.login

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.anhvu.loanpay.domain.auth.LoginMode
import com.anhvu.loanpay.featurekit.components.PrimaryButton
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * Login + biometric gate. The credentials form is a stub against the fake
 * backend; the interesting part is the sequence — credentials prove WHO you
 * are once, biometrics prove it's STILL you on every process start.
 */
@Composable
fun LoginScreen(
    state: AuthUiState,
    onAction: (AuthAction) -> Unit,
    onAuthenticated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is AuthUiState.LoginForm -> LoginForm(state = state, onAction = onAction, modifier = modifier)
        is AuthUiState.BiometricGate -> BiometricGate(state = state, onAction = onAction, modifier = modifier)
        AuthUiState.Done ->
            LaunchedEffect(Unit) {
                onAuthenticated()
            }
    }
}

@Composable
private fun LoginForm(
    state: AuthUiState.LoginForm,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.loginMode == LoginMode.OAUTH) {
        OAuthLogin(state = state, onAction = onAction, modifier = modifier)
        return
    }
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("login_form"),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Welcome to LoanPay", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = state.username,
            onValueChange = { onAction(AuthAction.UsernameChanged(it)) },
            label = { Text("Username") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("login_username"),
        )
        OutlinedTextField(
            value = state.password,
            onValueChange = { onAction(AuthAction.PasswordChanged(it)) },
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("login_password"),
        )
        if (state.error != null) {
            Text(
                text = state.error.userMessage,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp).testTag("login_error"),
            )
        }
        PrimaryButton(
            text = "Sign in",
            onClick = { onAction(AuthAction.Submit) },
            enabled = state.canSubmit,
            loading = state.submitting,
            testTag = "login_submit",
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }
}

/**
 * The OAuth front door: one button that hands off to the mock IdP in a
 * Custom Tab. The code + state come back through the hardened
 * loanpay://oauth/callback deep link; this screen just waits.
 */
@Composable
private fun OAuthLogin(
    state: AuthUiState.LoginForm,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("oauth_login"),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Welcome to LoanPay", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Sign in securely in your browser. You'll come straight back here.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (state.error != null) {
            Text(
                text = state.error.userMessage,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp).testTag("oauth_error"),
            )
        }
        PrimaryButton(
            text = "Sign in with LoanPay ID",
            onClick = { onAction(AuthAction.StartOAuth) },
            loading = state.submitting,
            testTag = "oauth_signin",
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }
}

/**
 * KOTLIN: BiometricPrompt is an Activity-scoped framework dialog, not a
 * composable — the LaunchedEffect bridges the two worlds, firing the prompt
 * once per gate entry and translating callbacks into actions.
 * // VS-IOS: LocalAuthentication's LAContext.evaluatePolicy is the same
 * imperative island inside declarative UI.
 */
@Composable
private fun BiometricGate(
    state: AuthUiState.BiometricGate,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        launchBiometricPrompt(context, onAction)
    }
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("biometric_gate"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.Fingerprint,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Unlock LoanPay",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 16.dp),
        )
        if (state.failureMessage != null) {
            Text(
                text = state.failureMessage,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        PrimaryButton(
            text = "Try again",
            onClick = { launchBiometricPrompt(context, onAction) },
            testTag = "biometric_retry",
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }
}

private fun launchBiometricPrompt(
    context: Context,
    onAction: (AuthAction) -> Unit,
) {
    val activity = context.findFragmentActivity()
    val authenticators = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    val canAuthenticate = BiometricManager.from(context).canAuthenticate(authenticators)
    if (activity == null || canAuthenticate != BiometricManager.BIOMETRIC_SUCCESS) {
        // Documented fallback: no sensor / nothing enrolled ⇒ the gate steps
        // aside rather than locking the user out (see AuthAction docs).
        onAction(AuthAction.BiometricUnavailable)
        return
    }
    val prompt =
        BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onAction(AuthAction.BiometricSucceeded)
                }

                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence,
                ) {
                    onAction(AuthAction.BiometricFailed(errString.toString()))
                }
            },
        )
    prompt.authenticate(
        BiometricPrompt.PromptInfo
            .Builder()
            .setTitle("Unlock LoanPay")
            .setSubtitle("Confirm it's you to view your loans")
            .setAllowedAuthenticators(authenticators)
            .build(),
    )
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}

@Preview(showBackground = true)
@Composable
private fun LoginFormPreview() {
    LoanPayTheme {
        LoginScreen(state = AuthUiState.LoginForm(username = "amara"), onAction = {}, onAuthenticated = {})
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun BiometricGatePreview() {
    LoanPayTheme {
        LoginScreen(state = AuthUiState.BiometricGate(), onAction = {}, onAuthenticated = {})
    }
}
