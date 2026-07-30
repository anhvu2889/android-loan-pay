package com.anhvu.loanpay.feature.payment.deeplink

import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import com.anhvu.loanpay.featurekit.contracts.NavigationIntent
import com.anhvu.loanpay.featurekit.contracts.PaymentRoute
import javax.inject.Inject

/**
 * loanpay://payment/<loanId>/methods → the payment flow for that loan,
 * behind auth. The multi-segment path is parsed here — the dispatcher only
 * knew "payment" was ours.
 */
class PaymentDeepLinkHandler
    @Inject
    constructor() : DeepLinkHandler {
        override val uriPrefix: String = "payment"

        override fun handle(link: DeepLink): DeepLinkResult {
            // Exactly two segments, the second literally "methods" — anything
            // else is not a link we ever mint, so it is not a link we accept.
            if (link.segments.size != 2 || link.segments[1] != SUFFIX_METHODS) {
                return DeepLinkResult.NotRecognized
            }
            val loanId = link.segments[0]
            if (!ID_PATTERN.matches(loanId)) return DeepLinkResult.NotRecognized
            // FINTECH: a money screen NEVER opens from a cold link without
            // auth — RequiresAuth routes through the pending-destination flow.
            return DeepLinkResult.RequiresAuth(
                NavigationIntent(route = PaymentRoute(loanId = loanId)),
            )
        }

        private companion object {
            const val SUFFIX_METHODS = "methods"
            val ID_PATTERN = Regex("[a-z0-9-]{1,40}")
        }
    }
