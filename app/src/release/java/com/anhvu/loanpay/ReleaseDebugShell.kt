package com.anhvu.loanpay

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/** Release builds carry no debug tooling — this is the entire implementation. */
class ReleaseDebugShell
    @Inject
    constructor() : DebugShell {
        override val isAvailable: Boolean = false

        override fun registerRoutes(
            builder: NavGraphBuilder,
            navController: NavHostController,
        ) {
            // Nothing to register.
        }

        override fun open(navController: NavHostController) {
            // Unreachable: the shell never shows the entry point.
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DebugShellModule {
    @Binds
    abstract fun bindDebugShell(impl: ReleaseDebugShell): DebugShell
}
