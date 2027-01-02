package com.example.a_nvr

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.view.WindowManager
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    companion object {
        private val homeLayoutLock = Any()
    }
    private val discovering = AtomicBoolean(false)
    private val probing = AtomicBoolean(false)
    private val endpointProbing = AtomicBoolean(false)
    private val eventServiceProbing = AtomicBoolean(false)
    private val cameraSaving = AtomicBoolean(false)
    private val cameraListing = AtomicBoolean(false)
    private val archivedMediaCleanupPending = AtomicBoolean(false)
    private val continuousStartPending = AtomicBoolean(false)
    private val policySaving = AtomicBoolean(false)
    private var stateChannel: MethodChannel? = null
    private val stateListener: (String) -> Unit = { value ->
        stateChannel?.invokeMethod("phaseZeroStateChanged", value)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        super.onCreate(savedInstanceState)
        PhaseZeroRecordingService.initializeState(this)
        if (archivedMediaCleanupPending.compareAndSet(false, true)) {
            Thread({
                try {
                    ArchivedMediaOperation.resumeInterrupted(
                        ANvrDatabase.get(applicationContext), filesDir)
                } catch (_: Exception) { }
                finally { archivedMediaCleanupPending.set(false) }
            }, "a-nvr-cleanup-resume").start()
        }
    }

    override fun onResume() {
        super.onResume()
        PhaseZeroRecordingService.addStateListener(stateListener)
        HomeLiveTileRegistry.resumeAll()
    }

    override fun onPause() {
        HomeLiveTileRegistry.pauseAll()
        PhaseZeroRecordingService.removeStateListener(stateListener)
        super.onPause()
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        flutterEngine.platformViewsController.registry.registerViewFactory(
            "a_nvr/live_tile", HomeLiveTileFactory())
        flutterEngine.platformViewsController.registry.registerViewFactory(
            "a_nvr/image_thumbnail", SnapshotThumbnailFactory())
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger,
            "local_nvr/methods/v1").setMethodCallHandler { call, result ->
            val capabilities = mapOf<String, Any>(
                "androidApi" to Build.VERSION.SDK_INT,
                "notificationPermission" to if (Build.VERSION.SDK_INT < 33)
                    "NOT_REQUIRED" else if (checkSelfPermission(
                        Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                    "GRANTED" else "DENIED",
                "supportedMethods" to listOf("getCapabilities", "listCameras",
                    "getRecorderState"),
                "videoContainers" to listOf("mkv"),
                "imageFormats" to listOf("jpeg"))
            if (call.method == "getRecorderState") {
                val envelope = call.arguments as? Map<*, *>
                val args = envelope?.get("args") as? Map<*, *>
                val cameraId = args?.get("cameraId") as? String ?: ""
                if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                    val response = BridgeV1Envelope.handle(call.method,
                        call.arguments, capabilities)
                    if (response == null) result.error("INVALID_INPUT",
                        "Use a canonical v1 request envelope.", null)
                    else result.success(response)
                    return@setMethodCallHandler
                }
                Thread({
                    val state = try {
                        RecorderStateSnapshot.read(ANvrDatabase.get(applicationContext),
                            cameraId)
                    } catch (_: Exception) { null }
                    val response = BridgeV1Envelope.handle(call.method, call.arguments,
                        capabilities, null, state)
                    runOnUiThread {
                        if (response == null) result.error("INVALID_INPUT",
                            "Use a canonical v1 request envelope.", null)
                        else result.success(response)
                    }
                }, "a-nvr-v1-recorder-state").start()
            } else if (call.method == "listCameras") {
                Thread({
                    val response = try {
                        val rows = ANvrDatabase.get(applicationContext).cameras().list().map {
                            mapOf<String, Any>("cameraId" to it.id, "name" to it.name,
                                "enabled" to it.enabled,
                                "archived" to (it.archivedUtc != null))
                        }
                        BridgeV1Envelope.handle(call.method, call.arguments,
                            capabilities, rows)
                    } catch (_: Exception) { null }
                    runOnUiThread {
                        if (response == null) result.error("INVALID_INPUT",
                            "Camera list request is unavailable or malformed.", null)
                        else result.success(response)
                    }
                }, "a-nvr-v1-camera-list").start()
            } else {
                val response = BridgeV1Envelope.handle(call.method, call.arguments,
                    capabilities)
                if (response == null) result.error("INVALID_INPUT",
                    "Use a canonical request ID and v1 request envelope.", null)
                else result.success(response)
            }
        }
        val channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "a_nvr/phase0")
        stateChannel = channel
        channel.setMethodCallHandler { call, result ->
                when (call.method) {
                    "getThemeMode" -> {
                        Thread({
                            val saved = try {
                                getSharedPreferences("ui_theme", MODE_PRIVATE)
                                    .getString("mode", "SYSTEM")
                            } catch (_: Exception) { "SYSTEM" }
                            runOnUiThread { result.success(
                                if (saved in setOf("LIGHT", "DARK")) saved else "SYSTEM") }
                        }, "a-nvr-theme-read").start()
                    }
                    "setThemeMode" -> {
                        val mode = (call.arguments as? Map<*, *>)?.get("mode") as? String
                        if (mode !in setOf("SYSTEM", "LIGHT", "DARK")) {
                            result.error("INVALID_INPUT", "Choose an appearance mode.", null)
                        } else {
                            Thread({
                                val saved = try {
                                    getSharedPreferences("ui_theme", MODE_PRIVATE)
                                        .edit().putString("mode", mode).commit()
                                } catch (_: Exception) { false }
                                runOnUiThread {
                                    if (saved) result.success(mode)
                                    else result.error("STORAGE_ERROR",
                                        "Appearance was not saved.", null)
                                }
                            }, "a-nvr-theme-save").start()
                        }
                    }
                    "getHomeLayout" -> {
                        Thread({
                            val saved = try {
                                synchronized(homeLayoutLock) {
                                    val preferences = getSharedPreferences("home_layout", MODE_PRIVATE)
                                    if (!preferences.getBoolean("live_home_v2", false)) {
                                        if (!preferences.edit().putString("layout", "HOME_GRID")
                                                .putBoolean("live_home_v2", true).commit())
                                            throw IllegalStateException("Home layout migration failed")
                                    }
                                    preferences.getString("layout", "HOME_GRID")
                                }
                            } catch (_: Exception) { "HOME_GRID" }
                            runOnUiThread { result.success(
                                if (saved == "HOME_LIST") "HOME_LIST" else "HOME_GRID") }
                        }, "a-nvr-home-layout-read").start()
                    }
                    "setHomeLayout" -> {
                        val layout = (call.arguments as? Map<*, *>)?.get("layout") as? String
                        if (layout !in setOf("HOME_LIST", "HOME_GRID")) {
                            result.error("INVALID_INPUT", "Choose a Home layout.", null)
                        } else {
                            Thread({
                                val saved = try {
                                    synchronized(homeLayoutLock) {
                                        getSharedPreferences("home_layout", MODE_PRIVATE)
                                            .edit().putString("layout", layout)
                                            .putBoolean("live_home_v2", true).commit()
                                    }
                                } catch (_: Exception) { false }
                                runOnUiThread {
                                    if (saved) result.success(layout)
                                    else result.error("STORAGE_ERROR",
                                        "Home layout was not saved.", null)
                                }
                            }, "a-nvr-home-layout-save").start()
                        }
                    }
                    "saveCamera" -> {
                        val args = call.arguments as? Map<*, *>
                        val name = (args?.get("name") as? String)?.trim() ?: ""
                        val host = args?.get("host") as? String ?: ""
                        val port = args?.get("port") as? Int ?: 0
                        val path = args?.get("path") as? String ?: ""
                        val username = args?.get("username") as? String ?: ""
                        val password = args?.get("password") as? String ?: ""
                        if (!CameraInputPolicy.savedCamera(name, host, port, path,
                                username, password)) {
                            result.error("INVALID_INPUT", "Enter a valid local camera setup and device login.", null)
                            return@setMethodCallHandler
                        }
                        if (ContinuousRecordingService.cameraSetupUpdatePending.get() ||
                            PhaseZeroStatePolicy.isTransient(PhaseZeroRecordingService.reconciledState()) ||
                            !cameraSaving.compareAndSet(false, true)) {
                            result.error("BUSY", "Finish the active camera operation first.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val cameraId = UUID.randomUUID().toString()
                            val secret = password.toByteArray(Charsets.UTF_8)
                            val credentials = CameraCredentialStore(applicationContext)
                            val outcome = try {
                                synchronized(ContinuousRecordingService.cameraSetupLock) {
                                    if (!credentials.stage(cameraId, null, cameraId, secret)) {
                                        throw IllegalStateException("Credential commit failed")
                                    }
                                    val now = System.currentTimeMillis()
                                    ANvrDatabase.get(applicationContext).cameras().insert(CameraEntity(
                                        cameraId, name, host, port, path, username, cameraId,
                                        "MAIN", false, now, now, true))
                                    credentials.finish(cameraId, cameraId)
                                }
                                cameraId
                            } catch (_: Exception) {
                                try {
                                    synchronized(ContinuousRecordingService.cameraSetupLock) {
                                        val currentRef = ANvrDatabase.get(applicationContext)
                                            .cameras().find(cameraId)?.credentialRef
                                        credentials.finish(cameraId, currentRef)
                                    }
                                } catch (_: Exception) { }
                                null
                            } finally {
                                secret.fill(0)
                            }
                            runOnUiThread {
                                cameraSaving.set(false)
                                if (outcome == null) result.error("STORAGE_ERROR",
                                    "Camera setup could not be saved securely.", null)
                                else result.success(mapOf("cameraId" to outcome, "name" to name))
                            }
                        }, "a-nvr-camera-save").start()
                    }
                    "listSavedCameras" -> {
                        if (!cameraListing.compareAndSet(false, true)) {
                            result.error("BUSY", "Camera list is already loading.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val cameras = try {
                                synchronized(ContinuousRecordingService.cameraSetupLock) {
                                    val database = ANvrDatabase.get(applicationContext)
                                    val rows = database.cameras().list()
                                    if (!cameraSaving.get() &&
                                        !ContinuousRecordingService.cameraSetupUpdatePending.get() &&
                                        !CameraCredentialStore(applicationContext).reconcilePending(
                                            rows.associate { it.id to it.credentialRef })) {
                                        throw IllegalStateException("Credential reconciliation failed")
                                    }
                                    CameraArchiveCoordinator.reconcileArchived(database,
                                        CameraCredentialStore(applicationContext))
                                    database.cameras().list().map {
                                        val policy = database.recorder().policy(it.id)
                                        mapOf("cameraId" to it.id, "name" to it.name,
                                            "enabled" to it.enabled,
                                            "archived" to (it.archivedUtc != null),
                                            "archiveCleanupPending" to
                                                (it.archivedUtc != null &&
                                                    (it.credentialRef != null ||
                                                        it.host.isNotEmpty() ||
                                                        it.port != 0 ||
                                                        it.path.isNotEmpty() ||
                                                        it.username.isNotEmpty())),
                                            "mode" to (policy?.mode ?: "CONTINUOUS"),
                                            "videoEnabled" to (policy?.videoEnabled ?: true),
                                            "imageEnabled" to (policy?.imageEnabled ?: false),
                                            "snapshotIntervalSeconds" to
                                                policy?.snapshotIntervalSeconds)
                                    }
                                }
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                cameraListing.set(false)
                                if (cameras == null) result.error("STORAGE_ERROR",
                                    "Saved cameras could not be loaded.", null)
                                else result.success(cameras)
                            }
                        }, "a-nvr-camera-list").start()
                    }
                    "archiveSavedCamera" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            args?.get("confirmed") != true) {
                            result.error("INVALID_INPUT", "Confirm camera removal.", null)
                            return@setMethodCallHandler
                        }
                        if (!ContinuousRecordingService.cameraSetupUpdatePending
                                .compareAndSet(false, true)) {
                            result.error("BUSY", "A camera setup change is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                synchronized(ContinuousRecordingService.cameraSetupLock) {
                                    if (ContinuousRecordingService.activeCameraId.get() != null ||
                                        ContinuousRecordingService.activeSnapshotId.get() != null ||
                                        SnapshotCaptureService.activeImageId.get() != null ||
                                        PhaseZeroStatePolicy.isTransient(
                                            PhaseZeroRecordingService.reconciledState())) "BUSY"
                                    else CameraArchiveCoordinator.archive(
                                        ANvrDatabase.get(applicationContext),
                                        CameraCredentialStore(applicationContext), cameraId,
                                        System.currentTimeMillis())
                                }
                            } catch (_: Exception) { "STORAGE_ERROR" }
                            runOnUiThread {
                                ContinuousRecordingService.cameraSetupUpdatePending.set(false)
                                if (outcome in setOf("ARCHIVED", "CREDENTIAL_CLEANUP_PENDING")) {
                                    HomeLiveTileRegistry.pauseCamera(cameraId)
                                    result.success(outcome)
                                } else result.error(outcome,
                                    "Camera removal could not finish.", null)
                            }
                        }, "a-nvr-camera-archive").start()
                    }
                    "deleteArchivedCameraEligibleMedia" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            args?.get("confirmed") != true) {
                            result.error("INVALID_INPUT", "Confirm archived media cleanup.", null)
                            return@setMethodCallHandler
                        }
                        if (!archivedMediaCleanupPending.compareAndSet(false, true)) {
                            result.error("BUSY", "Archived media cleanup is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val database = try { ANvrDatabase.get(applicationContext) }
                                catch (_: Exception) { null }
                            val operationId = try {
                                database?.let { ArchivedMediaOperation.begin(it, cameraId) }
                            } catch (_: Exception) { null }
                            if (operationId == null || database == null) {
                                runOnUiThread {
                                    archivedMediaCleanupPending.set(false)
                                    result.error("DELETE_BLOCKED",
                                        "Archived media cleanup could not start.", null)
                                }
                                return@Thread
                            }
                            runOnUiThread { result.success(mapOf("operationId" to operationId)) }
                            try {
                                ArchivedMediaOperation.run(database, filesDir, cameraId,
                                    operationId)
                            } catch (_: Exception) {
                                try { ArchivedMediaOperation.recordFailure(database,
                                    cameraId, operationId) } catch (_: Exception) { }
                            }
                            finally {
                                archivedMediaCleanupPending.set(false)
                            }
                        }, "a-nvr-archived-media-cleanup").start()
                    }
                    "getArchivedMediaCleanupStatus" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val operationId = args?.get("operationId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(operationId)) {
                            result.error("INVALID_INPUT", "Select one cleanup operation.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val row = try {
                                ANvrDatabase.get(applicationContext).mediaCleanup()
                                    .find(cameraId, operationId)
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (row == null) result.error("NOT_FOUND",
                                    "Cleanup operation is unavailable.", null)
                                else result.success(mapOf(
                                    "operationId" to row.id,
                                    "state" to row.state,
                                    "deletedVideo" to row.deletedVideo,
                                    "deletedImages" to row.deletedImages,
                                    "remainingVideo" to row.remainingVideo,
                                    "remainingImages" to row.remainingImages,
                                    "remainingFiles" to row.remainingFiles,
                                    "unknownFiles" to row.unknownFiles,
                                    "inventoryTruncated" to row.inventoryTruncated,
                                    "lastErrorCode" to row.lastErrorCode))
                            }
                        }, "a-nvr-cleanup-status").start()
                    }
                    "updateSavedCamera" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val name = (args?.get("name") as? String)?.trim() ?: ""
                        val enabled = args?.get("enabled") as? Boolean
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraInputPolicy.validName(name) || enabled == null) {
                            result.error("INVALID_INPUT", "Enter a valid camera name.", null)
                            return@setMethodCallHandler
                        }
                        if (!ContinuousRecordingService.cameraSetupUpdatePending
                                .compareAndSet(false, true)) {
                            result.error("BUSY", "A camera setup change is active.", null)
                            return@setMethodCallHandler
                        }
                        if (ContinuousRecordingService.activeCameraId.get() != null ||
                            PhaseZeroStatePolicy.isTransient(
                                PhaseZeroRecordingService.reconciledState())) {
                            ContinuousRecordingService.cameraSetupUpdatePending.set(false)
                            result.error("BUSY", "Stop the camera test or recorder first.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val updated = try {
                                synchronized(ContinuousRecordingService.cameraSetupLock) {
                                    if (ContinuousRecordingService.activeCameraId.get() != null)
                                        false
                                    else ANvrDatabase.get(applicationContext).cameras()
                                        .updateNameAndEnabled(cameraId, name, enabled,
                                            System.currentTimeMillis()) == 1
                                }
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                ContinuousRecordingService.cameraSetupUpdatePending.set(false)
                                if (updated) result.success("UPDATED")
                                else result.error("NOT_FOUND", "Camera setup is unavailable.", null)
                            }
                        }, "a-nvr-camera-metadata-update").start()
                    }
                    "getSavedCameraConnection" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId")
                            as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val connection = try {
                                ANvrDatabase.get(applicationContext).cameras().find(cameraId)
                                    ?.takeIf { it.archivedUtc == null }
                                    ?.let { camera -> mapOf(
                                        "host" to camera.host,
                                        "port" to camera.port,
                                        "path" to camera.path,
                                        "username" to camera.username) }
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (connection == null) result.error("NOT_FOUND",
                                    "Camera setup is unavailable.", null)
                                else result.success(connection)
                            }
                        }, "a-nvr-camera-connection-read").start()
                    }
                    "getSavedCameraCapability" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId")
                            as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val capability = try {
                                val database = ANvrDatabase.get(applicationContext)
                                val camera = database.cameras().find(cameraId)
                                val observed = database.cameras().capability(cameraId)
                                if (camera == null) null else if (observed == null ||
                                    observed.connectionUpdatedUtc != camera.updatedUtc)
                                    mapOf("status" to "UNKNOWN")
                                else mapOf("status" to "VERIFIED_FIRST_FRAME",
                                    "videoCodec" to observed.videoCodec,
                                    "width" to observed.width,
                                    "height" to observed.height,
                                    "estimatedBitrate" to observed.estimatedBitrate,
                                    "checkedUtc" to observed.checkedUtc)
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (capability == null) result.error("NOT_FOUND",
                                    "Camera capability is unavailable.", null)
                                else result.success(capability)
                            }
                        }, "a-nvr-camera-capability-read").start()
                    }
                    "updateSavedCameraConnection" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val host = args?.get("host") as? String ?: ""
                        val port = (args?.get("port") as? Number)?.toInt() ?: 0
                        val path = args?.get("path") as? String ?: ""
                        val username = args?.get("username") as? String ?: ""
                        val password = args?.get("password") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraInputPolicy.savedCamera("Saved camera", host, port, path,
                                username, if (password.isEmpty()) "existing" else password)) {
                            result.error("INVALID_INPUT", "Enter a valid local camera connection.", null)
                            return@setMethodCallHandler
                        }
                        if (!ContinuousRecordingService.cameraSetupUpdatePending
                                .compareAndSet(false, true)) {
                            result.error("BUSY", "A camera setup change is active.", null)
                            return@setMethodCallHandler
                        }
                        if (cameraSaving.get() ||
                            ContinuousRecordingService.activeCameraId.get() != null ||
                            PhaseZeroStatePolicy.isTransient(
                                PhaseZeroRecordingService.reconciledState())) {
                            ContinuousRecordingService.cameraSetupUpdatePending.set(false)
                            result.error("BUSY", "Stop recording before editing connection.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val credentials = CameraCredentialStore(applicationContext)
                            val secret = password.toByteArray(Charsets.UTF_8)
                            var updated = false
                            try {
                                synchronized(ContinuousRecordingService.cameraSetupLock) {
                                    val database = ANvrDatabase.get(applicationContext)
                                    val camera = database.cameras().find(cameraId)
                                    val oldRef = camera?.credentialRef
                                    if (camera != null && camera.archivedUtc == null &&
                                        oldRef != null &&
                                        CameraSecretEnvelope.isValidCameraId(oldRef) &&
                                        credentials.finish(cameraId, oldRef)) {
                                        val hasExisting = try {
                                            val existing = credentials.load(oldRef)
                                            val available = existing?.isNotEmpty() == true
                                            existing?.fill(0)
                                            available
                                        } catch (_: Exception) { false }
                                        if (hasExisting || password.isNotEmpty()) {
                                            val newRef = if (password.isEmpty()) oldRef else
                                                UUID.randomUUID().toString()
                                            val staged = password.isEmpty() ||
                                                credentials.stage(cameraId, oldRef, newRef, secret)
                                            if (staged && ContinuousRecordingService.activeCameraId
                                                    .get() == null) {
                                                database.runInTransaction {
                                                    updated = database.cameras().updateConnection(
                                                        cameraId, host, port, path, username,
                                                        newRef, System.currentTimeMillis()) == 1
                                                    if (updated) database.cameras()
                                                        .clearCapability(cameraId)
                                                    if (updated) database.cameras()
                                                        .clearPreview(cameraId)
                                                }
                                            }
                                        }
                                    }
                                    val currentRef = database.cameras().find(cameraId)?.credentialRef
                                    credentials.finish(cameraId, currentRef)
                                }
                            } catch (_: Exception) { }
                            finally {
                                secret.fill(0)
                                try {
                                    synchronized(ContinuousRecordingService.cameraSetupLock) {
                                        val currentRef = ANvrDatabase.get(applicationContext)
                                            .cameras().find(cameraId)?.credentialRef
                                        credentials.finish(cameraId, currentRef)
                                    }
                                } catch (_: Exception) { }
                            }
                            runOnUiThread {
                                ContinuousRecordingService.cameraSetupUpdatePending.set(false)
                                if (updated) result.success("UPDATED")
                                else result.error("CONNECTION_NOT_SAVED",
                                    "Camera connection could not be saved.", null)
                            }
                        }, "a-nvr-camera-connection-update").start()
                    }
                    "getSavedPreviewPath" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId")
                            as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val preview = try {
                                val cameras = ANvrDatabase.get(applicationContext).cameras()
                                val camera = cameras.find(cameraId)
                                if (camera == null || camera.archivedUtc != null) null else {
                                    val saved = cameras.preview(cameraId)
                                    mapOf("saved" to (saved != null),
                                        "state" to if (saved?.connectionUpdatedUtc ==
                                                camera.updatedUtc) saved.state else "UNKNOWN")
                                }
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (preview == null) result.error("NOT_FOUND",
                                    "Preview setup is unavailable.", null)
                                else result.success(preview)
                            }
                        }, "a-nvr-preview-read").start()
                    }
                    "setSavedPreviewPath" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val path = args?.get("path") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraInputPolicy.previewPath(path)) {
                            result.error("INVALID_INPUT", "Enter a separate RTSP path.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val saved = try {
                                synchronized(ContinuousRecordingService.cameraSetupLock) {
                                    val cameras = ANvrDatabase.get(applicationContext).cameras()
                                    val camera = cameras.find(cameraId)
                                    if (camera == null || camera.archivedUtc != null ||
                                        camera.path == path ||
                                        ContinuousRecordingService.activeCameraId.get() != null ||
                                        ContinuousRecordingService.cameraSetupUpdatePending.get())
                                        false
                                    else {
                                        cameras.savePreview(CameraPreviewEntity(cameraId, path,
                                            camera.updatedUtc, "CANDIDATE", null))
                                        true
                                    }
                                }
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (saved) result.success("CANDIDATE_SAVED")
                                else result.error("PREVIEW_NOT_SAVED",
                                    "Stop recording and choose a different preview path.", null)
                            }
                        }, "a-nvr-preview-save").start()
                    }
                    "testSavedConcurrentPreview" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId")
                            as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            ContinuousRecordingService.activeCameraId.get() != cameraId) {
                            result.error("RECORDER_NOT_ACTIVE",
                                "Start this saved camera's recorder first.", null)
                            return@setMethodCallHandler
                        }
                        if (!PhaseZeroLiveActivity.pendingConcurrentCameraId.compareAndSet(null,
                                cameraId)) {
                            result.error("BUSY", "Preview verification is already opening.", null)
                            return@setMethodCallHandler
                        }
                        try {
                            startActivity(Intent(this, PhaseZeroLiveActivity::class.java))
                            result.success("OPENED")
                        } catch (_: RuntimeException) {
                            PhaseZeroLiveActivity.pendingConcurrentCameraId.compareAndSet(
                                cameraId, null)
                            result.error("LIVE_UNAVAILABLE", "Preview test could not open.", null)
                        }
                    }
                    "startSavedCameraLive" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId")
                            as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        if (ContinuousRecordingService.activeCameraId.get() != null ||
                            PhaseZeroStatePolicy.isTransient(
                                PhaseZeroRecordingService.reconciledState())) {
                            result.error("RECORDER_ACTIVE",
                                "Saved live view needs a verified separate stream while recording.", null)
                            return@setMethodCallHandler
                        }
                        if (!PhaseZeroLiveActivity.pendingSavedCameraId.compareAndSet(null,
                                cameraId)) {
                            result.error("BUSY", "Live view is already opening.", null)
                            return@setMethodCallHandler
                        }
                        try {
                            startActivity(Intent(this, PhaseZeroLiveActivity::class.java))
                            result.success("OPENED")
                        } catch (_: RuntimeException) {
                            PhaseZeroLiveActivity.pendingSavedCameraId.compareAndSet(cameraId,
                                null)
                            result.error("LIVE_UNAVAILABLE", "Live view could not open.", null)
                        }
                    }
                    "captureSavedSnapshot" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId")
                            as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        if (Build.VERSION.SDK_INT >= 33 &&
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                            PackageManager.PERMISSION_GRANTED) {
                            result.error("PERMISSION_DENIED",
                                "Notification permission is required for image capture.", null)
                            return@setMethodCallHandler
                        }
                        val activeCamera = ContinuousRecordingService.activeCameraId.get()
                        if ((activeCamera != null && activeCamera != cameraId) ||
                            ContinuousRecordingService.activeSnapshotId.get() != null ||
                            SnapshotCaptureService.activeImageId.get() != null ||
                            PhaseZeroStatePolicy.isTransient(
                                PhaseZeroRecordingService.reconciledState())) {
                            result.error("BUSY",
                                "A camera operation is already active.", null)
                            return@setMethodCallHandler
                        }
                        val imageId = UUID.randomUUID().toString()
                        try {
                            if (activeCamera == cameraId) {
                                startService(Intent(this,
                                    ContinuousRecordingService::class.java)
                                    .setAction(ContinuousRecordingService.SNAPSHOT)
                                    .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId)
                                    .putExtra(ContinuousRecordingService.IMAGE_ID, imageId))
                            } else {
                                startForegroundService(Intent(this,
                                    SnapshotCaptureService::class.java)
                                    .setAction(SnapshotCaptureService.START)
                                    .putExtra(SnapshotCaptureService.CAMERA_ID, cameraId)
                                    .putExtra(SnapshotCaptureService.IMAGE_ID, imageId))
                            }
                            result.success(mapOf("imageId" to imageId,
                                "state" to "QUEUED"))
                        } catch (_: RuntimeException) {
                            result.error("FGS_NOT_ALLOWED",
                                "Android did not allow image capture to start.", null)
                        }
                    }
                    "getSavedSnapshotStatus" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val imageId = args?.get("imageId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(imageId)) {
                            result.error("INVALID_INPUT", "Select one camera image.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val status = try {
                                val row = ANvrDatabase.get(applicationContext).snapshots()
                                    .find(cameraId, imageId)
                                if (row == null) mapOf("state" to if (
                                    SnapshotCaptureService.activeImageId.get() == imageId ||
                                    ContinuousRecordingService.activeSnapshotId.get() == imageId)
                                    "QUEUED" else "UNKNOWN")
                                else mapOf("state" to row.state,
                                    "errorCode" to row.errorCode,
                                    "width" to row.width,
                                    "height" to row.height)
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (status == null) result.error("STORAGE_ERROR",
                                    "Image status is unavailable.", null)
                                else result.success(status)
                            }
                        }, "a-nvr-snapshot-status").start()
                    }
                    "listCameraSnapshots" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val limit = (args?.get("limit") as? Number)?.toInt() ?: 50
                        val beforeUtc = (args?.get("beforeUtc") as? Number)?.toLong()
                        val beforeId = args?.get("beforeId") as? String
                        val fromUtc = (args?.get("fromUtc") as? Number)?.toLong()
                        val toUtc = (args?.get("toUtc") as? Number)?.toLong()
                        val reasonValue = args?.get("captureReason")
                        val reason = reasonValue as? String
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            (reasonValue != null &&
                                reason !in setOf("MANUAL", "INTERVAL", "UNKNOWN")) ||
                            limit !in 1..100 || (beforeUtc == null) != (beforeId == null) ||
                            (beforeId != null && !CameraSecretEnvelope.isValidCameraId(beforeId)) ||
                            (fromUtc == null) != (toUtc == null) ||
                            (fromUtc != null && (fromUtc <= 0 || toUtc!! <= fromUtc ||
                                toUtc - fromUtc > 90_000_000L))) {
                            result.error("INVALID_INPUT", "Select one camera image page.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val rows = try {
                                val dao = ANvrDatabase.get(applicationContext).snapshots()
                                if (!SnapshotRecovery.repairReadyPaths(cameraId, filesDir, dao))
                                    throw IllegalStateException("Image path reconciliation failed")
                                if (!SnapshotRecovery.reconcileDeleting(cameraId, filesDir, dao))
                                    throw IllegalStateException("Image deletion reconciliation failed")
                                (if (fromUtc == null || toUtc == null) {
                                    if (reason == null) dao.readyPage(cameraId,
                                        beforeUtc, beforeId, limit)
                                    else dao.readyPageByReason(cameraId, reason,
                                        beforeUtc, beforeId, limit)
                                } else {
                                    if (reason == null) dao.readyPageFiltered(cameraId,
                                        fromUtc, toUtc, beforeUtc, beforeId, limit)
                                    else dao.readyPageFilteredByReason(cameraId,
                                        fromUtc, toUtc, reason, beforeUtc, beforeId, limit)
                                })
                                    .map { row -> mapOf("imageId" to row.id,
                                        "capturedUtc" to row.capturedUtc,
                                        "byteSize" to row.byteSize,
                                        "width" to row.width, "height" to row.height,
                                        "pinned" to row.pinned,
                                        "captureReason" to row.captureReason) }
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (rows == null) result.error("STORAGE_ERROR",
                                    "Images are unavailable.", null)
                                else result.success(rows)
                            }
                        }, "a-nvr-snapshot-page").start()
                    }
                    "openCameraSnapshot" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val imageId = args?.get("imageId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(imageId)) {
                            result.error("INVALID_INPUT", "Select one camera image.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val ready = try {
                                val dao = ANvrDatabase.get(applicationContext).snapshots()
                                SnapshotRecovery.repairReadyPaths(cameraId, filesDir, dao) &&
                                    dao.find(cameraId, imageId)?.state in setOf("READY", "RECOVERED")
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (!ready) result.error("NOT_FOUND",
                                    "Image is unavailable for this camera.", null)
                                else try {
                                    startActivity(Intent(this, SnapshotViewActivity::class.java)
                                        .putExtra(SnapshotViewActivity.CAMERA_ID, cameraId)
                                        .putExtra(SnapshotViewActivity.IMAGE_ID, imageId))
                                    result.success("OPENED")
                                } catch (_: RuntimeException) {
                                    result.error("IMAGE_UNAVAILABLE", "Image could not open.", null)
                                }
                            }
                        }, "a-nvr-snapshot-open").start()
                    }
                    "setCameraSnapshotPinned" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val imageId = args?.get("imageId") as? String ?: ""
                        val pinned = args?.get("pinned") as? Boolean
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(imageId) || pinned == null) {
                            result.error("INVALID_INPUT", "Select one camera image.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val changed = try {
                                ANvrDatabase.get(applicationContext).snapshots()
                                    .setPinned(cameraId, imageId, pinned) == 1
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (changed) result.success("UPDATED")
                                else result.error("NOT_FOUND",
                                    "Image is unavailable for this camera.", null)
                            }
                        }, "a-nvr-image-pin").start()
                    }
                    "deleteCameraSnapshot" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val imageId = args?.get("imageId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(imageId)) {
                            result.error("INVALID_INPUT", "Select one camera image.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val deleted = try {
                                val dao = ANvrDatabase.get(applicationContext).snapshots()
                                if (!SnapshotRecovery.repairReadyPaths(cameraId, filesDir, dao))
                                    throw IllegalStateException("Image path reconciliation failed")
                                val row = synchronized(MediaLeaseRegistry.LOCK) {
                                    val ready = dao.find(cameraId, imageId)
                                    if (ready == null || ready.pinned ||
                                        ready.state !in setOf("READY", "RECOVERED") ||
                                        MediaLeaseRegistry.leased(imageId) ||
                                        dao.markDeleting(cameraId, imageId) != 1) null
                                    else ready.copy(state = "DELETING")
                                }
                                row != null && SnapshotRecovery.finishDeleting(
                                    cameraId, filesDir, dao, row)
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (deleted) result.success("DELETED")
                                else result.error("DELETE_BLOCKED",
                                    "This image is protected, in use or unavailable.", null)
                            }
                        }, "a-nvr-image-delete").start()
                    }
                    "exportCameraSnapshot" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val imageId = args?.get("imageId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(imageId)) {
                            result.error("INVALID_INPUT", "Select one camera image.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val ready = try {
                                val dao = ANvrDatabase.get(applicationContext).snapshots()
                                SnapshotRecovery.repairReadyPaths(cameraId, filesDir, dao) &&
                                    dao.find(cameraId, imageId)?.state in setOf("READY", "RECOVERED")
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (!ready) result.error("NOT_FOUND",
                                    "Image is unavailable for this camera.", null)
                                else try {
                                    startActivity(Intent(this, SnapshotExportActivity::class.java)
                                        .putExtra(SnapshotExportActivity.CAMERA_ID, cameraId)
                                        .putExtra(SnapshotExportActivity.IMAGE_ID, imageId))
                                    result.success("OPENED")
                                } catch (_: RuntimeException) {
                                    result.error("EXPORT_UNAVAILABLE",
                                        "Document picker could not open.", null)
                                }
                            }
                        }, "a-nvr-image-export").start()
                    }
                    "startSavedCameraTest" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val durationSeconds = args?.get("durationSeconds") as? Int ?: 30
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            durationSeconds !in setOf(30, 300, 1800, 3600)) {
                            result.error("INVALID_INPUT", "Select a saved camera and test length.", null)
                            return@setMethodCallHandler
                        }
                        if (Build.VERSION.SDK_INT >= 33 &&
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            result.error("PERMISSION_DENIED", "Notification permission is required before capture.", null)
                            return@setMethodCallHandler
                        }
                        if (cameraSaving.get() ||
                            ContinuousRecordingService.activeCameraId.get() != null ||
                            PhaseZeroStatePolicy.isTransient(
                                PhaseZeroRecordingService.reconciledState())) {
                            result.error("BUSY", "A camera operation is active.", null)
                            return@setMethodCallHandler
                        }
                        val request = PhaseZeroRecordingService.Request("", 0, "", "", "",
                            "WIFI_LAN", durationSeconds, cameraId)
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
                            result.error("FGS_NOT_ALLOWED",
                                "Android did not allow the capture service to start.", null)
                        }
                    }
                    "startContinuousRecording" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        if (Build.VERSION.SDK_INT >= 33 &&
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            result.error("PERMISSION_DENIED", "Notification permission is required before recording.", null)
                            return@setMethodCallHandler
                        }
                        if (ContinuousRecordingService.activeCameraId.get() != null ||
                            ContinuousRecordingService.cameraSetupUpdatePending.get() ||
                            policySaving.get() ||
                            PhaseZeroStatePolicy.isTransient(PhaseZeroRecordingService.reconciledState())) {
                            result.error("BUSY", "Finish the active camera operation first.", null)
                            return@setMethodCallHandler
                        }
                        if (!continuousStartPending.compareAndSet(false, true)) {
                            result.error("BUSY", "A camera start is already pending.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val allowed = try {
                                val database = ANvrDatabase.get(applicationContext)
                                val camera = database.cameras().find(cameraId)
                                if (camera == null || !camera.enabled) "CAMERA_UNAVAILABLE"
                                else CaptureModePolicy.continuousStartError(
                                    database.recorder().policy(cameraId))
                                    ?: "OK"
                            } catch (_: Exception) { "STORAGE_ERROR" }
                            runOnUiThread {
                                try {
                                    if (allowed != "OK") result.error(allowed,
                                        "Recording is unavailable for this camera policy.", null)
                                    else if (ContinuousRecordingService.activeCameraId.get() != null ||
                                        ContinuousRecordingService.cameraSetupUpdatePending.get())
                                        result.error("BUSY", "A camera operation is active.", null)
                                    else {
                                        startForegroundService(Intent(this,
                                            ContinuousRecordingService::class.java)
                                            .setAction(ContinuousRecordingService.START)
                                            .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId))
                                        result.success("START_ACCEPTED")
                                    }
                                } catch (_: RuntimeException) {
                                    result.error("FGS_NOT_ALLOWED",
                                        "Android did not allow recording to start.", null)
                                } finally { continuousStartPending.set(false) }
                            }
                        }, "a-nvr-continuous-start-check").start()
                    }
                    "stopContinuousRecording" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        if (ContinuousRecordingService.activeCameraId.get() != cameraId) {
                            result.success("NOT_ACTIVE")
                            return@setMethodCallHandler
                        }
                        try {
                            startService(Intent(this, ContinuousRecordingService::class.java)
                                .setAction(ContinuousRecordingService.STOP))
                            result.success("STOP_ACCEPTED")
                        } catch (_: RuntimeException) {
                            result.error("STOP_FAILED", "Android did not accept Stop.", null)
                        }
                    }
                    "getContinuousStatus" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val status = try {
                                val database = ANvrDatabase.get(applicationContext)
                                val dao = database.recorder()
                                val saved = dao.intent(cameraId)
                                val camera = database.cameras().find(cameraId)
                                val preview = database.cameras().preview(cameraId)
                                val concurrentPreviewVerified = camera != null &&
                                    preview?.state == "VERIFIED_CONCURRENT" &&
                                    preview.connectionUpdatedUtc == camera.updatedUtc &&
                                    preview.path != camera.path
                                val running = ContinuousRecordingService.activeCameraId.get() == cameraId
                                val state = if (running && saved == null) "CONNECTING"
                                    else if (!running && saved?.state in setOf("CONNECTING",
                                        "WRITING_UNVERIFIED", "RECONNECT_WAIT", "RECORDING",
                                        "IMAGE_ONLY", "STOPPING"))
                                    "INTERRUPTED" else saved?.state ?: "IDLE"
                                val latestSessionId = dao.latestSession(cameraId)?.id
                                val progress = ContinuousRecordingService
                                    .measuredProgress(cameraId)
                                mapOf("state" to state, "active" to running,
                                    "desired" to (saved?.desired ?: false),
                                    "lastPacketUtc" to progress?.getOrNull(0)
                                        ?.takeIf { it > 0L },
                                    "lastWriteUtc" to progress?.getOrNull(1)
                                        ?.takeIf { it > 0L },
                                    "lastDurableEndUtc" to saved?.lastDurableEndUtc,
                                    "lastErrorCode" to saved?.lastErrorCode,
                                    "concurrentPreviewVerified" to concurrentPreviewVerified,
                                    "skippedImageIntervals" to if (running)
                                        ContinuousRecordingService.skippedImageIntervals.get()
                                        else 0L,
                                    "readySegments" to dao.readyCount(cameraId),
                                    "contiguousRotations" to (latestSessionId?.let {
                                        dao.contiguousBoundaries(cameraId, it) } ?: 0),
                                    "sourceDiscontinuities" to (latestSessionId?.let {
                                        dao.discontinuousBoundaries(cameraId, it) } ?: 0),
                                    "reconnectGaps" to (latestSessionId?.let {
                                        dao.reconnectGapCount(cameraId, it) } ?: 0),
                                    "largestBoundaryDeltaUs" to (latestSessionId?.let {
                                        dao.largestBoundaryDeltaUs(cameraId, it) } ?: 0L))
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (status == null) result.error("STORAGE_ERROR",
                                    "Recording status is unavailable.", null)
                                else result.success(status)
                            }
                        }, "a-nvr-recorder-status").start()
                    }
                    "getRecordingPolicy" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val policy = try {
                                val database = ANvrDatabase.get(applicationContext)
                                if (database.cameras().find(cameraId) == null) null
                                else {
                                    val dao = database.recorder()
                                    val saved = dao.policy(cameraId)
                                    val volume = StatFs(filesDir.absolutePath)
                                    val reserve = RecorderPolicyRules.defaultReserveBytes(
                                        volume.totalBytes)
                                    val quota = RecorderPolicyRules.defaultQuotaBytes(
                                        volume.availableBytes, reserve)
                                    mapOf("segmentSeconds" to (saved?.segmentSeconds ?: 60),
                                        "mode" to (saved?.mode ?: "CONTINUOUS"),
                                        "snapshotIntervalSeconds" to saved?.snapshotIntervalSeconds,
                                        "videoEnabled" to (saved?.videoEnabled ?: true),
                                        "imageEnabled" to (saved?.imageEnabled ?: false),
                                        "quotaBytes" to (saved?.quotaBytes ?: quota),
                                        "retentionDays" to saved?.retentionDays,
                                        "reserveBytes" to (saved?.reserveBytes ?: reserve),
                                        "recommendedReserveBytes" to reserve,
                                        "availableBytes" to volume.availableBytes,
                                        "ownedBytes" to dao.ownedBytes(cameraId),
                                        "configured" to (saved != null))
                                }
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (policy == null) result.error("POLICY_UNAVAILABLE",
                                    "Recording policy is unavailable.", null)
                                else result.success(policy)
                            }
                        }, "a-nvr-recording-policy-read").start()
                    }
                    "setRecordingPolicy" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val seconds = (args?.get("segmentSeconds") as? Number)?.toInt() ?: -1
                        val quotaBytes = (args?.get("quotaBytes") as? Number)?.toLong() ?: -1L
                        val ageValue = args?.get("retentionDays")
                        val retentionDays = if (ageValue == null || ageValue == 0) null
                            else (ageValue as? Number)?.toInt() ?: -1
                        val requestedMode = args?.get("mode") as? String
                        val requestedVideo = args?.get("videoEnabled") as? Boolean
                        val requestedImage = args?.get("imageEnabled") as? Boolean
                        val intervalProvided = args?.containsKey("snapshotIntervalSeconds") == true
                        val intervalValue = args?.get("snapshotIntervalSeconds")
                        val intervalSeconds = when (intervalValue) {
                            null, 0 -> null
                            is Int -> intervalValue
                            is Long -> intervalValue.takeIf { it in 0..300 }?.toInt() ?: -1
                            else -> -1
                        }
                        if (!SnapshotIntervalPolicy.valid(intervalSeconds)) {
                            result.error("INVALID_INPUT", "Choose a supported image interval.", null)
                            return@setMethodCallHandler
                        }
                        if (requestedMode != null && !CaptureModePolicy.canSave(requestedMode)) {
                            if (requestedMode == "CAMERA_EVENT") result.error(
                                "EVENT_RECORDING_UNAVAILABLE",
                                "Camera-event recording is not available yet.", null)
                            else result.error("INVALID_INPUT", "Unknown capture mode.", null)
                            return@setMethodCallHandler
                        }
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            ContinuousRecordingService.activeCameraId.get() != null ||
                            continuousStartPending.get() ||
                            PhaseZeroStatePolicy.isTransient(
                                PhaseZeroRecordingService.reconciledState())) {
                            result.error("BUSY", "Stop recording before changing policy.", null)
                            return@setMethodCallHandler
                        }
                        if (!policySaving.compareAndSet(false, true)) {
                            result.error("BUSY", "A policy change is already active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val saved = try {
                                val database = ANvrDatabase.get(applicationContext)
                                if (database.cameras().find(cameraId) == null) false
                                else {
                                    val prior = database.recorder().policy(cameraId)
                                    val mode = requestedMode ?: prior?.mode ?: "CONTINUOUS"
                                    val selectedInterval = if (intervalProvided) intervalSeconds
                                        else prior?.snapshotIntervalSeconds
                                    val videoEnabled = requestedVideo ?: prior?.videoEnabled ?: true
                                    val imageEnabled = requestedImage ?: prior?.imageEnabled ?: false
                                    val volume = StatFs(filesDir.absolutePath)
                                    val reserve = RecorderPolicyRules.defaultReserveBytes(
                                        volume.totalBytes)
                                    if (!CaptureModePolicy.canSave(mode) ||
                                        !SnapshotIntervalPolicy.valid(selectedInterval) ||
                                        !RecorderPolicyRules.valid(seconds, quotaBytes,
                                            reserve, retentionDays) ||
                                        volume.availableBytes < reserve ||
                                        ContinuousRecordingService.activeCameraId.get() != null)
                                        false
                                    else {
                                        database.recorder().savePolicy(RecorderPolicyEntity(
                                            cameraId, seconds, quotaBytes, reserve, retentionDays,
                                            System.currentTimeMillis(), mode,
                                            selectedInterval, videoEnabled, imageEnabled))
                                        true
                                    }
                                }
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                policySaving.set(false)
                                if (saved) result.success("SAVED")
                                else result.error("POLICY_INVALID",
                                    "Recording policy could not be saved.", null)
                            }
                        }, "a-nvr-recording-policy-write").start()
                    }
                    "playNewestContinuousSegment" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val segmentId = try {
                                ANvrDatabase.get(applicationContext).recorder()
                                    .newestReadySegment(cameraId)?.id
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (segmentId == null) {
                                    result.error("NO_READY_SEGMENT", "No verified segment is available.", null)
                                } else try {
                                    startActivity(Intent(this, ContinuousPlaybackActivity::class.java)
                                        .putExtra(ContinuousPlaybackActivity.CAMERA_ID, cameraId)
                                        .putExtra(ContinuousPlaybackActivity.SEGMENT_ID, segmentId))
                                    result.success("OPENED")
                                } catch (_: RuntimeException) {
                                    result.error("PLAYBACK_FAILED", "Recording playback could not open.", null)
                                }
                            }
                        }, "a-nvr-ready-segment-playback").start()
                    }
                    "listCameraSegments" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val limit = (args?.get("limit") as? Number)?.toInt() ?: 50
                        val beforeStartUtc = (args?.get("beforeStartUtc") as? Number)?.toLong()
                        val beforeId = args?.get("beforeId") as? String
                        val fromUtc = (args?.get("fromUtc") as? Number)?.toLong()
                        val toUtc = (args?.get("toUtc") as? Number)?.toLong()
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            limit !in 1..100 || (beforeStartUtc == null) != (beforeId == null) ||
                            (beforeId != null && !CameraSecretEnvelope.isValidCameraId(beforeId)) ||
                            (fromUtc == null) != (toUtc == null) ||
                            (fromUtc != null && (fromUtc < 0 || toUtc!! <= fromUtc))) {
                            result.error("INVALID_INPUT", "Select one camera and a valid page cursor.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val rows = try {
                                val dao = ANvrDatabase.get(applicationContext).recorder()
                                val page = if (fromUtc == null || toUtc == null)
                                    dao.readySegmentsPage(cameraId, beforeStartUtc, beforeId, limit)
                                else dao.readySegmentsInWindow(cameraId, fromUtc, toUtc,
                                    beforeStartUtc, beforeId, limit)
                                page
                                    .map { row -> mapOf(
                                        "segmentId" to row.id,
                                        "startUtc" to row.startUtc,
                                        "endUtc" to row.endUtc,
                                        "durationMs" to row.durationMs,
                                        "byteSize" to row.byteSize,
                                        "state" to row.state,
                                        "pinned" to row.pinned,
                                        "origin" to row.origin) }
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (rows == null) result.error("STORAGE_ERROR",
                                    "Recordings are unavailable.", null)
                                else result.success(rows)
                            }
                        }, "a-nvr-camera-segment-page").start()
                    }
                    "listCameraGaps" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val limit = (args?.get("limit") as? Number)?.toInt() ?: 50
                        val beforeStartUtc = (args?.get("beforeStartUtc") as? Number)?.toLong()
                        val beforeId = args?.get("beforeId") as? String
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            limit !in 1..100 || (beforeStartUtc == null) != (beforeId == null) ||
                            (beforeId != null && !CameraSecretEnvelope.isValidCameraId(beforeId))) {
                            result.error("INVALID_INPUT", "Select one camera and a valid page cursor.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val rows = try {
                                ANvrDatabase.get(applicationContext).recorder()
                                    .gapsPage(cameraId, beforeStartUtc, beforeId, limit)
                                    .map { row -> mapOf(
                                        "gapId" to row.id,
                                        "startUtc" to row.startUtc,
                                        "endUtc" to row.endUtc,
                                        "reason" to when (row.reason) {
                                            "CONNECTING", "RECONNECT", "SOURCE_DISCONTINUITY",
                                            "PROCESS_INTERRUPTED", "STOPPED_DURING_OUTAGE" ->
                                                row.reason
                                            else -> "OTHER"
                                        },
                                        "certainty" to when (row.certainty) {
                                            "RECEIPT_TIME", "SOURCE_DTS", "UNCERTAIN" ->
                                                row.certainty
                                            else -> "UNCERTAIN"
                                        }) }
                            } catch (_: Exception) { null }
                            runOnUiThread {
                                if (rows == null) result.error("STORAGE_ERROR",
                                    "Coverage gaps are unavailable.", null)
                                else result.success(rows)
                            }
                        }, "a-nvr-camera-gap-page").start()
                    }
                    "setContinuousSegmentPinned" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val segmentId = args?.get("segmentId") as? String ?: ""
                        val pinned = args?.get("pinned") as? Boolean
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(segmentId) || pinned == null) {
                            result.error("INVALID_INPUT", "Select one camera recording.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val updated = try {
                                ANvrDatabase.get(applicationContext).recorder()
                                    .setPinned(cameraId, segmentId, pinned) == 1
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (updated) result.success("UPDATED")
                                else result.error("NOT_FOUND", "Recording is unavailable for this camera.", null)
                            }
                        }, "a-nvr-camera-segment-pin").start()
                    }
                    "deleteContinuousSegment" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val segmentId = args?.get("segmentId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(segmentId)) {
                            result.error("INVALID_INPUT", "Select one camera recording.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val deleted = try {
                                val dao = ANvrDatabase.get(applicationContext).recorder()
                                val row = synchronized(MediaLeaseRegistry.LOCK) {
                                    val ready = dao.segment(cameraId, segmentId)
                                    if (ready == null || ready.pinned ||
                                        ready.state !in setOf("READY", "RECOVERED") ||
                                        MediaLeaseRegistry.leased(segmentId) ||
                                        dao.markDeleting(cameraId, segmentId) != 1) null
                                    else ready.copy(state = "DELETING")
                                }
                                row != null && RetentionCoordinator.finishDeleting(
                                    cameraId, filesDir, dao, row)
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (deleted) result.success("DELETED")
                                else result.error("DELETE_BLOCKED",
                                    "This recording is protected, in use or unavailable.", null)
                            }
                        }, "a-nvr-camera-segment-delete").start()
                    }
                    "exportContinuousSegment" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val segmentId = args?.get("segmentId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(segmentId)) {
                            result.error("INVALID_INPUT", "Select one camera recording.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val ready = try {
                                ANvrDatabase.get(applicationContext).recorder()
                                    .segment(cameraId, segmentId)?.state in
                                    setOf("READY", "RECOVERED")
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (!ready) result.error("NO_READY_SEGMENT",
                                    "Recording is unavailable for this camera.", null)
                                else try {
                                    startActivity(Intent(this, ContinuousExportActivity::class.java)
                                        .putExtra(ContinuousExportActivity.CAMERA_ID, cameraId)
                                        .putExtra(ContinuousExportActivity.SEGMENT_ID, segmentId))
                                    result.success("OPENED")
                                } catch (_: RuntimeException) {
                                    result.error("EXPORT_UNAVAILABLE",
                                        "Document picker could not open.", null)
                                }
                            }
                        }, "a-nvr-camera-segment-export").start()
                    }
                    "playContinuousSegment" -> {
                        val args = call.arguments as? Map<*, *>
                        val cameraId = args?.get("cameraId") as? String ?: ""
                        val segmentId = args?.get("segmentId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId) ||
                            !CameraSecretEnvelope.isValidCameraId(segmentId)) {
                            result.error("INVALID_INPUT", "Select a recording from one camera.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val ready = try {
                                ANvrDatabase.get(applicationContext).recorder()
                                    .segment(cameraId, segmentId)?.state in
                                    setOf("READY", "RECOVERED")
                            } catch (_: Exception) { false }
                            runOnUiThread {
                                if (!ready) result.error("NO_READY_SEGMENT",
                                    "Recording is unavailable for this camera.", null)
                                else try {
                                    startActivity(Intent(this, ContinuousPlaybackActivity::class.java)
                                        .putExtra(ContinuousPlaybackActivity.CAMERA_ID, cameraId)
                                        .putExtra(ContinuousPlaybackActivity.SEGMENT_ID, segmentId))
                                    result.success("OPENED")
                                } catch (_: RuntimeException) {
                                    result.error("PLAYBACK_FAILED",
                                        "Recording playback could not open.", null)
                                }
                            }
                        }, "a-nvr-camera-segment-playback").start()
                    }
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
                    "probeSavedOnvifEvents" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        if (!eventServiceProbing.compareAndSet(false, true)) {
                            result.error("BUSY", "An event service check is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                SavedOnvifEventProbe.check(applicationContext, cameraId)
                            } catch (_: Exception) { "PROBE_FAILED" }
                            runOnUiThread {
                                eventServiceProbing.set(false)
                                result.success(outcome)
                            }
                        }, "a-nvr-saved-onvif-probe").start()
                    }
                    "probeSavedOnvifTopics" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        if (!eventServiceProbing.compareAndSet(false, true)) {
                            result.error("BUSY", "An event service check is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                SavedOnvifEventProbe.checkTopics(applicationContext, cameraId)
                            } catch (_: Exception) { "PROBE_FAILED" }
                            runOnUiThread {
                                eventServiceProbing.set(false)
                                result.success(outcome)
                            }
                        }, "a-nvr-saved-onvif-topics").start()
                    }
                    "probeSavedOnvifLiveEvents" -> {
                        val cameraId = (call.arguments as? Map<*, *>)?.get("cameraId") as? String ?: ""
                        if (!CameraSecretEnvelope.isValidCameraId(cameraId)) {
                            result.error("INVALID_INPUT", "Select a saved camera.", null)
                            return@setMethodCallHandler
                        }
                        if (ContinuousRecordingService.activeCameraId.get() != null ||
                            PhaseZeroStatePolicy.isTransient(
                                PhaseZeroRecordingService.reconciledState())) {
                            result.error("BUSY", "Stop the test recorder first.", null)
                            return@setMethodCallHandler
                        }
                        if (!eventServiceProbing.compareAndSet(false, true)) {
                            result.error("BUSY", "An event check is active.", null)
                            return@setMethodCallHandler
                        }
                        Thread({
                            val outcome = try {
                                SavedOnvifEventProbe.checkLiveEvents(applicationContext, cameraId)
                            } catch (_: Exception) { "PROBE_FAILED" }
                            runOnUiThread {
                                eventServiceProbing.set(false)
                                result.success(outcome)
                            }
                        }, "a-nvr-saved-onvif-live-events").start()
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
                        if (ContinuousRecordingService.activeCameraId.get() != null ||
                            (!concurrentTest && PhaseZeroStatePolicy.isTransient(recorderState))) {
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
                        if (current in setOf("QUEUED", "CONNECTING", "RUNNING_UNVERIFIED", "STOPPING") ||
                            ContinuousRecordingService.activeCameraId.get() != null) {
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

    private fun validHost(host: String): Boolean = CameraInputPolicy.privateIpv4(host)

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
