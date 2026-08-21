package com.anhvu.loanpay.feature.auth

import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.anhvu.loanpay.feature.auth.login.AuthViewModel
import com.anhvu.loanpay.feature.auth.login.LoginScreen
import com.anhvu.loanpay.feature.auth.oauth.OAuthCallbackHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.FeatureEntry
import com.anhvu.loanpay.featurekit.contracts.LoginRoute
import javax.inject.Inject

class AuthFeatureEntry
    @Inject
    constructor(
        oauthCallbackHandler: OAuthCallbackHandler,
    ) : FeatureEntry {
        override val featureId: String = "auth"

        /** loanpay://oauth/callback — the PKCE redirect leg. */
        override val deepLinkHandler: DeepLinkHandler = oauthCallbackHandler

        override fun registerRoutes(
            builder: NavGraphBuilder,
            navController: NavHostController,
        ) {
            builder.composable<LoginRoute> {
                val viewModel: AuthViewModel = hiltViewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()
                val context = LocalContext.current
                // KOTLIN: Custom Tabs is an Activity hand-off, not a
                // composable — the one-shot channel fires it exactly once per
                // authorize request. // VS-IOS: ASWebAuthenticationSession is
                // the twin's same hand-off, with the callback built into the
                // API instead of arriving as a deep link.
                LaunchedEffect(viewModel) {
                    viewModel.authorizeUrls.collect { url ->
                        CustomTabsIntent.Builder().build().launchUrl(context, url.toUri())
                    }
                }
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
