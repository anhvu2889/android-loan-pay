package com.anhvu.loanpay.domain.repository

import com.anhvu.loanpay.domain.model.LoanApplication
import java.time.Instant

interface LoanApplicationRepository {
    suspend fun submit(application: LoanApplication): ApplicationReceipt
}

data class ApplicationReceipt(
    val applicationId: String,
    val submittedAt: Instant,
)
