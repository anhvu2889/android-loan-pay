package com.anhvu.loanpay.data.logging

import android.util.Log
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Logcat-backed logger. The category becomes part of the tag so incident
 * triage can filter to `LoanPay.PAYMENT` alone.
 *
 * FINTECH: this class trusts callers to respect the no-PII rule declared on
 * AppLogger — enforcement is at the call-site review level, the seam just
 * makes every log line greppable and attributable.
 */
@Singleton
class LogcatLogger
    @Inject
    constructor() : AppLogger {
        override fun debug(
            category: LogCategory,
            message: String,
        ) {
            Log.d(tag(category), message)
        }

        override fun warn(
            category: LogCategory,
            message: String,
        ) {
            Log.w(tag(category), message)
        }

        override fun error(
            category: LogCategory,
            message: String,
            throwable: Throwable?,
        ) {
            Log.e(tag(category), message, throwable)
        }

        private fun tag(category: LogCategory) = "LoanPay.${category.name}"
    }
