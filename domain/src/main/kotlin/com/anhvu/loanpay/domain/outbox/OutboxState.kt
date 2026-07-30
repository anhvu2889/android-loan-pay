package com.anhvu.loanpay.domain.outbox

enum class OutboxState {
    PENDING,
    IN_FLIGHT,
    FAILED,
    DONE,
}
