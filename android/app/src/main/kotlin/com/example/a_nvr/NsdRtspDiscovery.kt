package com.example.a_nvr

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import java.net.Inet4Address
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** One user-triggered, time-bounded local RTSP service query; no endpoint login. */
internal object NsdRtspDiscovery {
    data class Candidate(val address: String, val port: Int)

    fun findCandidates(context: Context): List<Candidate> {
        val manager = context.getSystemService(NsdManager::class.java)
        val wifi = context.getSystemService(WifiManager::class.java)
        val lock = wifi.createMulticastLock("A-NVR-RTSP-NSD")
        lock.setReferenceCounted(false)
        val active = AtomicBoolean(true)
        val resolveCount = AtomicInteger(0)
        val candidates = java.util.Collections.synchronizedList(mutableListOf<Candidate>())
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) { }
            override fun onDiscoveryStopped(serviceType: String) { }
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { active.set(false) }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) { }
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!active.get() || resolveCount.incrementAndGet() > 16) return
                try {
                    manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) { }
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            if (!active.get()) return
                            val address = info.host as? Inet4Address ?: return
                            if ((!address.isSiteLocalAddress && !address.isLinkLocalAddress) ||
                                info.port !in 1..65535) return
                            candidates.add(Candidate(address.hostAddress ?: return, info.port))
                        }
                    })
                } catch (_: RuntimeException) { }
            }
        }
        try {
            lock.acquire()
            manager.discoverServices("_rtsp._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
            Thread.sleep(3500)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: RuntimeException) {
            // No result is equivalent to unavailable discovery; manual entry remains possible.
        } finally {
            active.set(false)
            try { manager.stopServiceDiscovery(listener) } catch (_: RuntimeException) { }
            if (lock.isHeld) lock.release()
        }
        return candidates.distinctBy { it.address to it.port }.take(16)
    }
}
