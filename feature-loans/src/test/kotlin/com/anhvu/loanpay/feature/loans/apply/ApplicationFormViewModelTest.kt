package com.anhvu.loanpay.feature.loans.apply

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanApplication
import com.anhvu.loanpay.domain.repository.ApplicationReceipt
import com.anhvu.loanpay.domain.repository.LoanApplicationRepository
import com.anhvu.loanpay.feature.loans.list.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ApplicationFormViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private class TestApplicationRepository : LoanApplicationRepository {
        val submissions = mutableListOf<LoanApplication>()
        var failWith: DomainError? = null

        override suspend fun submit(application: LoanApplication): ApplicationReceipt {
            failWith?.let { throw it }
            submissions += application
            return ApplicationReceipt(applicationId = "app-1", submittedAt = Instant.EPOCH)
        }
    }

    private val repository = TestApplicationRepository()

    private fun viewModel() = ApplicationFormViewModel(repository)

    private fun ApplicationFormViewModel.fillValidForm() {
        onAction(ApplicationFormAction.FieldChanged(FormField.FULL_NAME, "Amara Okafor"))
        onAction(ApplicationFormAction.FieldChanged(FormField.NATIONAL_ID, "12345678"))
        onAction(ApplicationFormAction.FieldChanged(FormField.PHONE_NUMBER, "+2348012345678"))
        onAction(ApplicationFormAction.FieldChanged(FormField.DEVICE_MODEL, "Samsung Galaxy A15"))
        onAction(ApplicationFormAction.FieldChanged(FormField.REQUESTED_AMOUNT, "299.99"))
    }

    @Test
    fun `validation matrix — each invalid field produces its error and disables submit`() {
        val cases =
            mapOf(
                FormField.FULL_NAME to listOf("", "Al"),
                FormField.NATIONAL_ID to listOf("", "1234567", "1234567890123", "12ab5678"),
                FormField.PHONE_NUMBER to listOf("", "12345", "phone", "+1234567890123456"),
                FormField.DEVICE_MODEL to listOf("", "   "),
                FormField.REQUESTED_AMOUNT to listOf("", "abc", "49.99", "2000.01"),
            )

        cases.forEach { (field, invalidValues) ->
            invalidValues.forEach { value ->
                val vm = viewModel()
                vm.fillValidForm()
                vm.onAction(ApplicationFormAction.FieldChanged(field, value))

                val state = vm.state.value
                assertTrue("$field='$value' should error", state.fieldErrors.containsKey(field))
                assertFalse("$field='$value' should disable submit", state.isValid)
            }
        }
    }

    @Test
    fun `a fully valid form enables submit and errors clear as the user fixes fields`() {
        val vm = viewModel()
        vm.onAction(ApplicationFormAction.FieldChanged(FormField.NATIONAL_ID, "12"))
        assertTrue(
            vm.state.value.fieldErrors
                .containsKey(FormField.NATIONAL_ID),
        )

        vm.fillValidForm()

        assertNull(vm.state.value.fieldErrors[FormField.NATIONAL_ID])
        assertTrue(vm.state.value.isValid)
    }

    @Test
    fun `submit tap on an invalid form does nothing`() {
        val vm = viewModel()

        vm.onAction(ApplicationFormAction.SubmitTapped)

        assertFalse(vm.state.value.confirmDialogVisible)
    }

    @Test
    fun `submit flows tap → confirm dialog → submitting → succeeded`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            vm.fillValidForm()

            vm.onAction(ApplicationFormAction.SubmitTapped)
            assertTrue(vm.state.value.confirmDialogVisible)

            vm.onAction(ApplicationFormAction.ConfirmSubmit)
            assertFalse(vm.state.value.confirmDialogVisible)
            assertEquals(SubmissionPhase.Submitting, vm.state.value.phase)

            advanceUntilIdle()
            assertTrue(vm.state.value.phase is SubmissionPhase.Succeeded)
            assertEquals("Amara Okafor", repository.submissions.single().fullName)
            assertEquals(6, repository.submissions.single().termMonths)
        }

    @Test
    fun `failed submission keeps the typed input and allows retry`() =
        runTest(mainDispatcher.dispatcher) {
            repository.failWith = DomainError.Timeout
            val vm = viewModel()
            vm.fillValidForm()
            vm.onAction(ApplicationFormAction.SubmitTapped)
            vm.onAction(ApplicationFormAction.ConfirmSubmit)
            advanceUntilIdle()

            val failed = vm.state.value
            assertTrue(failed.phase is SubmissionPhase.Failed)
            // The user's input survives the failure.
            assertEquals("Samsung Galaxy A15", failed.deviceModel)
            assertTrue(failed.isValid)

            repository.failWith = null
            vm.onAction(ApplicationFormAction.SubmitTapped)
            vm.onAction(ApplicationFormAction.ConfirmSubmit)
            advanceUntilIdle()
            assertTrue(vm.state.value.phase is SubmissionPhase.Succeeded)
        }

    @Test
    fun `dismissing the confirm dialog does not submit`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            vm.fillValidForm()
            vm.onAction(ApplicationFormAction.SubmitTapped)

            vm.onAction(ApplicationFormAction.DismissConfirm)
            advanceUntilIdle()

            assertEquals(SubmissionPhase.Editing, vm.state.value.phase)
            assertTrue(repository.submissions.isEmpty())
        }

    @Test
    fun `term selection is reflected in the submission`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            vm.fillValidForm()
            vm.onAction(ApplicationFormAction.TermChanged(12))
            vm.onAction(ApplicationFormAction.SubmitTapped)
            vm.onAction(ApplicationFormAction.ConfirmSubmit)
            advanceUntilIdle()

            assertEquals(12, repository.submissions.single().termMonths)
        }
}
