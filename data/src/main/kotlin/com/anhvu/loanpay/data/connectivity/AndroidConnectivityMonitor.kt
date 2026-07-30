package com.anhvu.loanpay.data.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.anhvu.loanpay.domain.connectivity.ConnectivityMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ConnectivityManager's callback API wrapped as a Flow.
 *
 * KOTLIN: callbackFlow is the canonical bridge from listener-style APIs —
 * register on collection, trySend on every callback, unregister in awaitClose
 * so the listener's lifetime IS the collector's lifetime. The
 * distinctUntilChanged filters the duplicate onCapabilitiesChanged storms
 * ConnectivityManager is famous for. // VS-IOS: NWPathMonitor's handler gets
 * the same treatment with an AsyncStream in the twin.
 */
@Singleton
class AndroidConnectivityMonitor
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : ConnectivityMonitor {
        override val isOnline: Flow<Boolean> =
            callbackFlow {
                val manager = context.getSystemService(ConnectivityManager::class.java)
                val callback =
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            trySend(true)
                        }

                        override fun onLost(network: Network) {
                            trySend(false)
                        }
                    }
                trySend(manager.activeNetworkIsOnline())
                val request =
                    NetworkRequest
                        .Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .build()
                manager.registerNetworkCallback(request, callback)
                awaitClose { manager.unregisterNetworkCallback(callback) }
            }.distinctUntilChanged()

        private fun ConnectivityManager.activeNetworkIsOnline(): Boolean {
            val capabilities = getNetworkCapabilities(activeNetwork) ?: return false
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }
