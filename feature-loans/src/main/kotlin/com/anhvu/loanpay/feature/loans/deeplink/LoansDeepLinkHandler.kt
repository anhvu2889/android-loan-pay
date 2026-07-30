package com.anhvu.loanpay.feature.loans.deeplink

import com.anhvu.loanpay.feature.loans.LoanDetailRoute
import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import com.anhvu.loanpay.featurekit.contracts.NavigationIntent
import javax.inject.Inject

/**
 * loanpay://loans/<id> → the loan detail screen, behind auth.
 *
 * FINTECH: the id is validated HERE, inside the owning feature — strict
 * character set and length cap. Oversized, illegal or traversal-shaped
 * input ("../", encoded slashes) fails the pattern and is dropped before
 * any navigation state exists.
 */
class LoansDeepLinkHandler
    @Inject
    constructor() : DeepLinkHandler {
        override val uriPrefix: String = "loans"

        override fun handle(link: DeepLink): DeepLinkResult {
            val id = link.segments.singleOrNull() ?: return DeepLinkResult.NotRecognized
            if (!ID_PATTERN.matches(id)) return DeepLinkResult.NotRecognized
            return DeepLinkResult.RequiresAuth(
                NavigationIntent(route = LoanDetailRoute(loanId = id)),
            )
        }

        private companion object {
            /** Lowercase alphanumerics and dashes, at most 40 chars — nothing else exists. */
            val ID_PATTERN = Regex("[a-z0-9-]{1,40}")
        }
    }
