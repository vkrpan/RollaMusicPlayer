package com.rolla.musicplayer.core.sync.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Whether the active network is Wi-Fi right now: automatic syncs run on Wi-Fi only. Needs `ACCESS_NETWORK_STATE`; any
 * failure (no service, a missing permission) counts as "not on Wi-Fi".
 */
// Any platform failure must mean "no automatic check", never a crash; the answer is all the caller needs.
@Suppress("TooGenericExceptionCaught", "SwallowedException")
internal fun isOnWifi(context: Context): Boolean = try {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
} catch (error: RuntimeException) {
    false
}
