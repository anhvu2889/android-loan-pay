package com.anhvu.loanpay.feature.payment.flow

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.payment.PaymentContext
import com.anhvu.loanpay.domain.payment.PaymentReceipt

/**
 * The payment flow as a closed state machine. Every screen the user can see
 * is one of these states, every transition is an [PaymentAction] handled
 * synchronously, and illegal transitions are unrepresentable — Pay in any
 * state but Ready/Failed is a no-op by construction.
 *
 * KOTLIN: sealed interface with data per case. // VS-IOS: the iOS twin's
 * enum PaymentState with associated values, case for case. The semantics are
 * identical; Kotlin spells "associated value" as a constructor property.
 */
sealed interface PaymentState {
    data object Loading : PaymentState

    /** Context load failed. Retrying this does NOT touch the idempotency key. */
    data class LoadFailed(
        val error: DomainError,
    ) : PaymentState

    data class Ready(
        val context: PaymentContext,
        val selectedMethod: PaymentMethodId,
    ) : PaymentState

    /** Submission in flight. There is no way to trigger Pay from here. */
    data class Paying(
        val context: PaymentContext,
        val selectedMethod: PaymentMethodId,
    ) : PaymentState

    /**
     * Submission failed. The context is retained so retry is one tap, and the
     * retry reuses the SAME idempotency key — the server must be able to tell
     * "this is the same attempt again".
     */
    data class Failed(
        val context: PaymentContext,
        val selectedMethod: PaymentMethodId,
        val error: DomainError,
    ) : PaymentState

    /** 401 mid-flow: the key was cleared; re-auth then resume reloads context. */
    data object SessionExpired : PaymentState

    /** payments_enabled kill switch is off. Pay is a no-op; announced for TalkBack. */
    data object Maintenance : PaymentState

    data class Success(
        val receipt: PaymentReceipt,
    ) : PaymentState
}

sealed interface PaymentAction {
    /** Retry after LoadFailed — reloads context, never touches the key. */
    data object RetryLoad : PaymentAction

    data class SelectMethod(
        val methodId: PaymentMethodId,
    ) : PaymentAction

    /** From Ready: first attempt (mints the key). From Failed: retry (reuses it). */
    data object Pay : PaymentAction

    /** From SessionExpired, after re-authentication. */
    data object Resume : PaymentAction
}
