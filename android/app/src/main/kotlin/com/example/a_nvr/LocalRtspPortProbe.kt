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
        val openPorts = mutableListOf<Int>()
        for (port in intArrayOf(554, 8554, 10554, 80, 443, 8899, 8080)) {
            try {
                network.socketFactory.createSocket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 400)
                }
                openPorts.add(port)
            } catch (_: Exception) {
                // A refused/timed-out port says nothing about other services.
            }
        }
        return if (openPorts.isEmpty()) "NO_TESTED_PORT_OPEN" else
            "OPEN_PORTS:${openPorts.joinToString(",")}" // Fixed port numbers only; no host in result.
    }
}
