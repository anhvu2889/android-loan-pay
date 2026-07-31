package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.domain.model.LoanApplication
import com.anhvu.loanpay.domain.repository.ApplicationReceipt
import com.anhvu.loanpay.domain.repository.LoanApplicationRepository
import com.anhvu.loanpay.domain.time.AppClock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FakeLoanApplicationRepository
    @Inject
    constructor(
        private val gateway: FakeGateway,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : LoanApplicationRepository {
        override suspend fun submit(application: LoanApplication): ApplicationReceipt =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.SUBMIT_APPLICATION) {
                    ApplicationReceipt(
                        applicationId = "app-${UUID.randomUUID()}",
                        submittedAt = clock.now(),
                    )
                }
            }
    }
