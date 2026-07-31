package com.anhvu.loanpay.featurekit.contracts

import kotlinx.serialization.Serializable

/**
 * ARCH: the ONLY routes features may know about each other. A feature's
 * internal screens stay internal; when feature A navigates into feature B it
 * targets one of these contracts, and B registers the composable for it.
 * Cross-feature navigation without cross-feature dependencies.
 * // VS-IOS: the iOS twin's shared NavigationIntent enum plays this role.
 */
@Serializable
object HomeRoute

@Serializable
object LoginRoute

@Serializable
data class PaymentRoute(
    val loanId: String,
)
