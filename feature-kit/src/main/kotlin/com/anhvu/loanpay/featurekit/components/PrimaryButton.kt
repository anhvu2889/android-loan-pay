package com.anhvu.loanpay.featurekit.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * The app's primary action button.
 *
 * WHY: while [loading] the button is DISABLED and shows a spinner — the
 * first line of defense against double-submission. (The second line is the
 * ViewModel's state guard; UI affordances are never the only guard on a
 * money action.)
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    testTag: String = "primary_button",
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        // A11y + testing: testTags double as stable hooks for UI tests.
        modifier = modifier.testTag(testTag),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            Text(text)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PrimaryButtonPreview() {
    LoanPayTheme {
        PrimaryButton(text = "Pay now", onClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun PrimaryButtonLoadingPreview() {
    LoanPayTheme {
        PrimaryButton(text = "Pay now", onClick = {}, loading = true)
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun PrimaryButtonLargeFontPreview() {
    LoanPayTheme {
        PrimaryButton(text = "Pay now", onClick = {})
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PrimaryButtonDarkPreview() {
    LoanPayTheme {
        PrimaryButton(text = "Pay now", onClick = {})
    }
}
