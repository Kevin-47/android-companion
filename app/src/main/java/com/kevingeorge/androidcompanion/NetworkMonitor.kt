package com.kevingeorge.androidcompanion

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log

/**
 * Monitors active network connectivity via [ConnectivityManager.NetworkCallback]
 * so [ClipboardSyncService] can reconnect immediately when Wi-Fi recovers or switches.
 * Author: kevingeorge
 */
class NetworkMonitor(
    context: Context,
    private val onNetworkAvailable: () -> Unit,
    private val onNetworkLost: () -> Unit
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Log.d(TAG, "Network available: $network")
            ClipboardState.updateNetworkAvailable(true)
            onNetworkAvailable()
        }

        override fun onLost(network: Network) {
            Log.d(TAG, "Network lost: $network")
            val stillConnected = isCurrentlyConnected()
            ClipboardState.updateNetworkAvailable(stillConnected)
            if (!stillConnected) {
                onNetworkLost()
            }
        }
    }

    fun start() {
        val cm = connectivityManager ?: return
        if (registered) return
        ClipboardState.updateNetworkAvailable(isCurrentlyConnected())
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            cm.registerNetworkCallback(request, callback)
            registered = true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register NetworkCallback: ${e.message}")
        }
    }

    fun stop() {
        val cm = connectivityManager ?: return
        if (!registered) return
        try {
            cm.unregisterNetworkCallback(callback)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to unregister NetworkCallback: ${e.message}")
        } finally {
            registered = false
        }
    }

    private fun isCurrentlyConnected(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        private const val TAG = "NetworkMonitor"
    }
}
