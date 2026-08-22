package com.anhvu.loanpay.data.fake

/**
 * Every fake "endpoint" the debug menu can break independently. Failure is
 * configured PER ENDPOINT because real incidents are partial — the list loads
 * while fee quotes 500, search times out while everything else is fine.
 */
enum class FakeEndpoint {
    LOANS,
    LOAN_DETAIL,
    SEARCH,
    PAYMENT_METHODS,
    FEE_QUOTE,
    SUBMIT_PAYMENT,
    SUBMIT_APPLICATION,
    LOGIN,
    TOKEN_REFRESH,
    SUPPORT_CALLBACK,
    STATEMENT,
}
