package com.anhvu.loanpay.domain.model

import com.anhvu.loanpay.domain.money.Money

/**
 * Aggregated totals shown in the loan-list header. Assembled client-side by
 * fanning out per-loan requests, so it is explicitly PARTIAL-failure tolerant:
 * [failedLoans] > 0 means the totals are a floor, not the truth, and the UI
 * must say so rather than present a wrong number as exact.
 */
data class PortfolioSummary(
    val totalOutstanding: Money,
    val totalOverdue: Money,
    val activeLoanCount: Int,
    val failedLoans: Int,
)
