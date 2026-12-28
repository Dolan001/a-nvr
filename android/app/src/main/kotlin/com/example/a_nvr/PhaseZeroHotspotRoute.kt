package com.example.a_nvr

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** Selects one same-subnet downstream address. Native RTSP must still verify its socket source. */
internal object PhaseZeroHotspotRoute {
    fun localAddress(context: Context, targetHost: String): String? {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val networks = manager.allNetworks
        val upstreamAddresses = networks.flatMap { network ->
            manager.getLinkProperties(network)?.linkAddresses
                ?.mapNotNull { (it.address as? Inet4Address)?.hostAddress } ?: emptyList()
        }.toSet()
        val target = InetAddress.getByName(targetHost) as? Inet4Address ?: return null
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: return null
        val matches = interfaces.asSequence()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses.asSequence() }
            .mapNotNull { address ->
                val local = address.address as? Inet4Address ?: return@mapNotNull null
                val hostAddress = local.hostAddress ?: return@mapNotNull null
                if (!local.isSiteLocalAddress || hostAddress in upstreamAddresses ||
                    !PhaseZeroIpv4Subnet.matches(local.address, target.address,
                        address.networkPrefixLength.toInt())) return@mapNotNull null
                hostAddress
            }
            .distinct()
            .take(2)
            .toList()
        return matches.singleOrNull()
    }
}
