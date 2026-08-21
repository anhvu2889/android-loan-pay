package com.anhvu.loanpay.debugmenu

import com.anhvu.loanpay.DebugShell
import com.anhvu.loanpay.featurekit.contracts.DebugMenuSection
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * Debug-source-set wiring: the real shell plus the app-owned sections.
 * The release source set contains a module with the same name binding a
 * no-op shell and NO sections — the debug menu code is absent from the
 * release APK, not hidden in it.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class DebugShellModule {
    @Binds
    abstract fun bindDebugShell(impl: RealDebugShell): DebugShell

    @Binds
    @IntoSet
    abstract fun bindFakeBackendSection(impl: FakeBackendSection): DebugMenuSection

    @Binds
    @IntoSet
    abstract fun bindFlagsSection(impl: FeatureFlagsSection): DebugMenuSection

    @Binds
    @IntoSet
    abstract fun bindEnvironmentSection(impl: EnvironmentSection): DebugMenuSection

    @Binds
    @IntoSet
    abstract fun bindLoginModeSection(impl: LoginModeSection): DebugMenuSection
}
