package com.example.a_nvr

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID

/** Read-only ONVIF service advertisement probe; not an event subscription or support claim. */
internal object OnvifEventServiceProbe {
    fun check(context: Context, targetHost: String): String {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return "NO_WIFI"
        val wifi = context.getSystemService(WifiManager::class.java)
        val lock = wifi.createMulticastLock("A-NVR-event-probe")
        lock.setReferenceCounted(false)
        var sawTargetReply = false
        var endpointProblem = "ONVIF_REPLY_NO_SAFE_ENDPOINT"
        val deviceUrl = try {
            lock.acquire()
            DatagramSocket(null).use { socket ->
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(0))
                network.bindSocket(socket)
                socket.soTimeout = 350
                val probeTypes = listOf("", "<d:Types>tds:Device</d:Types>",
                    "<d:Types>dn:NetworkVideoTransmitter</d:Types>")
                val multicast = InetAddress.getByName("239.255.255.250")
                for (types in probeTypes) {
                    val probe = """<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope" xmlns:a="http://schemas.xmlsoap.org/ws/2004/08/addressing" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery" xmlns:tds="http://www.onvif.org/ver10/device/wsdl" xmlns:dn="http://www.onvif.org/ver10/network/wsdl"><s:Header><a:Action>http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</a:Action><a:MessageID>uuid:${UUID.randomUUID()}</a:MessageID><a:To>urn:schemas-xmlsoap-org:ws:2005:04:discovery</a:To></s:Header><s:Body><d:Probe>$types</d:Probe></s:Body></s:Envelope>"""
                    val bytes = probe.toByteArray(StandardCharsets.UTF_8)
                    socket.send(DatagramPacket(bytes, bytes.size, multicast, 3702))
                }
                val deadline = SystemClock.elapsedRealtime() + 3500
                var replies = 0
                var found: String? = null
                while (SystemClock.elapsedRealtime() < deadline && replies < 16 && found == null) {
                    val buffer = ByteArray(16_384)
                    val reply = DatagramPacket(buffer, buffer.size)
                    try { socket.receive(reply) } catch (_: java.net.SocketTimeoutException) { continue }
                    replies++
                    if (reply.address.hostAddress != targetHost) continue
                    if (!OnvifProbeXml.hasProbeMatch(buffer.copyOf(reply.length))) continue
                    sawTargetReply = true
                    found = OnvifProbeXml.deviceXAddr(buffer.copyOf(reply.length), targetHost)
                    if (found == null) {
                        endpointProblem = OnvifProbeXml.endpointProblem(
                            buffer.copyOf(reply.length), targetHost)
                    }
                }
                found
            }
        } catch (_: SecurityException) {
            return "PERMISSION_DENIED"
        } catch (_: Exception) {
            return "PROBE_FAILED"
        } finally {
            if (lock.isHeld) lock.release()
        } ?: return if (sawTargetReply) endpointProblem else "NO_ONVIF_REPLY"

        val connection = try {
            (network.openConnection(URL(deviceUrl)) as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 3000
                readTimeout = 3000
                doOutput = true
                setRequestProperty("Content-Type",
                    "application/soap+xml; charset=utf-8; action=\"http://www.onvif.org/ver10/device/wsdl/GetServices\"")
            }
        } catch (_: Exception) {
            return "PROBE_FAILED"
        }
        return try {
            val body = """<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope" xmlns:tds="http://www.onvif.org/ver10/device/wsdl"><s:Body><tds:GetServices><tds:IncludeCapability>false</tds:IncludeCapability></tds:GetServices></s:Body></s:Envelope>"""
            connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            when (connection.responseCode) {
                HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN ->
                    "AUTH_REQUIRED"
                HttpURLConnection.HTTP_OK -> {
                    val bytes = connection.inputStream.use { stream ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(4096)
                        while (output.size() <= 65_536) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                    OnvifProbeXml.classifyServices(bytes)
                }
                else -> "SERVICE_PROBE_UNAVAILABLE"
            }
        } catch (_: Exception) {
            "SERVICE_PROBE_UNAVAILABLE"
        } finally {
            connection.disconnect()
        }
    }
}
