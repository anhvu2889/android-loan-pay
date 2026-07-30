package com.anhvu.loanpay.data.analytics

import com.anhvu.loanpay.domain.analytics.AnalyticsClient
import com.anhvu.loanpay.domain.analytics.AnalyticsEvent
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Console-backed analytics — the funnel is real, the sink is logcat. Swapping
 * in a vendor SDK is a one-binding change in the composition root; call sites
 * never know.
 */
@Singleton
class ConsoleAnalytics
    @Inject
    constructor(
        private val logger: AppLogger,
    ) : AnalyticsClient {
        override fun track(event: AnalyticsEvent) {
            // KOTLIN: exhaustive when over the sealed event set — adding an event
            // without deciding how it serializes is a compile error, not a silent
            // analytics gap.
            val line =
                when (event) {
                    is AnalyticsEvent.PaymentViewed -> "payment_viewed"
                    is AnalyticsEvent.PaymentStarted -> "payment_started"
                    is AnalyticsEvent.PaymentSubmitted -> "payment_submitted"
                    is AnalyticsEvent.PaymentSucceeded -> "payment_succeeded"
                    is AnalyticsEvent.PaymentFailed -> "payment_failed errorType=${event.errorType}"
                    is AnalyticsEvent.RiskSignal -> "risk_signal type=${event.type}"
                }
            logger.debug(LogCategory.UI, "analytics: $line")
        }
    }
