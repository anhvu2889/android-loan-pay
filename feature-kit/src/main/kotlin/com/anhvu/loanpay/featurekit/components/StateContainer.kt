package com.anhvu.loanpay.featurekit.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * Slot-based renderer for the four shapes every screen shares:
 * loading / error / empty / content.
 *
 * ARCH: the DISCRIMINATION stays in each feature's sealed UiState — this
 * component only renders whichever branch the caller picked. Screens keep
 * their own state vocabulary; the design system keeps the visual language.
 */
@Composable
fun StateContainer(
    modifier: Modifier = Modifier,
    loading: (@Composable () -> Unit)? = null,
    error: DomainError? = null,
    onRetry: (() -> Unit)? = null,
    empty: Boolean = false,
    emptyMessage: String = "Nothing here yet",
    content: @Composable () -> Unit,
) {
    when {
        loading != null -> loading()
        error != null -> ErrorState(error = error, onRetry = onRetry, modifier = modifier)
        empty -> EmptyState(message = emptyMessage, modifier = modifier)
        else -> content()
    }
}

/** Default centered loading state, for screens without a shimmer skeleton. */
@Composable
fun DefaultLoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().testTag("state_loading"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ErrorState(
    error: DomainError,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("state_error"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = error.userMessage,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        // WHY: the Retry button exists ONLY for retryable errors — offering
        // retry on NotFound or InvalidData trains users that retrying fixes
        // nothing.
        if (error.isRetryable && onRetry != null) {
            PrimaryButton(text = "Try again", onClick = onRetry, testTag = "state_retry")
        }
    }
}

@Composable
private fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("state_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyLarge)
    }
}

@Preview(showBackground = true)
@Composable
private fun StateContainerErrorPreview() {
    LoanPayTheme {
        StateContainer(error = DomainError.Timeout, onRetry = {}) {}
    }
}

@Preview(showBackground = true)
@Composable
private fun StateContainerNonRetryablePreview() {
    LoanPayTheme {
        StateContainer(error = DomainError.NotFound, onRetry = {}) {}
    }
}

@Preview(showBackground = true, fontScale = 2f, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StateContainerEmptyDarkLargePreview() {
    LoanPayTheme {
        StateContainer(empty = true, emptyMessage = "No loans yet") {}
    }
}
