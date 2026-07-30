package com.anhvu.loanpay.domain.analytics

/**
 * ARCH: features emit domain-level events; where they go (console, a vendor
 * SDK) is a composition-root decision. The sealed event type doubles as the
 * complete, reviewable inventory of everything the app ever reports.
 */
interface AnalyticsClient {
    fun track(event: AnalyticsEvent)
}

sealed interface AnalyticsEvent {
    /** The payment funnel — the app's single most important product metric. */
    data object PaymentViewed : AnalyticsEvent

    data object PaymentStarted : AnalyticsEvent

    data object PaymentSubmitted : AnalyticsEvent

    data object PaymentSucceeded : AnalyticsEvent

    /**
     * FINTECH: carries the error TYPE only ("Timeout", "ServerError") — never
     * the message, which could echo server text containing account details.
     */
    data class PaymentFailed(
        val errorType: String,
    ) : AnalyticsEvent

    /** Device-integrity signal (e.g. root detection). Type only, never details. */
    data class RiskSignal(
        val type: String,
    ) : AnalyticsEvent
}
