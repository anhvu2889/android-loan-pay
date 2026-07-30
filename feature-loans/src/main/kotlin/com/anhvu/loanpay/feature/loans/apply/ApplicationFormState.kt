package com.anhvu.loanpay.feature.loans.apply

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.repository.ApplicationReceipt

/**
 * The form's single state snapshot: raw field TEXT (what the user typed),
 * per-field errors (live validation), and the submission phase.
 *
 * KOTLIN: fields stay String until the moment of submission — parsing
 * happens in validation, never in the TextField layer, so partial input
 * ("12.", "") is representable without nullable-number gymnastics.
 */
data class ApplicationFormState(
    val fullName: String = "",
    val nationalId: String = "",
    val phoneNumber: String = "",
    val deviceModel: String = "",
    val requestedAmount: String = "",
    val termMonths: Int = DEFAULT_TERM,
    val fieldErrors: Map<FormField, String> = emptyMap(),
    val phase: SubmissionPhase = SubmissionPhase.Editing,
    val confirmDialogVisible: Boolean = false,
) {
    /** Submit is enabled only when every field validates and nothing is in flight. */
    val isValid: Boolean =
        fieldErrors.isEmpty() &&
            fullName.isNotBlank() &&
            nationalId.isNotBlank() &&
            phoneNumber.isNotBlank() &&
            deviceModel.isNotBlank() &&
            requestedAmount.isNotBlank()

    companion object {
        const val DEFAULT_TERM = 6
        val TERM_OPTIONS = listOf(6, 9, 12)
    }
}

enum class FormField {
    FULL_NAME,
    NATIONAL_ID,
    PHONE_NUMBER,
    DEVICE_MODEL,
    REQUESTED_AMOUNT,
}

sealed interface SubmissionPhase {
    data object Editing : SubmissionPhase

    data object Submitting : SubmissionPhase

    data class Failed(
        val error: DomainError,
    ) : SubmissionPhase

    data class Succeeded(
        val receipt: ApplicationReceipt,
    ) : SubmissionPhase
}

sealed interface ApplicationFormAction {
    data class FieldChanged(
        val field: FormField,
        val value: String,
    ) : ApplicationFormAction

    data class TermChanged(
        val termMonths: Int,
    ) : ApplicationFormAction

    data object SubmitTapped : ApplicationFormAction

    data object ConfirmSubmit : ApplicationFormAction

    data object DismissConfirm : ApplicationFormAction

    data object DismissError : ApplicationFormAction
}
