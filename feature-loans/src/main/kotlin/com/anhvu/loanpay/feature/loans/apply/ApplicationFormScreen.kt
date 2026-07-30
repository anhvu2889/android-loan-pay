package com.anhvu.loanpay.feature.loans.apply

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.featurekit.components.PrimaryButton
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * The application form: a TextField chain where the keyboard's action button
 * walks focus down the form, live per-field errors, and an explicit
 * confirmation dialog before anything is submitted.
 *
 * KOTLIN: FocusRequester + imeAction — each field declares Next and its
 * KeyboardActions moves focus to the requester of the NEXT field.
 * // VS-IOS: the iOS twin drives the same chain from @FocusState with an
 * enum of fields; FocusRequester is that enum exploded into objects.
 */
@Composable
fun ApplicationFormScreen(
    state: ApplicationFormState,
    onAction: (ApplicationFormAction) -> Unit,
    onSubmitted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.phase is SubmissionPhase.Succeeded) {
        SuccessContent(onDone = onSubmitted, modifier = modifier)
        return
    }
    FormContent(state = state, onAction = onAction, modifier = modifier)
}

@Composable
@Suppress("LongMethod")
private fun FormContent(
    state: ApplicationFormState,
    onAction: (ApplicationFormAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nationalIdFocus = remember { FocusRequester() }
    val phoneFocus = remember { FocusRequester() }
    val deviceFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("application_form"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = "Apply for a device loan", style = MaterialTheme.typography.headlineSmall)

        FormTextField(
            value = state.fullName,
            onValueChange = { onAction(ApplicationFormAction.FieldChanged(FormField.FULL_NAME, it)) },
            label = "Full name",
            error = state.fieldErrors[FormField.FULL_NAME],
            imeAction = ImeAction.Next,
            onNext = { nationalIdFocus.requestFocus() },
            testTag = "field_full_name",
        )
        FormTextField(
            value = state.nationalId,
            onValueChange = { onAction(ApplicationFormAction.FieldChanged(FormField.NATIONAL_ID, it)) },
            label = "National id",
            error = state.fieldErrors[FormField.NATIONAL_ID],
            imeAction = ImeAction.Next,
            keyboardType = KeyboardType.Number,
            onNext = { phoneFocus.requestFocus() },
            focusRequester = nationalIdFocus,
            testTag = "field_national_id",
        )
        FormTextField(
            value = state.phoneNumber,
            onValueChange = { onAction(ApplicationFormAction.FieldChanged(FormField.PHONE_NUMBER, it)) },
            label = "Phone number",
            error = state.fieldErrors[FormField.PHONE_NUMBER],
            imeAction = ImeAction.Next,
            keyboardType = KeyboardType.Phone,
            onNext = { deviceFocus.requestFocus() },
            focusRequester = phoneFocus,
            testTag = "field_phone",
        )
        FormTextField(
            value = state.deviceModel,
            onValueChange = { onAction(ApplicationFormAction.FieldChanged(FormField.DEVICE_MODEL, it)) },
            label = "Device model",
            error = state.fieldErrors[FormField.DEVICE_MODEL],
            imeAction = ImeAction.Next,
            onNext = { amountFocus.requestFocus() },
            focusRequester = deviceFocus,
            testTag = "field_device",
        )
        FormTextField(
            value = state.requestedAmount,
            onValueChange = { onAction(ApplicationFormAction.FieldChanged(FormField.REQUESTED_AMOUNT, it)) },
            label = "Amount (USD)",
            error = state.fieldErrors[FormField.REQUESTED_AMOUNT],
            imeAction = ImeAction.Done,
            keyboardType = KeyboardType.Decimal,
            onNext = {},
            focusRequester = amountFocus,
            testTag = "field_amount",
        )

        Text(text = "Term", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ApplicationFormState.TERM_OPTIONS.forEach { term ->
                FilterChip(
                    selected = state.termMonths == term,
                    onClick = { onAction(ApplicationFormAction.TermChanged(term)) },
                    label = { Text("$term months") },
                    modifier = Modifier.testTag("term_$term"),
                )
            }
        }

        if (state.phase is SubmissionPhase.Failed) {
            Text(
                text = state.phase.error.userMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("submit_error"),
            )
        }

        PrimaryButton(
            text = "Submit application",
            onClick = { onAction(ApplicationFormAction.SubmitTapped) },
            enabled = state.isValid,
            loading = state.phase is SubmissionPhase.Submitting,
            testTag = "submit_button",
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (state.confirmDialogVisible) {
        AlertDialog(
            onDismissRequest = { onAction(ApplicationFormAction.DismissConfirm) },
            title = { Text("Submit application?") },
            text = {
                Text(
                    "Apply for a ${state.termMonths}-month loan of ${state.requestedAmount} USD " +
                        "for a ${state.deviceModel}?",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onAction(ApplicationFormAction.ConfirmSubmit) },
                    modifier = Modifier.testTag("confirm_submit"),
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ApplicationFormAction.DismissConfirm) }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    imeAction: ImeAction,
    onNext: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    focusRequester: FocusRequester? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = { error?.let { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onNext = { onNext() }),
        modifier =
            modifier
                .fillMaxWidth()
                .let { m -> focusRequester?.let { m.focusRequester(it) } ?: m }
                .testTag(testTag),
    )
}

@Composable
private fun SuccessContent(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("application_success"),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Application received", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "We'll review it and get back to you within two business days.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        PrimaryButton(
            text = "Done",
            onClick = onDone,
            testTag = "application_done",
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ApplicationFormPreview() {
    LoanPayTheme {
        ApplicationFormScreen(
            state = ApplicationFormState(fullName = "Amara Okafor"),
            onAction = {},
            onSubmitted = {},
        )
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun ApplicationFormLargeFontPreview() {
    LoanPayTheme {
        ApplicationFormScreen(
            state =
                ApplicationFormState(
                    nationalId = "12",
                    fieldErrors = mapOf(FormField.NATIONAL_ID to "National id must be 8–12 digits"),
                ),
            onAction = {},
            onSubmitted = {},
        )
    }
}
