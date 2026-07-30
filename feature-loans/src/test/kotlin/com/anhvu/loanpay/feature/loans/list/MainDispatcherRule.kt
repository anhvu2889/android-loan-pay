package com.anhvu.loanpay.feature.loans.list

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * KOTLIN: viewModelScope launches on Dispatchers.Main; tests replace Main
 * with a TestDispatcher so every coroutine the ViewModel owns runs on the
 * test's VIRTUAL clock. Passing the same dispatcher to runTest makes delay(),
 * debounce() and backoff advance by advanceTimeBy/advanceUntilIdle with zero
 * real waiting. // VS-IOS: the iOS twin gates continuations by hand to get
 * determinism; virtual time gives it wholesale.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
