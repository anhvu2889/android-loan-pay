package com.anhvu.loanpay.domain.connectivity

import kotlinx.coroutines.flow.Flow

/**
 * Whether the device currently has a usable network path. Implementations
 * must filter duplicate emissions — consumers react to CHANGES.
 */
interface ConnectivityMonitor {
    val isOnline: Flow<Boolean>
}
