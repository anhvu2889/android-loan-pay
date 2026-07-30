package com.anhvu.loanpay.feature.support.callback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.featurekit.components.PrimaryButton
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

@Composable
fun SupportCallbackScreen(
    topic: String,
    state: SupportCallbackState,
    onPhoneChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDialogDismissed: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("support_callback"),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Request a callback", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Topic: $topic",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            text = "Leave your number and an agent will call you — this works even while you're offline.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        OutlinedTextField(
            value = state.phoneNumber,
            onValueChange = onPhoneChanged,
            label = { Text("Phone number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("support_phone"),
        )
        PrimaryButton(
            text = "Request callback",
            onClick = onSubmit,
            enabled = state.canSubmit,
            testTag = "support_submit",
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }

    if (state.queuedDialogVisible) {
        AlertDialog(
            onDismissRequest = onDialogDismissed,
            title = { Text("Request queued") },
            text = { Text("We'll call you as soon as an agent is free. The request syncs automatically.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        // WHY: close-dialogs-THEN-unwind, in that order. Popping
                        // the destination while a dialog is attached to its
                        // composition leaves the dialog's window briefly
                        // orphaned over the wrong screen; dismissing first makes
                        // the unwind atomic from the user's point of view.
                        onDialogDismissed()
                        onFinished()
                    },
                    modifier = Modifier.testTag("support_done"),
                ) { Text("Done") }
            },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SupportCallbackPreview() {
    LoanPayTheme {
        SupportCallbackScreen(
            topic = "billing",
            state = SupportCallbackState(phoneNumber = "+2348012345678"),
            onPhoneChanged = {},
            onSubmit = {},
            onDialogDismissed = {},
            onFinished = {},
        )
    }
}
