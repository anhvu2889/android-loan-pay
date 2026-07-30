package com.anhvu.loanpay.data.dto

import kotlinx.serialization.Serializable

@Serializable
data class PaymentMethodDto(
    val id: String,
    val label: String,
    val kind: String,
    val lastFourDigits: String? = null,
)
