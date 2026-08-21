package com.anhvu.loanpay.data.download

import com.anhvu.loanpay.domain.model.LoanId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The request record — the queue-owns-retry-state house rule applied to
 * downloads: the WORKER always reports success to WorkManager, and
 * attempts + outcome live here, exactly as the outbox keeps its own
 * attempt counts so WorkManager's backoff never fights the queue's.
 *
 * WHY in-memory (unlike the outbox's file): an outbox operation is
 * user-authored work that must survive process death; a download record is
 * DERIVED state — WorkManager itself guarantees the enqueued work survives
 * death, and the promoted PDF file is the durable artifact. Persisting the
 * counter would duplicate a guarantee the queue already provides.
 */
@Singleton
class StatementDownloadRecords
    @Inject
    constructor() {
        data class Record(
            val loanId: String,
            val attempts: Int,
            val outcome: Outcome,
        )

        enum class Outcome { RUNNING, COMPLETE, FAILED }

        private val mutableRecords = MutableStateFlow<Map<String, Record>>(emptyMap())

        val records: StateFlow<Map<String, Record>> = mutableRecords

        fun beginAttempt(loanId: LoanId): Int {
            var attempt = 0
            mutableRecords.update { current ->
                attempt = (current[loanId.value]?.attempts ?: 0) + 1
                current + (loanId.value to Record(loanId.value, attempt, Outcome.RUNNING))
            }
            return attempt
        }

        fun complete(loanId: LoanId) {
            mutableRecords.update { current ->
                val existing = current[loanId.value] ?: return@update current
                current + (loanId.value to existing.copy(outcome = Outcome.COMPLETE))
            }
        }

        fun fail(
            loanId: LoanId,
            attempt: Int,
        ) {
            mutableRecords.update { current ->
                current + (
                    loanId.value to
                        Record(loanId.value, attempt, Outcome.FAILED)
                )
            }
        }

        fun attempts(loanId: LoanId): Int = mutableRecords.value[loanId.value]?.attempts ?: 0
    }
