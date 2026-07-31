package com.anhvu.loanpay.debugmenu

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.anhvu.loanpay.DebugShell
import com.anhvu.loanpay.featurekit.contracts.DebugMenuSection
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
internal object DebugMenuRoute

/**
 * Debug-source-set implementation of the debug shell: registers the menu
 * route and knows how to open it. Sections arrive via multibinding — app-
 * owned sections (fake backend, flags) plus whatever features contribute.
 */
class RealDebugShell
    @Inject
    constructor(
        private val sections: Set<@JvmSuppressWildcards DebugMenuSection>,
    ) : DebugShell {
        override val isAvailable: Boolean = true

        override fun registerRoutes(
            builder: NavGraphBuilder,
            navController: NavHostController,
        ) {
            builder.composable<DebugMenuRoute> {
                DebugMenuScreen(sections = sections.sortedBy { it.title })
            }
        }

        override fun open(navController: NavHostController) {
            navController.navigate(DebugMenuRoute)
        }
    }
