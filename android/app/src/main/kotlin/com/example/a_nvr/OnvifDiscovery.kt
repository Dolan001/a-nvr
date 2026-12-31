package com.example.a_nvr

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.io.ByteArrayInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** Explicit, bounded WS-Discovery probe. A response is a candidate, never trusted identity. */
internal object OnvifDiscovery {
    class DiscoveryException(val code: String) : RuntimeException()

    fun findCandidates(context: Context): List<String> {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: throw DiscoveryException("NO_WIFI")
        val wifi = context.getSystemService(WifiManager::class.java)
        val lock = wifi.createMulticastLock("A-NVR-ONVIF-probe")
        lock.setReferenceCounted(false)
        val candidates = LinkedHashSet<String>()
        val probeTypes = listOf("", "<d:Types>tds:Device</d:Types>",
            "<d:Types>dn:NetworkVideoTransmitter</d:Types>")
        try {
            lock.acquire()
            DatagramSocket(null).use { socket ->
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(0))
                network.bindSocket(socket)
                socket.soTimeout = 350
                val multicast = InetAddress.getByName("239.255.255.250")
                for (types in probeTypes) {
                    val message = """<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope" xmlns:a="http://schemas.xmlsoap.org/ws/2004/08/addressing" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery" xmlns:tds="http://www.onvif.org/ver10/device/wsdl" xmlns:dn="http://www.onvif.org/ver10/network/wsdl"><s:Header><a:Action>http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</a:Action><a:MessageID>uuid:${UUID.randomUUID()}</a:MessageID><a:To>urn:schemas-xmlsoap-org:ws:2005:04:discovery</a:To></s:Header><s:Body><d:Probe>$types</d:Probe></s:Body></s:Envelope>"""
                    val bytes = message.toByteArray(StandardCharsets.UTF_8)
                    socket.send(DatagramPacket(bytes, bytes.size, multicast, 3702))
                }
                val deadline = android.os.SystemClock.elapsedRealtime() + 3500
                var replies = 0
                while (android.os.SystemClock.elapsedRealtime() < deadline && replies < 16) {
                    val buffer = ByteArray(16_384)
                    val reply = DatagramPacket(buffer, buffer.size)
                    try { socket.receive(reply) } catch (_: java.net.SocketTimeoutException) { continue }
                    replies++
                    val source = reply.address as? Inet4Address ?: continue
                    if (!source.isSiteLocalAddress && !source.isLinkLocalAddress) continue
                    if (validProbeMatch(buffer, reply.length)) candidates.add(source.hostAddress ?: continue)
                }
            }
        } catch (_: SecurityException) {
            throw DiscoveryException("PERMISSION_DENIED")
        } catch (_: Exception) {
            throw DiscoveryException("DISCOVERY_FAILED")
        } finally {
            if (lock.isHeld) lock.release()
        }
        return candidates.toList()
    }

    private fun validProbeMatch(bytes: ByteArray, length: Int): Boolean = try {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes, 0, length))
        val matches = document.getElementsByTagNameNS("http://schemas.xmlsoap.org/ws/2005/04/discovery", "ProbeMatch")
        matches.length > 0 || document.getElementsByTagNameNS("http://docs.oasis-open.org/ws-dd/ns/discovery/2009/01", "ProbeMatch").length > 0
    } catch (_: Exception) {
        false
    }
}
