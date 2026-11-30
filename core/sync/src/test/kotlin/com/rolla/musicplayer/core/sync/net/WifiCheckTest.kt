package com.rolla.musicplayer.core.sync.net

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

/** Tag sync phase D, Task 3: automatic checks run only while the active network is Wi-Fi. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WifiCheckTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    private fun activeNetworkHas(transport: Int) {
        val network = checkNotNull(connectivity.activeNetwork) { "Robolectric starts with an active network" }
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addTransportType(transport)
        shadowOf(connectivity).setNetworkCapabilities(network, capabilities)
    }

    @Test
    fun wifi_isTrue() {
        activeNetworkHas(NetworkCapabilities.TRANSPORT_WIFI)

        assertTrue(isOnWifi(context))
    }

    @Test
    fun cellular_isFalse() {
        activeNetworkHas(NetworkCapabilities.TRANSPORT_CELLULAR)

        assertFalse(isOnWifi(context))
    }

    // The Wi-Fi capabilities stay registered; only the active network goes away.
    @Test
    fun noActiveNetwork_isFalse() {
        activeNetworkHas(NetworkCapabilities.TRANSPORT_WIFI)
        assertTrue("Wi-Fi while active (control)", isOnWifi(context))

        shadowOf(connectivity).setDefaultNetworkActive(false)

        assertFalse(isOnWifi(context))
    }
}
