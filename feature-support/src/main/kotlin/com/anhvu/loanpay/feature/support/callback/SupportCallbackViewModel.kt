package com.anhvu.loanpay.feature.support.callback

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anhvu.loanpay.domain.outbox.Outbox
import com.anhvu.loanpay.domain.outbox.OutboxPayload
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Request-a-callback: the user leaves a phone number, the request goes into
 * the OUTBOX — not to the network. Working offline is the entire point.
 */
@HiltViewModel
class SupportCallbackViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val outbox: Outbox,
    ) : ViewModel() {
        val topic: String =
            requireNotNull(savedStateHandle.get<String>("topic")) { "SupportCallbackRoute requires topic" }

        private val mutableState = MutableStateFlow(SupportCallbackState())
        val state: StateFlow<SupportCallbackState> = mutableState

        fun onPhoneChanged(value: String) {
            mutableState.update { it.copy(phoneNumber = value) }
        }

        fun submit() {
            val current = mutableState.value
            if (!current.canSubmit) return
            viewModelScope.launch {
                outbox.enqueue(
                    OutboxPayload.SupportCallbackRequest(
                        topic = topic,
                        phoneNumber = current.phoneNumber.trim(),
                    ),
                )
                mutableState.update { it.copy(queuedDialogVisible = true) }
            }
        }

        fun dismissDialog() {
            mutableState.update { it.copy(queuedDialogVisible = false) }
        }
    }

data class SupportCallbackState(
    val phoneNumber: String = "",
    val queuedDialogVisible: Boolean = false,
) {
    val canSubmit: Boolean = phoneNumber.matches(Regex("\\+?\\d{9,13}"))
}
