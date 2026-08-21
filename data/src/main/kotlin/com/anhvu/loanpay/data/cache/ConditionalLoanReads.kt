package com.anhvu.loanpay.data.cache

import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.Page

/**
 * The revalidation seam under the SWR decorator: a read that can answer
 * "unchanged" instead of re-shipping the body.
 *
 * WHY: the SWR decorator already saves the user from blank screens; the
 * conditional GET saves the radio and the serializer from re-shipping what
 * the encrypted cache already holds. With no validator to offer
 * ([ifNoneMatch] = null) the read degrades to a plain fetch.
 *
 * // VS-IOS: OkHttp's built-in HTTP cache could do all of this transparently
 * — but it writes its own PLAINTEXT files. Hand-rolling the ETag keeps the
 * mechanism visible in the decorator and the cached loan book encrypted
 * under our own Keystore key. (The iOS twin hand-rolls beside URLCache for
 * the same reason: its protected cache, its rules.)
 */
interface ConditionalLoanReads {
    suspend fun firstPage(ifNoneMatch: String?): ConditionalResult<Page<Loan>>

    suspend fun loan(
        id: LoanId,
        ifNoneMatch: String?,
    ): ConditionalResult<Loan>
}

sealed interface ConditionalResult<out T> {
    /** A fresh body, plus the validator naming exactly these bytes. */
    data class Changed<T>(
        val value: T,
        val etag: String?,
    ) : ConditionalResult<T>

    /** 304 — the cached bytes are current; no body crossed the wire. */
    data object NotModified : ConditionalResult<Nothing>
}
