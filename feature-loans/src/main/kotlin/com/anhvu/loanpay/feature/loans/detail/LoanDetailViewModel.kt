package com.anhvu.loanpay.feature.loans.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.anhvu.loanpay.domain.cache.Origin
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.repository.LoanSnapshots
import com.anhvu.loanpay.domain.time.AppClock
import com.anhvu.loanpay.feature.loans.LoanDetailRoute
import com.anhvu.loanpay.featurekit.components.Freshness
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class LoanDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loanSnapshots: LoanSnapshots,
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

        /**
         * SWR read: an offline deep link into this screen renders the cached
         * loan instantly (marked with its age) instead of a blank error — the
         * flow only throws when there is truly nothing to show.
         */
        private fun load() {
            mutableState.value = LoanDetailUiState.Loading
            viewModelScope.launch {
                try {
                    loanSnapshots.loan(LoanId(route.loanId)).collect { snapshot ->
                        mutableState.value =
                            LoanDetailUiState.Loaded(
                                loan = snapshot.value,
                                today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate(),
                                freshness = snapshot.origin.toFreshness(),
                            )
                    }
                } catch (error: DomainError) {
                    mutableState.value = LoanDetailUiState.Error(error)
                }
            }
        }

        private fun Origin.toFreshness(): Freshness =
            when (this) {
                is Origin.Cache ->
                    Freshness.Stale(updatedMinutesAgo = Duration.between(storedAt, clock.now()).toMinutes())
                Origin.Network -> Freshness.Fresh
            }
    }
