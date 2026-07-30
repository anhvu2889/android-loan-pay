package com.anhvu.loanpay.feature.auth

import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.anhvu.loanpay.feature.auth.login.AuthViewModel
import com.anhvu.loanpay.feature.auth.login.LoginScreen
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import com.anhvu.loanpay.featurekit.contracts.LoginRoute
import javax.inject.Inject

class AuthFeatureEntry
    @Inject
    constructor() : FeatureEntry {
        override val featureId: String = "auth"

        override fun registerRoutes(
            builder: NavGraphBuilder,
            navController: NavHostController,
        ) {
            builder.composable<LoginRoute> {
                val viewModel: AuthViewModel = hiltViewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()
                LoginScreen(
                    state = state,
                    onAction = viewModel::onAction,
                    // ARCH: the screen only reports "authenticated" — WHERE to go
                    // next (the pending deep link, or home) is the app shell's
                    // decision, driven by SessionState.
                    onAuthenticated = { },
                )
            }
        }
    }
