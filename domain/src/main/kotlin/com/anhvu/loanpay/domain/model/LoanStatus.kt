package com.anhvu.loanpay.domain.model

/**
 * KOTLIN: an enum, not a sealed interface — the set of statuses is closed and
 * no case carries payload. The rule of thumb used across this codebase:
 * enum for closed sets of bare tags, sealed interface the moment any case
 * needs associated data (see DomainError, PaymentState).
 * // VS-IOS: Swift blurs this line because its enums carry associated values;
 * Kotlin splits the concept into enum (tags) vs sealed hierarchy (tagged data).
 */
enum class LoanStatus {
    ACTIVE,
    OVERDUE,
    PAID_OFF,
    DEFAULTED,
}
