package com.anhvu.loanpay.feature.payment.flow

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.anhvu.loanpay.domain.analytics.AnalyticsEvent
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.flags.FeatureFlag
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val loanRepository = ScriptedLoanRepository()
    private val loanSnapshots = RecordingLoanSnapshots()
    private val paymentRepository = ScriptedPaymentRepository()
    private val keyGenerator = SequenceKeyGenerator()
    private val flags = PaymentTestFlags()
    private val analytics = RecordingAnalytics()

    private fun viewModel() =
        PaymentViewModel(
            savedStateHandle = SavedStateHandle(mapOf("loanId" to "loan-001")),
            loanRepository = loanRepository,
            loanSnapshots = loanSnapshots,
            paymentRepository = paymentRepository,
            keyGenerator = keyGenerator,
            flagProvider = flags,
            analytics = analytics,
            logger = SilentLogger,
        )

    @Test
    fun `context loads in parallel into Ready with the first method selected`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            assertEquals(PaymentState.Loading, vm.state.value)

            advanceUntilIdle()

            val ready = vm.state.value as PaymentState.Ready
            assertEquals("pm-1", ready.selectedMethod.value)
            assertEquals(
                "50.50",
                ready.context.total.amount
                    .toPlainString(),
            )
        }

    @Test
    fun `context pieces fail together — a methods failure fails the whole load`() =
        runTest(mainDispatcher.dispatcher) {
            paymentRepository.methodsFailWith = DomainError.ServerError(code = 500)
            val vm = viewModel()

            advanceUntilIdle()

            val failed = vm.state.value as PaymentState.LoadFailed
            assertEquals(DomainError.ServerError(code = 500), failed.error)
        }

    @Test
    fun `double-tap dies at the Ready guard — exactly one submission`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()

            paymentRepository.submitDelayMillis = 500
            vm.onAction(PaymentAction.Pay)
            // Second tap arrives while Paying: the synchronous guard drops it.
            vm.onAction(PaymentAction.Pay)
            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()

            assertEquals(1, paymentRepository.submitted.size)
            assertTrue(vm.state.value is PaymentState.Success)
        }

    @Test
    fun `retry from Failed reuses the byte-identical idempotency key`() =
        runTest(mainDispatcher.dispatcher) {
            paymentRepository.submitFailures += DomainError.Timeout
            val vm = viewModel()
            advanceUntilIdle()

            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()
            assertTrue(vm.state.value is PaymentState.Failed)

            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()

            assertTrue(vm.state.value is PaymentState.Success)
            assertEquals(2, paymentRepository.submitted.size)
            val keys = paymentRepository.submitted.map { it.idempotencyKey.value }
            // Same attempt ⇒ same key, byte for byte — and only one was minted.
            assertEquals(keys[0], keys[1])
            assertEquals(1, keyGenerator.minted)
        }

    @Test
    fun `retry from LoadFailed does not touch the idempotency key`() =
        runTest(mainDispatcher.dispatcher) {
            loanRepository.failWith = DomainError.Timeout
            val vm = viewModel()
            advanceUntilIdle()
            assertTrue(vm.state.value is PaymentState.LoadFailed)
            assertEquals(0, keyGenerator.minted)

            loanRepository.failWith = null
            vm.onAction(PaymentAction.RetryLoad)
            advanceUntilIdle()

            assertTrue(vm.state.value is PaymentState.Ready)
            // Still no key: keys belong to payment attempts, not context loads.
            assertEquals(0, keyGenerator.minted)
        }

    @Test
    fun `a new payment after success gets a new key`() =
        runTest(mainDispatcher.dispatcher) {
            val first = viewModel()
            advanceUntilIdle()
            first.onAction(PaymentAction.Pay)
            advanceUntilIdle()
            assertTrue(first.state.value is PaymentState.Success)

            // The key was cleared on success; a fresh flow mints a fresh key.
            val second = viewModel()
            advanceUntilIdle()
            second.onAction(PaymentAction.Pay)
            advanceUntilIdle()

            val keys = paymentRepository.submitted.map { it.idempotencyKey.value }
            assertEquals(2, keys.size)
            assertTrue(keys[0] != keys[1])
        }

    @Test
    fun `cancelling mid-payment leaves no post-cancel state writes`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()

            paymentRepository.submitDelayMillis = 1_000
            vm.onAction(PaymentAction.Pay)
            advanceTimeBy(100)
            runCurrent()
            assertTrue(vm.state.value is PaymentState.Paying)

            vm.viewModelScope.cancel()
            advanceUntilIdle()

            // The Job died mid-flight: state remains Paying, no Success/Failed
            // write happened after cancellation.
            assertTrue(vm.state.value is PaymentState.Paying)
        }

    @Test
    fun `401 clears the key, expires the session, and resume reloads context`() =
        runTest(mainDispatcher.dispatcher) {
            paymentRepository.submitFailures += DomainError.Unauthorized
            val vm = viewModel()
            advanceUntilIdle()

            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()
            assertEquals(PaymentState.SessionExpired, vm.state.value)

            vm.onAction(PaymentAction.Resume)
            advanceUntilIdle()
            assertTrue(vm.state.value is PaymentState.Ready)

            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()

            // The expired attempt's key is gone; the post-resume attempt minted
            // a brand new one.
            assertEquals(2, keyGenerator.minted)
            val keys = paymentRepository.submitted.map { it.idempotencyKey.value }
            assertTrue(keys[0] != keys[1])
        }

    @Test
    fun `kill switch off shows Maintenance and Pay is a no-op`() =
        runTest(mainDispatcher.dispatcher) {
            flags.set(FeatureFlag.PAYMENTS_ENABLED, false)
            val vm = viewModel()
            advanceUntilIdle()

            assertEquals(PaymentState.Maintenance, vm.state.value)
            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()

            assertTrue(paymentRepository.submitted.isEmpty())
        }

    @Test
    fun `kill switch flipping off mid-flow moves Ready to Maintenance and back`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()
            assertTrue(vm.state.value is PaymentState.Ready)

            flags.set(FeatureFlag.PAYMENTS_ENABLED, false)
            advanceUntilIdle()
            assertEquals(PaymentState.Maintenance, vm.state.value)

            flags.set(FeatureFlag.PAYMENTS_ENABLED, true)
            advanceUntilIdle()
            assertTrue(vm.state.value is PaymentState.Ready)
        }

    @Test
    fun `method selection only applies in Ready`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()

            vm.onAction(PaymentAction.SelectMethod(paymentRepository.methods[1].id))
            assertEquals("pm-2", (vm.state.value as PaymentState.Ready).selectedMethod.value)

            paymentRepository.submitDelayMillis = 500
            vm.onAction(PaymentAction.Pay)
            vm.onAction(PaymentAction.SelectMethod(paymentRepository.methods[0].id))
            runCurrent()
            // Ignored while Paying — the in-flight request keeps its method.
            assertEquals("pm-2", (vm.state.value as PaymentState.Paying).selectedMethod.value)
        }

    @Test
    fun `analytics funnel fires viewed, started, submitted, succeeded`() =
        runTest(mainDispatcher.dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()
            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()

            assertEquals(
                listOf(
                    AnalyticsEvent.PaymentViewed,
                    AnalyticsEvent.PaymentStarted,
                    AnalyticsEvent.PaymentSubmitted,
                    AnalyticsEvent.PaymentSucceeded,
                ),
                analytics.events,
            )
        }

    @Test
    fun `success invalidates the loans cache, failure does not`() =
        runTest(mainDispatcher.dispatcher) {
            paymentRepository.submitFailures += DomainError.Timeout
            val vm = viewModel()
            advanceUntilIdle()

            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()
            // Failed payment: cached balances are still true.
            assertEquals(0, loanSnapshots.invalidations)

            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()
            // Money moved: every cached balance is now a lie.
            assertEquals(1, loanSnapshots.invalidations)
        }

    @Test
    fun `failure analytics carries the error TYPE only`() =
        runTest(mainDispatcher.dispatcher) {
            paymentRepository.submitFailures += DomainError.Timeout
            val vm = viewModel()
            advanceUntilIdle()
            vm.onAction(PaymentAction.Pay)
            advanceUntilIdle()

            val failure = analytics.events.filterIsInstance<AnalyticsEvent.PaymentFailed>().single()
            assertEquals("Timeout", failure.errorType)
        }
}
