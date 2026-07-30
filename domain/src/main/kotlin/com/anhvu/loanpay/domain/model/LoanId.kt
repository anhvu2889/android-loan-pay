package com.anhvu.loanpay.domain.model

/**
 * KOTLIN: a value class gives id-safety (a LoanId can never be passed where a
 * customer id belongs) at zero runtime cost — the wrapper erases to String in
 * bytecode. // VS-IOS: the Swift twin gets the same guarantee from a
 * one-field struct; both erase the abstraction at runtime.
 */
@JvmInline
value class LoanId(
    val value: String,
)
