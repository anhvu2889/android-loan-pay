package com.anhvu.loanpay.feature.support.deeplink

import com.anhvu.loanpay.feature.support.SupportCallbackRoute
import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import com.anhvu.loanpay.featurekit.contracts.NavigationIntent
import javax.inject.Inject

/**
 * loanpay://support/callback/<topic> → the callback-request screen.
 *
 * WHY: Handled, not RequiresAuth — asking a human for help must not require
 * being logged in; the classic case is the user who CANNOT log in.
 */
class SupportDeepLinkHandler
    @Inject
    constructor() : DeepLinkHandler {
        override val uriPrefix: String = "support"

        override fun handle(link: DeepLink): DeepLinkResult {
            if (link.segments.size != 2 || link.segments[0] != SEGMENT_CALLBACK) {
                return DeepLinkResult.NotRecognized
            }
            val topic = link.segments[1]
            if (!TOPIC_PATTERN.matches(topic)) return DeepLinkResult.NotRecognized
            return DeepLinkResult.Handled(
                NavigationIntent(route = SupportCallbackRoute(topic = topic)),
            )
        }

        private companion object {
            const val SEGMENT_CALLBACK = "callback"
            val TOPIC_PATTERN = Regex("[a-z0-9-]{1,32}")
        }
    }
