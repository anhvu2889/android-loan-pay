package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.domain.repository.AuthRepository
import com.anhvu.loanpay.domain.repository.SessionToken
import com.anhvu.loanpay.domain.time.AppClock
import java.time.Duration
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FakeAuthRepository
    @Inject
    constructor(
        private val gateway: FakeGateway,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : AuthRepository {
        override suspend fun login(
            username: String,
            password: String,
        ): SessionToken =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOGIN) {
                    SessionToken(
                        value = "fake-token-${UUID.randomUUID()}",
                        expiresAt = clock.now().plus(SESSION_LIFETIME),
                    )
                }
            }

        private companion object {
            val SESSION_LIFETIME: Duration = Duration.ofMinutes(30)
        }
    }
