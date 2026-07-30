package com.anhvu.loanpay.data.error

import com.anhvu.loanpay.domain.error.DomainError
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * ARCH: the ONE place transport exceptions become DomainError. Every
 * repository implementation — fake and Retrofit alike — funnels failures
 * through here, so "what does a 401 mean" is answered exactly once in the
 * codebase. ViewModels never see IOException, HttpException or
 * SerializationException; they catch DomainError and are done.
 */
class ErrorMapper
    @Inject
    constructor() {
        @Suppress("MagicNumber")
        fun map(throwable: Throwable): DomainError =
            when (throwable) {
                // Already mapped — e.g. a mapper threw InvalidData with a key path.
                is DomainError -> throwable
                // FINTECH: a pin mismatch surfaces as SSLPeerUnverifiedException.
                // It maps to its own case so the UI and logs can never mistake a
                // possible man-in-the-middle for a flaky connection.
                is SSLPeerUnverifiedException -> DomainError.PinningFailure
                is UnknownHostException, is ConnectException -> DomainError.Offline
                is SocketTimeoutException -> DomainError.Timeout
                is HttpException ->
                    when (throwable.code()) {
                        401 -> DomainError.Unauthorized
                        404 -> DomainError.NotFound
                        in 500..599 -> DomainError.ServerError(code = throwable.code())
                        else -> DomainError.Unknown
                    }
                // FINTECH: the raw SerializationException message can echo payload
                // fragments (names, balances). Only the fact that decoding failed
                // crosses this boundary; precise key paths come from mappers that
                // validate field-by-field.
                is SerializationException -> DomainError.InvalidData(keyPath = "response")
                is IOException -> DomainError.Offline
                else -> DomainError.Unknown
            }
    }
