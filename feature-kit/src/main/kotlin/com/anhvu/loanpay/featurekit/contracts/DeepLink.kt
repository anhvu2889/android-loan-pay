package com.anhvu.loanpay.featurekit.contracts

/**
 * A parsed loanpay:// link: `loanpay://loans/loan-001` becomes
 * featureId="loans", segments=["loan-001"].
 *
 * WHY: hand-rolled parsing instead of android.net.Uri — the parser is pure
 * Kotlin, so every handler and the dispatcher test on the JVM, and the fuzz
 * matrix (oversized, illegal, traversal-shaped input) runs where it's cheap.
 */
data class DeepLink(
    val featureId: String,
    val segments: List<String>,
) {
    companion object {
        const val SCHEME = "loanpay"
        private const val MAX_LENGTH = 200

        fun parse(raw: String): DeepLink? {
            // FINTECH: length cap FIRST — a multi-kilobyte "link" is an attack
            // or a bug, and either way it dies before any parsing.
            if (raw.length > MAX_LENGTH) return null
            val prefix = "$SCHEME://"
            if (!raw.startsWith(prefix)) return null
            val parts = raw.removePrefix(prefix).split('/').filter { it.isNotEmpty() }
            val featureId = parts.firstOrNull() ?: return null
            return DeepLink(featureId = featureId, segments = parts.drop(1))
        }
    }
}

/**
 * ARCH: the dispatcher owns ONLY the prefix table; each feature parses its
 * own path remainder into internal routes. The dispatcher cannot know what
 * "loans/42" means — only whose problem it is.
 */
interface DeepLinkHandler {
    /** First path element this handler owns ("loans", "payment", "support"). */
    val uriPrefix: String

    fun handle(link: DeepLink): DeepLinkResult
}

sealed interface DeepLinkResult {
    /** Navigable now, no auth required. */
    data class Handled(
        val intent: NavigationIntent,
    ) : DeepLinkResult

    /** Navigable only inside an authenticated session. */
    data class RequiresAuth(
        val intent: NavigationIntent,
    ) : DeepLinkResult

    /**
     * Fully consumed by its handler with NOTHING to navigate — the OAuth
     * callback is the canonical case: the returning browser already lands
     * on the screen that is waiting, and the payload was handed to it
     * out-of-band.
     */
    data object Consumed : DeepLinkResult

    data object NotRecognized : DeepLinkResult
}

/**
 * Where to go, and what must be UNDER it. A deep-linked detail screen with
 * nothing beneath it strands the user on back; declaring the base makes the
 * dispatcher build a sane stack instead of a floating leaf.
 */
data class NavigationIntent(
    val route: Any,
    val baseRoute: Any = HomeRoute,
)
