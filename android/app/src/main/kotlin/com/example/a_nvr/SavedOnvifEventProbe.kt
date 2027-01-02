package com.example.a_nvr

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.security.NetworkSecurityPolicy
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID

/** Bounded, read-only authenticated GetServices probe for one saved camera. */
internal object SavedOnvifEventProbe {
    private const val SERVICE_ACTION = "http://www.onvif.org/ver10/device/wsdl/GetServices"
    private const val CAPABILITY_ACTION = "http://www.onvif.org/ver10/device/wsdl/GetCapabilities"
    private const val EVENT_PROPERTIES_ACTION =
        "http://www.onvif.org/ver10/events/wsdl/EventPortType/GetEventPropertiesRequest"
    private const val CREATE_PULL_ACTION =
        "http://www.onvif.org/ver10/events/wsdl/EventPortType/CreatePullPointSubscriptionRequest"
    private const val PULL_ACTION =
        "http://www.onvif.org/ver10/events/wsdl/PullPointSubscription/PullMessagesRequest"
    private const val UNSUBSCRIBE_ACTION =
        "http://docs.oasis-open.org/wsn/bw-2/SubscriptionManager/UnsubscribeRequest"
    private const val PATH = "/onvif/device_service"

    fun check(context: Context, cameraId: String): String {
        val camera = ANvrDatabase.get(context).cameras().find(cameraId)
            ?: return "CAMERA_UNAVAILABLE"
        if (!camera.enabled || camera.archivedUtc != null ||
            !CameraInputPolicy.privateIpv4(camera.host) || camera.credentialRef == null) {
            return "CAMERA_UNAVAILABLE"
        }
        val secret = CameraCredentialStore(context).load(camera.credentialRef)
            ?: return "LOGIN_UNAVAILABLE"
        try {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val network = manager.allNetworks.firstOrNull {
                manager.getNetworkCapabilities(it)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: return "NO_WIFI"
            if (!NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(camera.host)) {
                return "HTTP_DISABLED"
            }
            // Only the selected saved private host and fixed standard ONVIF path are contacted.
            val url = URL("http", camera.host, 80, PATH)
            val password = secret.toString(StandardCharsets.UTF_8)
            val services = query(network, url, camera.username, password,
                SERVICE_ACTION, "<tds:GetServices><tds:IncludeCapability>false</tds:IncludeCapability></tds:GetServices>")
            val serviceCode = classify(services)
            if (serviceCode == "EVENT_SERVICE_ADVERTISED" ||
                serviceCode == "EVENT_SERVICE_NOT_LISTED" ||
                serviceCode == "AUTH_REJECTED" ||
                serviceCode == "AUTH_METHOD_UNAVAILABLE")
                return serviceCode
            // Older Profile S devices may expose Events only through GetCapabilities.
            val capabilities = query(network, url, camera.username, password,
                CAPABILITY_ACTION, "<tds:GetCapabilities><tds:Category>Events</tds:Category></tds:GetCapabilities>")
            val capabilityCode = if (capabilities.code == 200) {
                val code = OnvifProbeXml.classifyEventCapabilities(
                    capabilities.bytes, camera.host)
                if (code == "NOT_ONVIF_REPLY")
                    unexpected(capabilities) else code
            } else classify(capabilities)
            if (capabilityCode == "EVENT_SERVICE_ADVERTISED" ||
                capabilityCode == "EVENT_SERVICE_NOT_LISTED" ||
                capabilityCode == "EVENT_ENDPOINT_UNVERIFIED" ||
                capabilityCode == "AUTH_REJECTED" ||
                capabilityCode == "AUTH_METHOD_UNAVAILABLE") return capabilityCode
            // Some older firmware accepts a SOAP 1.1 envelope and SOAPAction instead.
            val legacy = query(network, url, camera.username, password,
                CAPABILITY_ACTION, "<tds:GetCapabilities><tds:Category>Events</tds:Category></tds:GetCapabilities>",
                soap11 = true)
            return if (legacy.code == 200) {
                val code = OnvifProbeXml.classifyEventCapabilities(legacy.bytes, camera.host)
                if (code == "NOT_ONVIF_REPLY")
                    unexpected(legacy) else code
            } else classify(legacy)
        } finally {
            secret.fill(0)
        }
    }

    /** Read-only event-topic lead. Advertising topics does not verify live events. */
    fun checkTopics(context: Context, cameraId: String): String {
        val camera = ANvrDatabase.get(context).cameras().find(cameraId)
            ?: return "CAMERA_UNAVAILABLE"
        if (!camera.enabled || camera.archivedUtc != null ||
            !CameraInputPolicy.privateIpv4(camera.host) || camera.credentialRef == null)
            return "CAMERA_UNAVAILABLE"
        val secret = CameraCredentialStore(context).load(camera.credentialRef)
            ?: return "LOGIN_UNAVAILABLE"
        try {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val network = manager.allNetworks.firstOrNull {
                manager.getNetworkCapabilities(it)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: return "NO_WIFI"
            if (!NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(camera.host))
                return "HTTP_DISABLED"
            val password = secret.toString(StandardCharsets.UTF_8)
            val deviceUrl = URL("http", camera.host, 80, PATH)
            val services = query(network, deviceUrl, camera.username, password,
                SERVICE_ACTION,
                "<tds:GetServices><tds:IncludeCapability>false</tds:IncludeCapability></tds:GetServices>")
            if (services.code != 200) return classify(services)
            val eventAddress = OnvifProbeXml.eventServiceUrl(services.bytes, camera.host)
                ?: return "EVENT_ENDPOINT_UNVERIFIED"
            val eventUrl = URL(eventAddress)
            val reply = query(network, eventUrl, camera.username, password,
                EVENT_PROPERTIES_ACTION,
                "<tev:GetEventProperties xmlns:tev=\"http://www.onvif.org/ver10/events/wsdl\"/>")
            return if (reply.code == 200)
                OnvifProbeXml.classifyEventProperties(reply.bytes) else classify(reply)
        } finally {
            secret.fill(0)
        }
    }

    /** One short-lived PullPoint diagnostic, never an armed event recorder. */
    fun checkLiveEvents(context: Context, cameraId: String,
        onReady: (() -> Unit)? = null): String {
        val camera = ANvrDatabase.get(context).cameras().find(cameraId)
            ?: return "CAMERA_UNAVAILABLE"
        if (!camera.enabled || camera.archivedUtc != null ||
            !CameraInputPolicy.privateIpv4(camera.host) || camera.credentialRef == null)
            return "CAMERA_UNAVAILABLE"
        val secret = CameraCredentialStore(context).load(camera.credentialRef)
            ?: return "LOGIN_UNAVAILABLE"
        try {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val network = manager.allNetworks.firstOrNull {
                manager.getNetworkCapabilities(it)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: return "NO_WIFI"
            if (!NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(camera.host))
                return "HTTP_DISABLED"
            val password = secret.toString(StandardCharsets.UTF_8)
            val deviceUrl = URL("http", camera.host, 80, PATH)
            val services = query(network, deviceUrl, camera.username, password,
                SERVICE_ACTION,
                "<tds:GetServices><tds:IncludeCapability>false</tds:IncludeCapability></tds:GetServices>")
            if (services.code != 200) return classify(services)
            val eventAddress = OnvifProbeXml.eventServiceUrl(services.bytes, camera.host)
                ?: return "EVENT_ENDPOINT_UNVERIFIED"
            val eventUrl = URL(eventAddress)
            val created = query(network, eventUrl, camera.username, password,
                CREATE_PULL_ACTION,
                "<tev:CreatePullPointSubscription xmlns:tev=\"http://www.onvif.org/ver10/events/wsdl\"/>")
            if (created.code != 200) return classify(created)
            val subscriptionAddress = OnvifProbeXml.pullPointUrl(created.bytes, camera.host)
                ?: return "PULL_ENDPOINT_UNVERIFIED"
            val subscriptionUrl = URL(subscriptionAddress)
            var outcome = "PULL_IDLE_OK"
            try {
                onReady?.invoke()
                val deadline = SystemClock.elapsedRealtime() + 30_000L
                var pulls = 0
                while (SystemClock.elapsedRealtime() < deadline && pulls < 32 &&
                    !Thread.currentThread().isInterrupted) {
                    pulls++
                    val pulled = query(network, subscriptionUrl, camera.username, password,
                        PULL_ACTION,
                        "<tev:PullMessages xmlns:tev=\"http://www.onvif.org/ver10/events/wsdl\"><tev:Timeout>PT8S</tev:Timeout><tev:MessageLimit>8</tev:MessageLimit></tev:PullMessages>",
                        readTimeoutMs = 11_000)
                    if (pulled.code != 200) return classify(pulled)
                    val transitions = OnvifProbeXml.motionTransitions(pulled.bytes)
                        ?: return "PULL_INVALID"
                    if (transitions.any { it.edge == "START" }) return "MOTION_START"
                    if (transitions.any { it.edge == "END" }) outcome = "MOTION_END"
                    val code = OnvifProbeXml.classifyPulledEvents(pulled.bytes)
                    if (code == "PULL_INVALID")
                        return "PULL_${OnvifProbeXml.classifyUnexpectedReply(pulled.bytes)}"
                    if (code !in setOf("PULL_IDLE_OK", "MOTION_START", "MOTION_END") &&
                        outcome != "MOTION_END") outcome = code
                    val pause = (deadline - SystemClock.elapsedRealtime()).coerceIn(0L, 1000L)
                    if (pause > 0) try { Thread.sleep(pause) }
                        catch (_: InterruptedException) { return "CANCELLED" }
                }
                return outcome
            } finally {
                // Subscription lifetime is bounded even if the camera ignores Unsubscribe.
                try {
                    query(network, subscriptionUrl, camera.username, password,
                        UNSUBSCRIBE_ACTION,
                        "<wsnt:Unsubscribe xmlns:wsnt=\"http://docs.oasis-open.org/wsn/b-2\"/>")
                } catch (_: Exception) { }
            }
        } finally {
            secret.fill(0)
        }
    }

    private data class Reply(val code: Int, val bytes: ByteArray = ByteArray(0),
        val challenge: String? = null, val mime: String = "UNKNOWN")

    private fun query(network: android.net.Network, url: URL, username: String,
        password: String, action: String, operation: String, soap11: Boolean = false,
        readTimeoutMs: Int = 2500): Reply {
        val body = soap(username, password, operation, soap11, action, url)
        val first = post(network, url, body, action, null, soap11, readTimeoutMs)
        if (first.code != 401) return first
        val authorization = digestAuthorization(first.challenge, username,
            password, url.file) ?: return Reply(-5)
        return post(network, url, body, action, authorization, soap11, readTimeoutMs)
    }

    private fun post(network: android.net.Network, url: URL, body: ByteArray, action: String,
        authorization: String?, soap11: Boolean, readTimeoutMs: Int): Reply {
        val connection = try {
            (network.openConnection(url, Proxy.NO_PROXY) as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 2500
                readTimeout = readTimeoutMs
                doOutput = true
                setRequestProperty("Accept-Encoding", "identity")
                if (soap11) {
                    setRequestProperty("Content-Type", "text/xml; charset=utf-8")
                    setRequestProperty("SOAPAction", "\"$action\"")
                } else setRequestProperty("Content-Type",
                    "application/soap+xml; charset=utf-8; action=\"$action\"")
                if (authorization != null) setRequestProperty("Authorization", authorization)
            }
        } catch (_: SecurityException) { return Reply(-3) }
          catch (_: Exception) { return Reply(-1) }
        return try {
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val bytes = if (status == 200) connection.inputStream.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (output.size() <= 65_536) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            } else ByteArray(0)
            val mime = when (connection.contentType?.substringBefore(';')?.trim()?.lowercase()) {
                "text/html" -> "HTML"
                "application/soap+xml" -> "SOAP"
                "text/xml", "application/xml" -> "XML"
                "application/json" -> "JSON"
                null -> "NONE"
                else -> "OTHER"
            }
            Reply(status, bytes, connection.getHeaderField("WWW-Authenticate"), mime)
        } catch (_: SocketTimeoutException) { Reply(-2) }
          catch (_: SecurityException) { Reply(-3) }
          catch (_: Exception) { Reply(-1) }
          finally { connection.disconnect() }
    }

    private fun classify(reply: Reply): String = when (reply.code) {
        -3 -> "PERMISSION_DENIED"
        -5 -> "AUTH_METHOD_UNAVAILABLE"
        -2 -> "TIMEOUT"
        -1 -> "TRANSPORT_FAILED"
        401, 403 -> "AUTH_REJECTED"
        404 -> "STANDARD_PATH_NOT_FOUND"
        in 300..399 -> "REDIRECT_BLOCKED"
        200 -> when (OnvifProbeXml.classifyServices(reply.bytes)) {
            "EVENT_SERVICE_ADVERTISED" -> "EVENT_SERVICE_ADVERTISED"
            "EVENT_SERVICE_NOT_LISTED" -> "EVENT_SERVICE_NOT_LISTED"
            else -> unexpected(reply)
        }
        else -> "SERVICE_UNAVAILABLE"
    }

    private fun unexpected(reply: Reply): String {
        val category = OnvifProbeXml.classifyUnexpectedReply(reply.bytes)
        return if (category == "NON_XML_REPLY" || category == "EMPTY_REPLY")
            "${category}_${reply.mime}" else category
    }

    private fun soap(username: String, password: String, operation: String,
        soap11: Boolean, action: String, url: URL): ByteArray {
        val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val created = Instant.now().toString()
        val digest = MessageDigest.getInstance("SHA-1").digest(
            nonce + created.toByteArray(StandardCharsets.UTF_8) +
                password.toByteArray(StandardCharsets.UTF_8))
        val token = """<wsse:Security s:mustUnderstand="1" xmlns:wsse="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd" xmlns:wsu="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-utility-1.0.xsd"><wsse:UsernameToken><wsse:Username>${escape(username)}</wsse:Username><wsse:Password Type="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-username-token-profile-1.0#PasswordDigest">${Base64.getEncoder().encodeToString(digest)}</wsse:Password><wsse:Nonce EncodingType="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-soap-message-security-1.0#Base64Binary">${Base64.getEncoder().encodeToString(nonce)}</wsse:Nonce><wsu:Created>$created</wsu:Created></wsse:UsernameToken></wsse:Security>"""
        val addressing = """<wsa:Action xmlns:wsa="http://www.w3.org/2005/08/addressing" s:mustUnderstand="1">${escape(action)}</wsa:Action><wsa:To xmlns:wsa="http://www.w3.org/2005/08/addressing" s:mustUnderstand="1">${escape(url.toExternalForm())}</wsa:To><wsa:MessageID xmlns:wsa="http://www.w3.org/2005/08/addressing">urn:uuid:${UUID.randomUUID()}</wsa:MessageID>"""
        val envelopeNamespace = if (soap11) "http://schemas.xmlsoap.org/soap/envelope/"
            else "http://www.w3.org/2003/05/soap-envelope"
        return """<s:Envelope xmlns:s="$envelopeNamespace" xmlns:tds="http://www.onvif.org/ver10/device/wsdl"><s:Header>$addressing$token</s:Header><s:Body>$operation</s:Body></s:Envelope>"""
            .toByteArray(StandardCharsets.UTF_8)
    }

    private fun escape(value: String) = value.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

    /** Supports a single bounded RFC Digest auth challenge; no Basic credentials over HTTP. */
    internal fun digestAuthorization(challenge: String?, username: String,
        password: String, uri: String): String? {
        if (challenge == null || challenge.length > 2048 ||
            !challenge.startsWith("Digest ", ignoreCase = true)) return null
        val fields = Regex("([A-Za-z]+)=\"([^\"]*)\"|([A-Za-z]+)=([^,\\s]+)")
            .findAll(challenge.substringAfter(' ')).associate {
                (it.groupValues[1].ifEmpty { it.groupValues[3] }).lowercase() to
                    it.groupValues[2].ifEmpty { it.groupValues[4] }
            }
        val realm = fields["realm"] ?: return null
        val nonce = fields["nonce"] ?: return null
        if (realm.length > 256 || nonce.length > 256 ||
            listOf(realm, nonce, username).any { it.contains('"') || it.contains('\\') }) return null
        val algorithm = fields["algorithm"] ?: "MD5"
        if (algorithm != "MD5" && algorithm != "SHA-256") return null
        val qops = fields["qop"]?.split(',')?.map { it.trim() }
        if (qops != null && "auth" !in qops) return null
        val cnonce = ByteArray(8).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        fun hash(value: String): String = MessageDigest.getInstance(algorithm)
            .digest(value.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val ha1 = hash("$username:$realm:$password")
        val ha2 = hash("POST:$uri")
        val response = if (qops == null) hash("$ha1:$nonce:$ha2")
            else hash("$ha1:$nonce:00000001:$cnonce:auth:$ha2")
        val suffix = if (qops == null) "" else ", qop=auth, nc=00000001, cnonce=\"$cnonce\""
        return "Digest username=\"$username\", realm=\"$realm\", nonce=\"$nonce\", uri=\"$uri\", response=\"$response\", algorithm=$algorithm$suffix"
    }
}
