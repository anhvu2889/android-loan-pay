package com.anhvu.loanpay.feature.loans

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.anhvu.loanpay.feature.loans.list.LoanListScreen
import com.anhvu.loanpay.feature.loans.list.LoanListViewModel
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import javax.inject.Inject

/**
 * ARCH: the loans feature's ONLY public surface. Everything else in this
 * module is internal — the app module wires this entry into the NavHost and
 * never learns what screens exist inside.
 */
class LoansFeatureEntry
    @Inject
    constructor() : FeatureEntry {
        override val featureId: String = "loans"

        override fun registerRoutes(
            builder: NavGraphBuilder,
            navController: NavHostController,
        ) {
            builder.composable<LoanListRoute> {
                val viewModel: LoanListViewModel = hiltViewModel()
                // KOTLIN: collectAsStateWithLifecycle stops collection when the
                // screen leaves STARTED — a backgrounded app stops observing
                // instead of rendering into the void. // VS-IOS: SwiftUI gets
                // this implicitly because body just doesn't execute off-screen;
                // Compose makes the lifecycle contract explicit.
                val state by viewModel.state.collectAsStateWithLifecycle()
                LoanListScreen(
                    state = state,
                    onAction = viewModel::onAction,
                    onOpenLoan = { /* Detail navigation lands with the detail screen. */ },
                )
            }
        }
    }
