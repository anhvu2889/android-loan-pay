package com.anhvu.loanpay.feature.auth.oauth

import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import javax.inject.Inject
import javax.inject.Singleton

/**
 * loanpay://oauth/callback?code=…&state=… — the redirect leg of the PKCE
 * flow, under the same hardened deep-link discipline as every other link:
 * the global length cap already ran in DeepLink.parse; here the grammar is
 * STRICT (exactly the two expected keys, tight character classes, no
 * duplicates) and anything else is dropped as NotRecognized, logged by
 * type only.
 *
 * FINTECH: the handler checks SHAPE, not truth — whether the state echoes
 * the pending flow is the coordinator's check, against a value this
 * process minted. Split this way, a hostile callback dies twice: malformed
 * ones here, well-formed-but-forged ones at the state echo.
 */
@Singleton
class OAuthCallbackHandler
    @Inject
    constructor(
        private val store: OAuthCallbackStore,
    ) : DeepLinkHandler {
        override val uriPrefix: String = "oauth"

        override fun handle(link: DeepLink): DeepLinkResult {
            val callback = parse(link)
            return if (callback == null) {
                DeepLinkResult.NotRecognized
            } else {
                store.publish(callback)
                // Consumed, not Handled: the login screen is already up under
                // the returning browser tab — there is nothing to navigate.
                DeepLinkResult.Consumed
            }
        }

        private fun parse(link: DeepLink): OAuthCallback? {
            val segment = link.segments.singleOrNull() ?: return null
            if (!segment.startsWith("$CALLBACK_PATH?")) return null
            val parameters = parseQuery(segment.removePrefix("$CALLBACK_PATH?"))
            val code = parameters["code"]
            // State echo REQUIRED: a callback without one cannot prove it
            // belongs to a flow this process started.
            val state = parameters["state"]
            return if (code != null && state != null) OAuthCallback(code = code, state = state) else null
        }

        /**
         * Strict grammar: known keys only, one value each, tight charset —
         * anything off-shape empties the whole result rather than salvaging
         * the "good" half of a hostile query.
         */
        private fun parseQuery(query: String): Map<String, String> {
            val entries =
                query.split('&').map { pair ->
                    pair.substringBefore('=', missingDelimiterValue = "") to
                        pair.substringAfter('=', missingDelimiterValue = "")
                }
            val wellFormed =
                entries.all { (key, value) -> key in ALLOWED_KEYS && VALUE_GRAMMAR.matches(value) } &&
                    entries.map { it.first }.toSet().size == entries.size
            return if (wellFormed) entries.toMap() else emptyMap()
        }

        private companion object {
            const val CALLBACK_PATH = "callback"
            val ALLOWED_KEYS = setOf("code", "state")

            /** URL-safe token charset, bounded — nothing to decode, nothing to traverse. */
            val VALUE_GRAMMAR = Regex("[A-Za-z0-9._~-]{8,128}")
        }
    }
