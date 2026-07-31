package com.anhvu.loanpay.featurekit.contracts

import androidx.compose.runtime.Composable

/**
 * A feature's section in the debug menu (failure knobs, flags, environment).
 *
 * ARCH: the menu is ASSEMBLED, not authored — each feature contributes its
 * own section next to the code it controls, so a knob can never drift from
 * the feature it configures. The assembled menu ships in DEBUG builds only.
 */
interface DebugMenuSection {
    val title: String

    @Composable
    fun Content()
}
