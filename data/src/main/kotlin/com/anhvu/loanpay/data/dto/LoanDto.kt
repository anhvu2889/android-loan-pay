package com.anhvu.loanpay.data.dto

import kotlinx.serialization.Serializable

/**
 * Wire shape of a loan, matching the mock server's db.json.
 *
 * FINTECH: money travels as decimal STRINGS ("187.50"), never JSON numbers.
 * A JSON number decodes through Double somewhere in almost every pipeline,
 * and the moment it does the amount is no longer exact. The string survives
 * untouched until BigDecimal parses it.
 *
 * ARCH: DTOs are dumb mirrors of the wire — all validation lives in the
 * mapper, which converts field-by-field and reports the failing KEY PATH
 * instead of leaking payload contents.
 */
@Serializable
data class LoanDto(
    val id: String,
    val customerName: String,
    val deviceModel: String,
    val deviceImageUrl: String? = null,
    val currency: String,
    val principal: String,
    val outstanding: String,
    val status: String,
    val startDate: String,
    val installments: List<InstallmentDto> = emptyList(),
)

@Serializable
data class InstallmentDto(
    val index: Int,
    val dueDate: String,
    val amount: String,
    val status: String,
    val paidOn: String? = null,
)
