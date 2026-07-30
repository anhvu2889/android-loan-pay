package com.anhvu.loanpay.feature.support

import kotlinx.serialization.Serializable

@Serializable
data class SupportCallbackRoute(
    val topic: String,
)
