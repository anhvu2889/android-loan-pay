package com.anhvu.loanpay.feature.loans.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.repository.LoanRepository
import com.anhvu.loanpay.domain.time.AppClock
import com.anhvu.loanpay.feature.loans.LoanDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class LoanDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loanRepository: LoanRepository,
        private val clock: AppClock,
    ) : ViewModel() {
        // KOTLIN: SavedStateHandle.toRoute decodes the @Serializable route —
        // the loan id arrives typed, not as a string bundle key lookup.
        // // VS-IOS: the iOS twin's typed path element carries the same id;
        // both make "wrong argument type" a compile-time impossibility.
        private val route: LoanDetailRoute = savedStateHandle.toRoute()

        private val mutableState = MutableStateFlow<LoanDetailUiState>(LoanDetailUiState.Loading)
        val state: StateFlow<LoanDetailUiState> = mutableState

        init {
            load()
        }

        fun retry() {
            load()
        }

        private fun load() {
            mutableState.value = LoanDetailUiState.Loading
            viewModelScope.launch {
                try {
                    val loan = loanRepository.loan(LoanId(route.loanId))
                    mutableState.value =
                        LoanDetailUiState.Loaded(
                            loan = loan,
                            today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate(),
                        )
                } catch (error: DomainError) {
                    mutableState.value = LoanDetailUiState.Error(error)
                }
            }
        }
    }
