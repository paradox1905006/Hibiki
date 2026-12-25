// Hibiki — GPL-3.0. Network availability check.
//
// Hibiki previously had no ConnectivityManager use at all (the
// only HTTP callers just tried and failed gracefully). The Online
// section needs to know whether to show the Online home or the
// offline fallback (Downloads / Device first), so this one small
// helper exists. It uses only Android framework APIs.
package com.dparadox.hibiki.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest

object OnlineConnectivity {
    /** True when there is a network with validated internet access. */
    fun isOnline(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return false
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Watch connectivity changes. Calls [onChange] on every
     * available / lost / capability change; the caller runs it on
     * the main thread (Compose state must be set there). Returns
     * an unregister lambda — the caller MUST call it on dispose,
     * or the callback leaks with the Activity.
     * Requires API 24+ (Hibiki minSdk is 26).
     */
    fun observe(context: Context, onChange: (Boolean) -> Unit): () -> Unit {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            private fun report() { onChange(isOnline(context)) }
            override fun onAvailable(network: Network) = report()
            override fun onLost(network: Network) = report()
            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities
            ) = report()
        }
        return try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            manager.registerNetworkCallback(request, callback)
            val unregister: () -> Unit = {
                runCatching { manager.unregisterNetworkCallback(callback) }
            }
            unregister
        } catch (e: Exception) {
            val noop: () -> Unit = {}
            noop
        }
    }
}
