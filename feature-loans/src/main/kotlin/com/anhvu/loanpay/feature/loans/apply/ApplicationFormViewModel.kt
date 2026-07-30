package com.anhvu.loanpay.feature.loans.apply

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanApplication
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.repository.LoanApplicationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.Currency
import javax.inject.Inject

/**
 * Live validation: every keystroke re-validates ITS field (errors appear and
 * disappear as the user types), and the whole form gates the submit button.
 * Submission is guarded by an explicit confirmation dialog.
 */
@HiltViewModel
class ApplicationFormViewModel
    @Inject
    constructor(
        private val repository: LoanApplicationRepository,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(ApplicationFormState())
        val state: StateFlow<ApplicationFormState> = mutableState

        private var submitJob: Job? = null

        fun onAction(action: ApplicationFormAction) {
            when (action) {
                is ApplicationFormAction.FieldChanged -> updateField(action.field, action.value)
                is ApplicationFormAction.TermChanged ->
                    mutableState.update { it.copy(termMonths = action.termMonths) }
                ApplicationFormAction.SubmitTapped ->
                    // WHY: an explicit confirmation between "tap" and "submit" —
                    // this creates a legal application, not a UI preference.
                    mutableState.update {
                        if (it.isValid) it.copy(confirmDialogVisible = true) else it
                    }
                ApplicationFormAction.DismissConfirm ->
                    mutableState.update { it.copy(confirmDialogVisible = false) }
                ApplicationFormAction.ConfirmSubmit -> submit()
                ApplicationFormAction.DismissError ->
                    mutableState.update { it.copy(phase = SubmissionPhase.Editing) }
            }
        }

        private fun updateField(
            field: FormField,
            value: String,
        ) {
            mutableState.update { state ->
                val updated =
                    when (field) {
                        FormField.FULL_NAME -> state.copy(fullName = value)
                        FormField.NATIONAL_ID -> state.copy(nationalId = value)
                        FormField.PHONE_NUMBER -> state.copy(phoneNumber = value)
                        FormField.DEVICE_MODEL -> state.copy(deviceModel = value)
                        FormField.REQUESTED_AMOUNT -> state.copy(requestedAmount = value)
                    }
                val errors = updated.fieldErrors.toMutableMap()
                val error = validate(field, updated)
                if (error == null) errors.remove(field) else errors[field] = error
                updated.copy(fieldErrors = errors)
            }
        }

        @Suppress("ReturnCount")
        private fun validate(
            field: FormField,
            state: ApplicationFormState,
        ): String? =
            when (field) {
                FormField.FULL_NAME ->
                    "Enter the full legal name".takeIf { state.fullName.trim().length < MIN_NAME_LENGTH }
                FormField.NATIONAL_ID ->
                    "National id must be 8–12 digits".takeIf {
                        !state.nationalId.matches(Regex("\\d{8,12}"))
                    }
                FormField.PHONE_NUMBER ->
                    "Enter a valid phone number".takeIf {
                        !state.phoneNumber.matches(Regex("\\+?\\d{9,13}"))
                    }
                FormField.DEVICE_MODEL ->
                    "Device model is required".takeIf { state.deviceModel.isBlank() }
                FormField.REQUESTED_AMOUNT -> validateAmount(state.requestedAmount)
            }

        private fun validateAmount(raw: String): String? {
            val amount = raw.toBigDecimalOrNull() ?: return "Enter an amount"
            return when {
                amount < MIN_AMOUNT -> "Minimum is $MIN_AMOUNT"
                amount > MAX_AMOUNT -> "Maximum is $MAX_AMOUNT"
                else -> null
            }
        }

        private fun submit() {
            val current = mutableState.value
            if (!current.isValid || submitJob?.isActive == true) return
            mutableState.update { it.copy(confirmDialogVisible = false, phase = SubmissionPhase.Submitting) }
            submitJob =
                viewModelScope.launch {
                    try {
                        val receipt =
                            repository.submit(
                                LoanApplication(
                                    fullName = current.fullName.trim(),
                                    nationalId = current.nationalId,
                                    phoneNumber = current.phoneNumber,
                                    deviceModel = current.deviceModel.trim(),
                                    requestedAmount =
                                        Money.of(BigDecimal(current.requestedAmount), CURRENCY),
                                    termMonths = current.termMonths,
                                ),
                            )
                        mutableState.update { it.copy(phase = SubmissionPhase.Succeeded(receipt)) }
                    } catch (error: DomainError) {
                        // The form KEEPS its contents — a network failure must
                        // never cost the user their typed input.
                        mutableState.update { it.copy(phase = SubmissionPhase.Failed(error)) }
                    }
                }
        }

        private fun String.toBigDecimalOrNull(): BigDecimal? =
            try {
                BigDecimal(this)
            } catch (_: NumberFormatException) {
                null
            }

        private companion object {
            const val MIN_NAME_LENGTH = 3
            val MIN_AMOUNT = BigDecimal("50")
            val MAX_AMOUNT = BigDecimal("2000")
            val CURRENCY: Currency = Currency.getInstance("USD")
        }
    }
