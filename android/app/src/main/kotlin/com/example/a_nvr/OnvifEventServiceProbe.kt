package com.example.a_nvr

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.security.NetworkSecurityPolicy
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID

/** Read-only ONVIF service advertisement probe; not an event subscription or support claim. */
internal object OnvifEventServiceProbe {
    private const val GET_SERVICES_ACTION = "http://www.onvif.org/ver10/device/wsdl/GetServices"
    private val GET_SERVICES_BODY = """<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope" xmlns:tds="http://www.onvif.org/ver10/device/wsdl"><s:Body><tds:GetServices><tds:IncludeCapability>false</tds:IncludeCapability></tds:GetServices></s:Body></s:Envelope>"""

    /** One same-host, standard ONVIF device path. No credentials or camera mutation. */
    fun checkStandardPath(context: Context, targetHost: String): String {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return "NO_WIFI"
        val url = URL("http", targetHost, 80, "/onvif/device_service")
        val reply = requestServices(network, url, 1500) ?: return "STANDARD_PATH_UNAVAILABLE"
        return OnvifProbeXml.classifyStandardDeviceReply(reply.first, reply.second)
    }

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
                val selectedCamera = InetAddress.getByName(targetHost)
                for (types in probeTypes) {
                    val probe = """<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope" xmlns:a="http://schemas.xmlsoap.org/ws/2004/08/addressing" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery" xmlns:tds="http://www.onvif.org/ver10/device/wsdl" xmlns:dn="http://www.onvif.org/ver10/network/wsdl"><s:Header><a:Action>http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</a:Action><a:MessageID>uuid:${UUID.randomUUID()}</a:MessageID><a:To>urn:schemas-xmlsoap-org:ws:2005:04:discovery</a:To></s:Header><s:Body><d:Probe>$types</d:Probe></s:Body></s:Envelope>"""
                    val bytes = probe.toByteArray(StandardCharsets.UTF_8)
                    socket.send(DatagramPacket(bytes, bytes.size, multicast, 3702))
                    if (types.isEmpty()) {
                        // A selected-camera unicast probe can work when multicast replies are blocked.
                        socket.send(DatagramPacket(bytes, bytes.size, selectedCamera, 3702))
                    }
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

        val reply = requestServices(network, URL(deviceUrl), 3000)
            ?: return "SERVICE_PROBE_UNAVAILABLE"
        return when (reply.first) {
                HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN ->
                    "AUTH_REQUIRED"
                HttpURLConnection.HTTP_OK -> {
                    OnvifProbeXml.classifyServices(reply.second)
                }
                else -> "SERVICE_PROBE_UNAVAILABLE"
            }
    }

    private fun requestServices(network: Network, url: URL, timeoutMs: Int): Pair<Int, ByteArray>? {
        if (!NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(url.host)) {
            return -4 to ByteArray(0)
        }
        val connection = try {
            (network.openConnection(url, Proxy.NO_PROXY) as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type",
                    "application/soap+xml; charset=utf-8; action=\"$GET_SERVICES_ACTION\"")
            }
        } catch (_: SecurityException) {
            return -3 to ByteArray(0)
        } catch (_: SocketTimeoutException) {
            return -2 to ByteArray(0)
        } catch (_: Exception) {
            return -1 to ByteArray(0)
        }
        return try {
            connection.outputStream.use {
                it.write(GET_SERVICES_BODY.toByteArray(StandardCharsets.UTF_8))
            }
            val status = connection.responseCode
            val bytes = if (status == HttpURLConnection.HTTP_OK) {
                connection.inputStream.use { stream ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (output.size() <= 65_536) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            } else ByteArray(0)
            status to bytes
        } catch (_: SecurityException) {
            -3 to ByteArray(0)
        } catch (_: SocketTimeoutException) {
            -2 to ByteArray(0)
        } catch (_: Exception) {
            -1 to ByteArray(0)
        } finally {
            connection.disconnect()
        }
    }
}
