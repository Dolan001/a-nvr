package com.example.a_nvr

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.InetSocketAddress

/** Bounded TCP diagnostic on the selected Wi-Fi network; an open port is not RTSP proof. */
internal object LocalRtspPortProbe {
    fun check(context: Context, host: String): String {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.allNetworks.firstOrNull {
            manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return "NO_WIFI"
        for (port in intArrayOf(554, 8554, 10554, 80, 443)) {
            try {
                network.socketFactory.createSocket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 400)
                }
                return when (port) {
                    554 -> "TCP_554_OPEN"
                    8554 -> "TCP_8554_OPEN"
                    10554 -> "TCP_10554_OPEN"
                    else -> "HOST_TCP_REACHABLE"
                }
            } catch (_: Exception) {
                // A refused/timed-out port says nothing about other services.
            }
        }
        return "NO_TESTED_PORT_OPEN"
    }
}
