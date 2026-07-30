package com.anhvu.loanpay.feature.support

import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.anhvu.loanpay.feature.support.callback.SupportCallbackScreen
import com.anhvu.loanpay.feature.support.callback.SupportCallbackViewModel
import com.anhvu.loanpay.feature.support.deeplink.SupportDeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import javax.inject.Inject

class SupportFeatureEntry
    @Inject
    constructor(
        supportDeepLinkHandler: SupportDeepLinkHandler,
    ) : FeatureEntry {
        override val featureId: String = "support"

        override val deepLinkHandler: DeepLinkHandler = supportDeepLinkHandler

        override fun registerRoutes(
            builder: NavGraphBuilder,
            navController: NavHostController,
        ) {
            builder.composable<SupportCallbackRoute> {
                val viewModel: SupportCallbackViewModel = hiltViewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()
                SupportCallbackScreen(
                    topic = viewModel.topic,
                    state = state,
                    onPhoneChanged = viewModel::onPhoneChanged,
                    onSubmit = viewModel::submit,
                    onDialogDismissed = viewModel::dismissDialog,
                    onFinished = { navController.popBackStack() },
                )
            }
        }
    }
