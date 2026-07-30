package com.anhvu.loanpay.domain.model

data class PaymentMethod(
    val id: PaymentMethodId,
    val label: String,
    val kind: Kind,
    val lastFourDigits: String?,
) {
    enum class Kind {
        CARD,
        BANK_ACCOUNT,
        MOBILE_WALLET,
    }
}

@JvmInline
value class PaymentMethodId(
    val value: String,
)
