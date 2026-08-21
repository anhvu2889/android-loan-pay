package com.anhvu.loanpay.feature.loans

import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.anhvu.loanpay.feature.loans.apply.ApplicationFormScreen
import com.anhvu.loanpay.feature.loans.apply.ApplicationFormViewModel
import com.anhvu.loanpay.feature.loans.deeplink.LoansDeepLinkHandler
import com.anhvu.loanpay.feature.loans.detail.LoanDetailScreen
import com.anhvu.loanpay.feature.loans.detail.LoanDetailViewModel
import com.anhvu.loanpay.feature.loans.list.LoanListScreen
import com.anhvu.loanpay.feature.loans.list.LoanListViewModel
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import com.anhvu.loanpay.featurekit.contracts.HomeRoute
import com.anhvu.loanpay.featurekit.contracts.PaymentRoute
import javax.inject.Inject

/**
 * ARCH: the loans feature's ONLY public surface. Everything else in this
 * module is internal — the app module wires this entry into the NavHost and
 * never learns what screens exist inside.
 */
class LoansFeatureEntry
    @Inject
    constructor(
        loansDeepLinkHandler: LoansDeepLinkHandler,
    ) : FeatureEntry {
        override val featureId: String = "loans"

        override val deepLinkHandler: DeepLinkHandler = loansDeepLinkHandler

        override fun registerRoutes(
            builder: NavGraphBuilder,
            navController: NavHostController,
        ) {
            builder.composable<HomeRoute> {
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
                    onOpenLoan = { id -> navController.navigate(LoanDetailRoute(loanId = id.value)) },
                    onApply = { navController.navigate(LoanApplicationRoute) },
                )
            }

            builder.composable<LoanDetailRoute> { entry ->
                val viewModel: LoanDetailViewModel = hiltViewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()
                val statementDownload by viewModel.statementDownload.collectAsStateWithLifecycle()
                val route = entry.toRoute<LoanDetailRoute>()
                LoanDetailScreen(
                    state = state,
                    onRetry = viewModel::retry,
                    // ARCH: navigation to another feature goes through the
                    // PaymentRoute CONTRACT — loans never imports payment code.
                    onPay = { navController.navigate(PaymentRoute(loanId = route.loanId)) },
                    statementDownload = statementDownload,
                    onDownloadStatement = viewModel::downloadStatement,
                )
            }

            builder.composable<LoanApplicationRoute> {
                val viewModel: ApplicationFormViewModel = hiltViewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()
                ApplicationFormScreen(
                    state = state,
                    onAction = viewModel::onAction,
                    onSubmitted = { navController.popBackStack() },
                )
            }
        }
    }
