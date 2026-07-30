package com.anhvu.loanpay.feature.loans

import kotlinx.serialization.Serializable

/**
 * KOTLIN: type-safe navigation routes — a route is a @Serializable type, its
 * arguments are constructor parameters, and navigating to a misspelled or
 * mistyped destination is a compile error. // VS-IOS: the counterpart of the
 * iOS twin's Hashable route enum in NavigationStack's typed path.
 */
@Serializable
object LoanListRoute

@Serializable
data class LoanDetailRoute(
    val loanId: String,
)

@Serializable
object LoanApplicationRoute
