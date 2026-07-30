package com.anhvu.loanpay.featurekit.navigation

import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult

/**
 * The app-level deep-link dispatcher. It owns exactly one thing: the
 * uri-prefix table (featureId → handler) assembled from FeatureEntry
 * registrations. Everything else — path parsing, id validation, auth
 * requirements — belongs to the feature that owns the prefix.
 * // VS-IOS: the iOS twin's dispatcher is the same table keyed on the first
 * path component of a universal link.
 */
class DeepLinkDispatcher(
    handlers: List<DeepLinkHandler>,
    private val logger: AppLogger,
) {
    private val table: Map<String, DeepLinkHandler> = handlers.associateBy { it.uriPrefix }

    fun dispatch(raw: String): DeepLinkResult {
        val link = DeepLink.parse(raw)
        if (link == null) {
            // FINTECH: log the TYPE of rejection only — the raw string is
            // attacker-controlled input and may embed anything.
            logger.warn(LogCategory.UI, "deep link dropped: unparseable")
            return DeepLinkResult.NotRecognized
        }
        val handler = table[link.featureId]
        if (handler == null) {
            logger.warn(LogCategory.UI, "deep link dropped: unknown prefix")
            return DeepLinkResult.NotRecognized
        }
        val result = handler.handle(link)
        if (result == DeepLinkResult.NotRecognized) {
            logger.warn(LogCategory.UI, "deep link dropped: rejected by '${handler.uriPrefix}' handler")
        }
        return result
    }
}
