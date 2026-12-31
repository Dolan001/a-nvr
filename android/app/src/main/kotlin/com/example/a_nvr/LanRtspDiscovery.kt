package com.example.a_nvr

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Explicit Phase 0 probe of RTSP ports on at most 254 hosts of the current private Wi-Fi subnet. */
internal object LanRtspDiscovery {
    private val ports = intArrayOf(554, 8554)

    fun findCandidates(context: Context): List<NsdRtspDiscovery.Candidate> {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: throw OnvifDiscovery.DiscoveryException("NO_WIFI")
        val link = cm.getLinkProperties(network) ?: return emptyList()
        val local = link.linkAddresses.firstOrNull {
            val address = it.address as? Inet4Address
            address != null && address.isSiteLocalAddress && it.prefixLength in 1..30
        } ?: return emptyList()
        val address = (local.address as Inet4Address).address
        val own = ipv4ToLong(address)
        val prefix = local.prefixLength.coerceAtLeast(24)
        val mask = (0xffffffffL shl (32 - prefix)) and 0xffffffffL
        val base = own and mask
        val last = base or (mask.inv() and 0xffffffffL)
        val executor = Executors.newFixedThreadPool(12)
        val completion = ExecutorCompletionService<NsdRtspDiscovery.Candidate?>(executor)
        val deadline = SystemClock.elapsedRealtime() + 12_000
        var submitted = 0
        try {
            for (host in (base + 1) until last) {
                if (host == own) continue
                for (port in ports) {
                    completion.submit {
                        if (Thread.currentThread().isInterrupted ||
                            SystemClock.elapsedRealtime() >= deadline) return@submit null
                        val bytes = byteArrayOf((host shr 24).toByte(), (host shr 16).toByte(),
                            (host shr 8).toByte(), host.toByte())
                        val remote = InetAddress.getByAddress(bytes)
                        try {
                            network.socketFactory.createSocket().use { socket ->
                                socket.connect(InetSocketAddress(remote, port), 250)
                            }
                            NsdRtspDiscovery.Candidate(remote.hostAddress ?: return@submit null, port)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    submitted++
                }
            }
            val found = LinkedHashSet<NsdRtspDiscovery.Candidate>()
            repeat(submitted) {
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining <= 0 || found.size >= 16) return found.toList()
                val future = completion.poll(remaining, TimeUnit.MILLISECONDS)
                    ?: return found.toList()
                val candidate = future.get()
                if (candidate != null) found.add(candidate)
            }
            return found.toList()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return emptyList()
        } finally {
            executor.shutdownNow()
        }
    }

    private fun ipv4ToLong(address: ByteArray): Long =
        address.fold(0L) { value, octet -> (value shl 8) or (octet.toLong() and 255) }
}
