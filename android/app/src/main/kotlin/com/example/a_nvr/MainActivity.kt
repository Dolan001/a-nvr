package com.example.a_nvr

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import java.util.concurrent.atomic.AtomicBoolean
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private val discovering = AtomicBoolean(false)
    private val probing = AtomicBoolean(false)
    private val endpointProbing = AtomicBoolean(false)
    private val eventServiceProbing = AtomicBoolean(false)
    private var stateChannel: MethodChannel? = null
    private val stateListener: (String) -> Unit = { value ->
        stateChannel?.invokeMethod("phaseZeroStateChanged", value)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        super.onCreate(savedInstanceState)
        PhaseZeroRecordingService.initializeState(this)
    }

    override fun onResume() {
        super.onResume()
        PhaseZeroRecordingService.addStateListener(stateListener)
    }

    override fun onPause() {
        PhaseZeroRecordingService.removeStateListener(stateListener)
        super.onPause()
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "a_nvr/phase0")
        stateChannel = channel
        channel.setMethodCallHandler { call, result ->
                when (call.method) {
                    "getPhaseZeroEnvironment" -> result.success(mapOf(
                        "androidApi" to Build.VERSION.SDK_INT,
                        "ffmpegLoaded" to loadFfmpegLibraries(),
                    ))
                    "getPhaseZeroState" -> result.success(PhaseZeroRecordingService.reconciledState())
                    "probeLocalRtspPorts" -> {
                        val host = (call.arguments as? Map<*, *>)?.get("host") as? String ?: ""
                        if (!validHost(host)) {
                            result.error("INVALID_INPUT", "Enter a private LAN IPv4 address.", null)
                            return@setMethodCallHandler
                        }
                        if (!endpointProbing.compareAndSet(false, true)) {
                            result.error("BUSY", "A local endpoint check is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                LocalRtspPortProbe.check(applicationContext, host)
                            } catch (_: Exception) {
                                "PROBE_FAILED"
                            }
                            runOnUiThread {
                                endpointProbing.set(false)
                                result.success(outcome)
                            }
                        }, "a-nvr-local-port-probe").start()
                    }
                    "probeOnvifEventService" -> {
                        val host = (call.arguments as? Map<*, *>)?.get("host") as? String ?: ""
                        if (!validHost(host)) {
                            result.error("INVALID_INPUT", "Enter a private LAN IPv4 address.", null)
                            return@setMethodCallHandler
                        }
                        if (!eventServiceProbing.compareAndSet(false, true)) {
                            result.error("BUSY", "An event service check is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                OnvifEventServiceProbe.check(applicationContext, host)
                            } catch (_: Exception) {
                                "PROBE_FAILED"
                            }
                            runOnUiThread {
                                eventServiceProbing.set(false)
                                result.success(outcome)
                            }
                        }, "a-nvr-onvif-event-service-probe").start()
                    }
                    "probeStandardOnvifPath" -> {
                        val host = (call.arguments as? Map<*, *>)?.get("host") as? String ?: ""
                        if (!validHost(host)) {
                            result.error("INVALID_INPUT", "Enter a private LAN IPv4 address.", null)
                            return@setMethodCallHandler
                        }
                        if (!eventServiceProbing.compareAndSet(false, true)) {
                            result.error("BUSY", "An event service check is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                OnvifEventServiceProbe.checkStandardPath(applicationContext, host)
                            } catch (_: Exception) {
                                "STANDARD_PATH_UNAVAILABLE"
                            }
                            runOnUiThread {
                                eventServiceProbing.set(false)
                                result.success(outcome)
                            }
                        }, "a-nvr-standard-onvif-probe").start()
                    }
                    "probeExistingPhaseZeroClip" -> {
                        val current = PhaseZeroRecordingService.state.get()
                        if (current in setOf("QUEUED", "CONNECTING", "RUNNING_UNVERIFIED", "STOPPING") ||
                            !probing.compareAndSet(false, true)) {
                            result.error("BUSY", "A test or clip check is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                val newest = PhaseZeroClipFiles.newest(filesDir)
                                if (newest == null) "NO_PENDING_CLIP" else
                                    if (PhaseZeroClipProbe.check(newest))
                                        "CONTAINER_METADATA_OK" else "CONTAINER_PROBE_FAILED"
                            } catch (_: Exception) {
                                "CONTAINER_PROBE_FAILED"
                            }
                            runOnUiThread {
                                probing.set(false)
                                result.success(outcome)
                            }
                        }, "a-nvr-private-clip-probe").start()
                    }
                    "decodeNewestPhaseZeroClip" -> {
                        val current = PhaseZeroRecordingService.state.get()
                        if (current in setOf("QUEUED", "CONNECTING", "RUNNING_UNVERIFIED", "STOPPING") ||
                            !probing.compareAndSet(false, true)) {
                            result.error("BUSY", "A test or clip check is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                val newest = PhaseZeroClipFiles.newest(filesDir)
                                if (newest == null) "NO_PENDING_CLIP" else
                                    PhaseZeroClipDecoder.check(newest)
                            } catch (_: Exception) {
                                "DECODE_FAILED"
                            }
                            runOnUiThread {
                                probing.set(false)
                                result.success(outcome)
                            }
                        }, "a-nvr-private-clip-decoder").start()
                    }
                    "playNewestPhaseZeroClip" -> {
                        val current = PhaseZeroRecordingService.state.get()
                        if (current in setOf("QUEUED", "CONNECTING", "RUNNING_UNVERIFIED", "STOPPING")) {
                            result.error("BUSY", "Finish the test before playback.", null)
                        } else if (PhaseZeroClipFiles.playable(this, PhaseZeroRecordingService.reconciledState()) == null) {
                            result.error("NO_PENDING_CLIP", "No metadata-verified private test clip found.", null)
                        } else {
                            startActivity(Intent(this, PhaseZeroPlaybackActivity::class.java))
                            result.success("OPENED")
                        }
                    }
                    "startPhaseZeroLive" -> {
                        val args = call.arguments as? Map<*, *>
                        val host = args?.get("host") as? String ?: ""
                        val port = args?.get("port") as? Int ?: 0
                        val path = args?.get("path") as? String ?: ""
                        val username = args?.get("username") as? String ?: ""
                        val password = args?.get("password") as? String ?: ""
                        val routeMode = args?.get("routeMode") as? String ?: "WIFI_LAN"
                        val concurrentTest = args?.get("concurrentTest") == true
                        if (!validHost(host) || port !in 1..65535 || !path.startsWith("/") ||
                            path.length > 256 || path.contains("://") || path.any { it.isWhitespace() } ||
                            username.length > 64 || password.length > 128) {
                            result.error("INVALID_INPUT", "Enter a private camera address, RTSP port and path.", null)
                            return@setMethodCallHandler
                        }
                        if (routeMode != "WIFI_LAN") {
                            result.error("ROUTE_UNSUPPORTED", "This live test uses the existing Wi-Fi LAN.", null)
                            return@setMethodCallHandler
                        }
                        val recorderState = PhaseZeroRecordingService.reconciledState()
                        if (concurrentTest && recorderState != "RUNNING_UNVERIFIED") {
                            result.error("RECORDING_REQUIRED", "Start a bounded recording test first.", null)
                            return@setMethodCallHandler
                        }
                        if (!concurrentTest && PhaseZeroStatePolicy.isTransient(recorderState)) {
                            result.error("RECORDER_ACTIVE", "Finish the current recording test first.", null)
                            return@setMethodCallHandler
                        }
                        val request = PhaseZeroLiveActivity.Request(
                            host, port, path, username, password, concurrentTest)
                        if (!PhaseZeroLiveActivity.pending.compareAndSet(null, request)) {
                            result.error("BUSY", "A live test is already opening.", null)
                            return@setMethodCallHandler
                        }
                        try {
                            startActivity(Intent(this, PhaseZeroLiveActivity::class.java))
                            result.success("OPENED")
                        } catch (_: RuntimeException) {
                            PhaseZeroLiveActivity.pending.set(null)
                            result.error("LIVE_UNAVAILABLE", "The live test could not open.", null)
                        }
                    }
                    "discoverImouCandidates" -> {
                        if (!discovering.compareAndSet(false, true)) {
                            result.error("BUSY", "Discovery already running.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val candidates = try {
                                val onvif = OnvifDiscovery.findCandidates(applicationContext)
                                    .map { Triple(it, 554, "ONVIF_REPLY") }
                                val nsd = NsdRtspDiscovery.findCandidates(applicationContext)
                                    .map { Triple(it.address, it.port, "RTSP_SERVICE") }
                                val tcp = LanRtspDiscovery.findCandidates(applicationContext)
                                    .map { Triple(it.address, it.port, "TCP_PORT") }
                                (onvif + nsd + tcp)
                                    .distinctBy { it.first to it.second }
                                    .take(16)
                            } catch (error: OnvifDiscovery.DiscoveryException) {
                                runOnUiThread {
                                    discovering.set(false)
                                    result.error(error.code, "Camera discovery could not complete.", null)
                                }
                                return@Thread
                            } catch (_: Exception) {
                                runOnUiThread {
                                    discovering.set(false)
                                    result.error("DISCOVERY_FAILED", "Camera discovery could not complete.", null)
                                }
                                return@Thread
                            }
                            runOnUiThread {
                                discovering.set(false)
                                result.success(candidates.map { mapOf(
                                    "host" to it.first,
                                    "port" to it.second,
                                    "source" to it.third,
                                ) })
                            }
                        }, "a-nvr-onvif-probe").start()
                    }
                    "startPhaseZero" -> {
                        val args = call.arguments as? Map<*, *>
                        val host = args?.get("host") as? String ?: ""
                        val port = args?.get("port") as? Int ?: 0
                        val path = args?.get("path") as? String ?: ""
                        val username = args?.get("username") as? String ?: ""
                        val password = args?.get("password") as? String ?: ""
                        val routeMode = args?.get("routeMode") as? String ?: "WIFI_LAN"
                        val durationSeconds = args?.get("durationSeconds") as? Int ?: 30
                        if (!validHost(host) || port !in 1..65535 || !path.startsWith("/") ||
                            path.length > 256 || path.contains("://") || path.any { it.isWhitespace() } ||
                            username.length > 64 || password.length > 128 ||
                            !PhaseZeroRoutePolicy.allowsCapture(routeMode) ||
                            durationSeconds !in setOf(30, 300, 1800, 3600)) {
                            result.error("INVALID_INPUT", "Enter a private LAN IPv4 address, port and RTSP path.", null)
                            return@setMethodCallHandler
                        }
                        if (Build.VERSION.SDK_INT >= 33 &&
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            result.error("PERMISSION_DENIED", "Notification permission is required before capture.", null)
                            return@setMethodCallHandler
                        }
                        val current = PhaseZeroRecordingService.state.get()
                        if (current in setOf("QUEUED", "CONNECTING", "RUNNING_UNVERIFIED", "STOPPING")) {
                            result.error("BUSY", "A capture test is already active.", null)
                            return@setMethodCallHandler
                        }
                        val request = PhaseZeroRecordingService.Request(
                            host, port, path, username, password, routeMode, durationSeconds)
                        if (!PhaseZeroRecordingService.pending.compareAndSet(null, request)) {
                            result.error("BUSY", "A capture test is already queued.", null)
                            return@setMethodCallHandler
                        }
                        try {
                            PhaseZeroRecordingService.publishState("QUEUED")
                            startForegroundService(Intent(this, PhaseZeroRecordingService::class.java)
                                .setAction(PhaseZeroRecordingService.START))
                            result.success("QUEUED")
                        } catch (_: RuntimeException) {
                            PhaseZeroRecordingService.pending.set(null)
                            PhaseZeroRecordingService.publishState("FGS_NOT_ALLOWED")
                            result.error("FGS_NOT_ALLOWED", "Android did not allow the capture service to start.", null)
                        }
                    }
                    "stopPhaseZero" -> {
                        PhaseZeroRecordingService.pending.set(null)
                        startService(Intent(this, PhaseZeroRecordingService::class.java)
                            .setAction(PhaseZeroRecordingService.STOP))
                        result.success("STOPPING")
                    }
                    else -> result.notImplemented()
                }
            }
    }

    private fun validHost(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        if (parts.any { !it.matches(Regex("(0|[1-9][0-9]{0,2})")) }) return false
        val bytes = parts.map { it.toIntOrNull() ?: return false }
        if (bytes.any { it !in 0..255 }) return false
        return bytes[0] == 10 ||
            (bytes[0] == 172 && bytes[1] in 16..31) ||
            (bytes[0] == 192 && bytes[1] == 168) ||
            (bytes[0] == 169 && bytes[1] == 254)
    }

    private fun loadFfmpegLibraries(): Boolean = try {
        System.loadLibrary("avutil")
        System.loadLibrary("avcodec")
        System.loadLibrary("avformat")
        System.loadLibrary("a_nvr_writer")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }
}
