package com.anhvu.loanpay.feature.payment.flow

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anhvu.loanpay.domain.analytics.AnalyticsClient
import com.anhvu.loanpay.domain.analytics.AnalyticsEvent
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.flags.FeatureFlag
import com.anhvu.loanpay.domain.flags.FeatureFlagProvider
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import com.anhvu.loanpay.domain.payment.IdempotencyKeyGenerator
import com.anhvu.loanpay.domain.payment.PaymentContext
import com.anhvu.loanpay.domain.payment.PaymentRequest
import com.anhvu.loanpay.domain.repository.LoanRepository
import com.anhvu.loanpay.domain.repository.LoanSnapshots
import com.anhvu.loanpay.domain.repository.PaymentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The state-machine exemplar. Rules enforced here, in order of importance:
 *
 * FINTECH: the double-tap dies at the Ready guard — onAction is synchronous
 * and the Ready→Paying transition happens BEFORE any suspension, so a second
 * Pay finds Paying and returns. The idempotency key is minted on the FIRST
 * Pay, reused byte-identically on retry-from-Failed, untouched by
 * retry-from-LoadFailed, and cleared on success, dismissal, and session
 * expiry. Payments are NEVER auto-retried: a timeout may have landed, and
 * only a human retries — with the same key.
 */
@HiltViewModel
@Suppress("LongParameterList")
class PaymentViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loanRepository: LoanRepository,
        private val loanSnapshots: LoanSnapshots,
        private val paymentRepository: PaymentRepository,
        private val keyGenerator: IdempotencyKeyGenerator,
        private val flagProvider: FeatureFlagProvider,
        private val analytics: AnalyticsClient,
        private val logger: AppLogger,
    ) : ViewModel() {
        // KOTLIN: toRoute() is the idiomatic decode (see LoanDetailViewModel),
        // but it round-trips through android.os.Bundle and would drag Robolectric
        // into every state-machine test. The raw key read keeps this ViewModel
        // testable on the pure JVM; the key name is pinned by PaymentRoute's
        // property, one screen up.
        private val loanId =
            LoanId(requireNotNull(savedStateHandle.get<String>("loanId")) { "PaymentRoute requires loanId" })

        private val mutableState = MutableStateFlow<PaymentState>(PaymentState.Loading)
        val state: StateFlow<PaymentState> = mutableState

        /**
         * FINTECH: the key lives OUTSIDE the state — states are replaced
         * wholesale, but the key must survive Ready→Paying→Failed→Paying
         * unchanged. One nullable field, four lifecycle rules (see class doc).
         */
        private var idempotencyKey: IdempotencyKey? = null

        private var loadJob: Job? = null
        private var payJob: Job? = null
        private var paymentsEnabled = true

        init {
            analytics.track(AnalyticsEvent.PaymentViewed)
            observeKillSwitch()
            loadContext()
        }

        /** Synchronous: state guards decide before anything can suspend. */
        fun onAction(action: PaymentAction) {
            when (action) {
                PaymentAction.RetryLoad -> retryLoad()
                is PaymentAction.SelectMethod -> selectMethod(action)
                PaymentAction.Pay -> pay()
                PaymentAction.Resume -> resume()
            }
        }

        private fun retryLoad() {
            // WHY: no key handling here — the key belongs to a payment ATTEMPT;
            // a context-load retry is not one.
            if (mutableState.value is PaymentState.LoadFailed) loadContext()
        }

        private fun selectMethod(action: PaymentAction.SelectMethod) {
            val current = mutableState.value
            if (current is PaymentState.Ready) {
                mutableState.value = current.copy(selectedMethod = action.methodId)
            }
        }

        private fun pay() {
            if (!paymentsEnabled) return
            when (val current = mutableState.value) {
                is PaymentState.Ready -> {
                    // FINTECH: minted on the FIRST Pay of this attempt only.
                    val key = idempotencyKey ?: keyGenerator.next().also { idempotencyKey = it }
                    analytics.track(AnalyticsEvent.PaymentStarted)
                    submit(current.context, current.selectedMethod, key)
                }
                is PaymentState.Failed -> {
                    // FINTECH: retry reuses the BYTE-IDENTICAL key — the server
                    // recognizes the resubmission instead of charging twice.
                    val key = checkNotNull(idempotencyKey) { "Retry without a key: Failed state requires one" }
                    submit(current.context, current.selectedMethod, key)
                }
                // Double-tap (Paying), and Pay in any other state, dies here.
                else -> Unit
            }
        }

        private fun submit(
            context: PaymentContext,
            method: PaymentMethodId,
            key: IdempotencyKey,
        ) {
            // KOTLIN: the Paying transition is SYNCHRONOUS — it happens before
            // launch{} returns, so no second action can observe Ready.
            mutableState.value = PaymentState.Paying(context, method)
            analytics.track(AnalyticsEvent.PaymentSubmitted)
            payJob =
                viewModelScope.launch {
                    try {
                        val receipt =
                            paymentRepository.submit(
                                PaymentRequest(
                                    loanId = loanId,
                                    methodId = method,
                                    amount = context.total,
                                    idempotencyKey = key,
                                ),
                            )
                        // FINTECH: cleared on success — the next payment is a NEW
                        // attempt and must get a new key.
                        idempotencyKey = null
                        // FINTECH: money moved, so every cached balance is now a
                        // lie — invalidate before the user can navigate back to
                        // a stale loan list.
                        loanSnapshots.invalidate()
                        analytics.track(AnalyticsEvent.PaymentSucceeded)
                        mutableState.value = PaymentState.Success(receipt)
                    } catch (error: DomainError) {
                        handleSubmitFailure(context, method, error)
                    }
                }
        }

        private fun handleSubmitFailure(
            context: PaymentContext,
            method: PaymentMethodId,
            error: DomainError,
        ) {
            analytics.track(AnalyticsEvent.PaymentFailed(errorType = error.javaClass.simpleName))
            logger.warn(LogCategory.PAYMENT, "submit failed: ${error.javaClass.simpleName}")
            if (error is DomainError.Unauthorized) {
                // FINTECH: the session is gone, so the ATTEMPT is gone — clear
                // the key. After re-auth the user starts a fresh attempt against
                // freshly loaded context (amounts may have changed meanwhile).
                idempotencyKey = null
                mutableState.value = PaymentState.SessionExpired
            } else {
                mutableState.value = PaymentState.Failed(context, method, error)
            }
        }

        private fun resume() {
            if (mutableState.value is PaymentState.SessionExpired) loadContext()
        }

        /**
         * KOTLIN: the three context pieces load in PARALLEL and fail together —
         * coroutineScope cancels the siblings the moment one async throws, and
         * the single catch turns whichever error won into LoadFailed.
         * // VS-IOS: async let + try await in the Swift twin; same all-or-nothing
         * semantics.
         */
        private fun loadContext() {
            if (loadJob?.isActive == true) return
            mutableState.value = PaymentState.Loading
            loadJob =
                viewModelScope.launch {
                    try {
                        val context =
                            coroutineScope {
                                val loan = async { loanRepository.loan(loanId) }
                                val methods = async { paymentRepository.paymentMethods() }
                                awaitAll(loan, methods)
                                val loaded = loan.await()
                                val amount =
                                    requireNotNull(loaded.nextDue) { "No payable installment" }.amount
                                val fee = paymentRepository.feeQuote(loanId, amount)
                                PaymentContext(loan = loaded, methods = methods.await(), fee = fee)
                            }
                        val defaultMethod = context.methods.first().id
                        mutableState.value =
                            if (paymentsEnabled) {
                                PaymentState.Ready(context, defaultMethod)
                            } else {
                                PaymentState.Maintenance
                            }
                    } catch (_: DomainError.Unauthorized) {
                        mutableState.value = PaymentState.SessionExpired
                    } catch (error: DomainError) {
                        mutableState.value = PaymentState.LoadFailed(error)
                    }
                }
        }

        private fun observeKillSwitch() {
            viewModelScope.launch {
                flagProvider.isEnabled(FeatureFlag.PAYMENTS_ENABLED).collect { enabled ->
                    paymentsEnabled = enabled
                    val current = mutableState.value
                    if (!enabled && (current is PaymentState.Ready || current is PaymentState.Failed)) {
                        mutableState.value = PaymentState.Maintenance
                    } else if (enabled && current is PaymentState.Maintenance) {
                        loadContext()
                    }
                }
            }
        }

        override fun onCleared() {
            // FINTECH: dismissal ends the attempt — the key dies with it. (The
            // owned Jobs are cancelled by viewModelScope; no post-cancel writes
            // are possible because every write lives inside those Jobs.)
            idempotencyKey = null
        }
    }
