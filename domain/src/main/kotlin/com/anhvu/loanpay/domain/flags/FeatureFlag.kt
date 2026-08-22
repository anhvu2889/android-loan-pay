package com.anhvu.loanpay.domain.flags

/**
 * The complete flag inventory. Every flag declares its owner, purpose and
 * removal condition HERE, next to the code, because a flag whose reason for
 * existing lives in someone's head is permanent by accident.
 */
enum class FeatureFlag(
    val key: String,
    val defaultValue: Boolean,
    val owner: String,
    val purpose: String,
    val removal: String,
) {
    SEARCH(
        key = "search_enabled",
        defaultValue = true,
        owner = "loans-team",
        purpose = "Gates loan search while relevance tuning is in progress.",
        removal = "Remove once search CTR is validated in production.",
    ),

    /** Ships dark: the row appears only where the flag is flipped on. */
    STATEMENT_DOWNLOAD(
        key = "statement_download_enabled",
        defaultValue = false,
        owner = "loans-team",
        purpose = "Gates the loan-statement PDF download while the delivery pipeline is validated.",
        removal = "Remove once statement delivery is validated in production and the row is permanent.",
    ),

    /**
     * FINTECH: the payments kill switch. Flags that can stop money movement
     * default OFF-able at runtime — when a payment provider incident starts,
     * support flips this instead of shipping an emergency release.
     */
    PAYMENTS_ENABLED(
        key = "payments_enabled",
        defaultValue = true,
        owner = "payments-team",
        purpose = "Kill switch for payment submission during provider incidents.",
        removal = "Permanent operational control — never removed.",
    ),
}
