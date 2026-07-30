package com.anhvu.loanpay.feature.payment

import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.anhvu.loanpay.feature.payment.deeplink.PaymentDeepLinkHandler
import com.anhvu.loanpay.feature.payment.flow.PaymentScreen
import com.anhvu.loanpay.feature.payment.flow.PaymentViewModel
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import com.anhvu.loanpay.featurekit.contracts.HomeRoute
import com.anhvu.loanpay.featurekit.contracts.PaymentRoute
import javax.inject.Inject

class PaymentFeatureEntry
    @Inject
    constructor(
        paymentDeepLinkHandler: PaymentDeepLinkHandler,
    ) : FeatureEntry {
        override val featureId: String = "payment"

        override val deepLinkHandler: DeepLinkHandler = paymentDeepLinkHandler

        override fun registerRoutes(
            builder: NavGraphBuilder,
            navController: NavHostController,
        ) {
            builder.composable<PaymentRoute> {
                val viewModel: PaymentViewModel = hiltViewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()
                PaymentScreen(
                    state = state,
                    onAction = viewModel::onAction,
                    onDone = {
                        // FINTECH: typed back-stack unwind STRAIGHT to the list —
                        // detail and payment both pop, so neither back nor the
                        // task switcher can resurface the consumed confirmation.
                        // Navigation is part of the re-submission defense.
                        // // VS-IOS: the iOS twin truncates NavigationStack's
                        // typed path; popBackStack(route, inclusive=false) is the
                        // same cut expressed as an operation.
                        navController.popBackStack<HomeRoute>(inclusive = false)
                    },
                )
            }
        }
    }
