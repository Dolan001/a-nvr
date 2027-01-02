package com.example.a_nvr

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.content.Intent
import android.os.Bundle
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.ViewGroup
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Button
import android.widget.SeekBar
import androidx.room.Room
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.UUID

/** Device-only synthetic retention checks. Uses a private scratch root and in-memory Room. */
class RetentionInstrumentation : Instrumentation() {
    private class OfflineCheckFailure(val code: String) : RuntimeException()
    private var verifySavedImouPolicy = false
    private var verifyImouReconnectGap = false
    private var verifySavedImouLive = false
    private var verifyImouLocalPorts = false
    private var verifyOfflineImouPlayback = false
    private var verifyImouPlaybackSeek = false
    private var verifyRealImouSnapshot = false
    private var verifyExistingImouSnapshot = false
    private var verifyActiveImouSnapshot = false
    private var verifyActiveSnapshotStop = false
    private var verifyIntervalImouSnapshot = false
    private var verifyImageOnlyImou = false
    private var verifyVideoOnlyImou = false
    private var verifyHomeGridImou = false
    private var verifyHomeExpandImou = false
    private var verifyBridgeV1 = false
    private var verifyHomeGridRecorderImou = false
    private var verifyConcurrentImouHome = false
    private var verifyExistingImouThumbnail = false
    private var verifyImouThumbnailGallery = false
    private var verifyCameraArchiveSynthetic = false
    private var verifyArchivedMediaCleanupSynthetic = false
    private var verifyImouEventCapability = false
    private var verifyImouLiveEvents = false

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        verifySavedImouPolicy = arguments?.getString("verifySavedImouPolicy") == "true"
        verifyImouReconnectGap = arguments?.getString("verifyImouReconnectGap") == "true"
        verifySavedImouLive = arguments?.getString("verifySavedImouLive") == "true"
        verifyImouLocalPorts = arguments?.getString("verifyImouLocalPorts") == "true"
        verifyOfflineImouPlayback = arguments?.getString("verifyOfflineImouPlayback") == "true"
        verifyImouPlaybackSeek = arguments?.getString("verifyImouPlaybackSeek") == "true"
        verifyRealImouSnapshot = arguments?.getString("verifyRealImouSnapshot") == "true"
        verifyExistingImouSnapshot = arguments?.getString("verifyExistingImouSnapshot") == "true"
        verifyActiveImouSnapshot = arguments?.getString("verifyActiveImouSnapshot") == "true"
        verifyActiveSnapshotStop = arguments?.getString("verifyActiveSnapshotStop") == "true"
        verifyIntervalImouSnapshot = arguments?.getString("verifyIntervalImouSnapshot") == "true"
        verifyImageOnlyImou = arguments?.getString("verifyImageOnlyImou") == "true"
        verifyVideoOnlyImou = arguments?.getString("verifyVideoOnlyImou") == "true"
        verifyHomeGridImou = arguments?.getString("verifyHomeGridImou") == "true"
        verifyHomeExpandImou = arguments?.getString("verifyHomeExpandImou") == "true"
        verifyBridgeV1 = arguments?.getString("verifyBridgeV1") == "true"
        verifyHomeGridRecorderImou =
            arguments?.getString("verifyHomeGridRecorderImou") == "true"
        verifyConcurrentImouHome = arguments?.getString("verifyConcurrentImouHome") == "true"
        verifyExistingImouThumbnail =
            arguments?.getString("verifyExistingImouThumbnail") == "true"
        verifyImouThumbnailGallery =
            arguments?.getString("verifyImouThumbnailGallery") == "true"
        verifyCameraArchiveSynthetic =
            arguments?.getString("verifyCameraArchiveSynthetic") == "true"
        verifyArchivedMediaCleanupSynthetic =
            arguments?.getString("verifyArchivedMediaCleanupSynthetic") == "true"
        verifyImouEventCapability =
            arguments?.getString("verifyImouEventCapability") == "true"
        verifyImouLiveEvents =
            arguments?.getString("verifyImouLiveEvents") == "true"
        start()
    }

    override fun onStart() {
        val result = Bundle()
        val passed = try {
            checkRetention()
            true
        } catch (failure: Throwable) {
            result.putString("failureType", failure.javaClass.simpleName)
            false
        }
        result.putString("retention", if (passed) "PASS" else "FAIL")
        val policyPassed = if (verifySavedImouPolicy) try {
            checkSavedImouPolicy()
            true
        } catch (_: Throwable) { false } else true
        if (verifySavedImouPolicy) result.putString("savedPolicy",
            if (policyPassed) "PASS" else "FAIL")
        val gapPassed = if (verifyImouReconnectGap) try {
            checkImouReconnectGap()
            true
        } catch (_: Throwable) { false } else true
        if (verifyImouReconnectGap) result.putString("reconnectGap",
            if (gapPassed) "PASS" else "FAIL")
        val livePassed = if (verifySavedImouLive) try {
            checkSavedImouLive()
            true
        } catch (_: Throwable) { false } else true
        if (verifySavedImouLive) result.putString("savedLive",
            if (livePassed) "PASS" else "FAIL")
        if (verifyImouLocalPorts) {
            val ports = try {
                val camera = ANvrDatabase.get(targetContext).cameras().list()
                    .single { it.name == "Imou Ranger 2" }
                LocalRtspPortProbe.check(targetContext, camera.host)
            } catch (_: Exception) { "PROBE_UNAVAILABLE" }
            result.putString("imouLocalPorts", ports)
            val candidates = try {
                LanRtspDiscovery.findCandidates(targetContext).size.toString()
            } catch (_: Exception) { "DISCOVERY_UNAVAILABLE" }
            result.putString("localRtspCandidateCount", candidates)
        }
        val offlinePassed = if (verifyOfflineImouPlayback) try {
            checkOfflineImouPlayback()
            true
        } catch (failure: Throwable) {
            result.putString("offlineFailure",
                (failure as? OfflineCheckFailure)?.code ?: failure.javaClass.simpleName)
            false
        } else true
        if (verifyOfflineImouPlayback) result.putString("offlinePlayback",
            if (offlinePassed) "PASS" else "FAIL")
        val seekPassed = if (verifyImouPlaybackSeek) try {
            checkImouPlaybackSeek(result)
            true
        } catch (failure: Throwable) {
            result.putString("seekFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyImouPlaybackSeek) result.putString("playbackSeek",
            if (seekPassed) "PASS" else "FAIL")
        val imagePassed = if (verifyRealImouSnapshot || verifyExistingImouSnapshot) try {
            checkRealImouSnapshot(result, verifyExistingImouSnapshot)
            true
        } catch (failure: Throwable) {
            result.putString("imageFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyRealImouSnapshot || verifyExistingImouSnapshot) result.putString("realImage",
            if (imagePassed) "PASS" else "FAIL")
        val activeImagePassed = if (verifyActiveImouSnapshot) try {
            checkActiveImouSnapshot(result)
            true
        } catch (failure: Throwable) {
            result.putString("activeImageFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyActiveImouSnapshot) result.putString("activeImage",
            if (activeImagePassed) "PASS" else "FAIL")
        val stoppedImagePassed = if (verifyActiveSnapshotStop) try {
            checkActiveSnapshotStop(result)
            true
        } catch (failure: Throwable) {
            result.putString("stoppedImageFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyActiveSnapshotStop) result.putString("stoppedImage",
            if (stoppedImagePassed) "PASS" else "FAIL")
        val intervalPassed = if (verifyIntervalImouSnapshot) try {
            checkIntervalImouSnapshot(result)
            true
        } catch (failure: Throwable) {
            result.putString("intervalImageFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyIntervalImouSnapshot) result.putString("intervalImage",
            if (intervalPassed) "PASS" else "FAIL")
        val imageOnlyPassed = if (verifyImageOnlyImou) try {
            checkImageOnlyImou(result)
            true
        } catch (failure: Throwable) {
            result.putString("imageOnlyFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyImageOnlyImou) result.putString("imageOnly",
            if (imageOnlyPassed) "PASS" else "FAIL")
        val videoOnlyPassed = if (verifyVideoOnlyImou) try {
            checkVideoOnlyImou(result)
            true
        } catch (failure: Throwable) {
            result.putString("videoOnlyFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyVideoOnlyImou) result.putString("videoOnly",
            if (videoOnlyPassed) "PASS" else "FAIL")
        val gridPassed = if (verifyHomeGridImou) try {
            checkHomeGridImou()
            true
        } catch (failure: Throwable) {
            result.putString("homeGridFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyHomeGridImou) result.putString("homeGrid",
            if (gridPassed) "PASS" else "FAIL")
        val expandPassed = if (verifyHomeExpandImou) try {
            checkHomeExpandImou(result)
            true
        } catch (failure: Throwable) {
            result.putString("homeExpandFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyHomeExpandImou) result.putString("homeExpand",
            if (expandPassed) "PASS" else "FAIL")
        val bridgePassed = if (verifyBridgeV1) try {
            val requestId = UUID.randomUUID().toString()
            val request = mapOf("v" to 1, "requestId" to requestId,
                "args" to emptyMap<String, Any>())
            val reply = BridgeV1Envelope.handle("getCapabilities", request,
                mapOf("androidApi" to android.os.Build.VERSION.SDK_INT))
            check(reply?.get("ok") == true && reply["requestId"] == requestId)
            check((reply["data"] as? Map<*, *>)?.get("androidApi") ==
                android.os.Build.VERSION.SDK_INT)
            check(BridgeV1Envelope.handle("getCapabilities",
                request + ("v" to 2), emptyMap())?.get("ok") == false)
            val rows = ANvrDatabase.get(targetContext).cameras().list().map {
                mapOf<String, Any>("cameraId" to it.id, "name" to it.name,
                    "enabled" to it.enabled, "archived" to (it.archivedUtc != null))
            }
            val listed = BridgeV1Envelope.handle("listCameras", request,
                emptyMap(), rows)
            val views = (listed?.get("data") as? Map<*, *>)?.get("cameras") as? List<*>
            check(listed?.get("ok") == true && views?.size == rows.size)
            check(views?.all { view ->
                (view as? Map<*, *>)?.keys ==
                    setOf("cameraId", "name", "enabled", "archived")
            } == true)
            val savedCamera = ANvrDatabase.get(targetContext).cameras().list()
                .firstOrNull { it.name == "Imou Ranger 2" }
            if (savedCamera != null) {
                val state = RecorderStateSnapshot.read(ANvrDatabase.get(targetContext),
                    savedCamera.id)
                val scoped = BridgeV1Envelope.handle("getRecorderState",
                    request + ("args" to mapOf("cameraId" to savedCamera.id)),
                    emptyMap(), null, state)
                check(scoped?.get("ok") == true)
                check((scoped["data"] as? Map<*, *>)?.get("cameraId") == savedCamera.id)
            }
            true
        } catch (_: Throwable) { false } else true
        if (verifyBridgeV1) result.putString("bridgeV1",
            if (bridgePassed) "PASS" else "FAIL")
        val gridRecorderPassed = if (verifyHomeGridRecorderImou) try {
            checkHomeGridRecorderImou(result)
            true
        } catch (failure: Throwable) {
            result.putString("homeGridRecorderFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyHomeGridRecorderImou) result.putString("homeGridRecorder",
            if (gridRecorderPassed) "PASS" else "FAIL")
        val concurrentHomePassed = if (verifyConcurrentImouHome) try {
            checkConcurrentImouHome(result)
            true
        } catch (failure: Throwable) {
            result.putString("concurrentHomeFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyConcurrentImouHome) result.putString("concurrentHome",
            if (concurrentHomePassed) "PASS" else "FAIL")
        val thumbnailPassed = if (verifyExistingImouThumbnail) try {
            checkExistingImouThumbnail()
            true
        } catch (failure: Throwable) {
            result.putString("thumbnailFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyExistingImouThumbnail) result.putString("thumbnail",
            if (thumbnailPassed) "PASS" else "FAIL")
        val galleryPassed = if (verifyImouThumbnailGallery) try {
            checkImouThumbnailGallery()
            true
        } catch (failure: Throwable) {
            result.putString("galleryFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyImouThumbnailGallery) result.putString("gallery",
            if (galleryPassed) "PASS" else "FAIL")
        val archivePassed = if (verifyCameraArchiveSynthetic) try {
            checkCameraArchiveSynthetic()
            true
        } catch (failure: Throwable) {
            result.putString("archiveFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyCameraArchiveSynthetic) result.putString("archive",
            if (archivePassed) "PASS" else "FAIL")
        val cleanupPassed = if (verifyArchivedMediaCleanupSynthetic) try {
            checkArchivedMediaCleanupSynthetic()
            true
        } catch (failure: Throwable) {
            result.putString("archiveCleanupFailure", failure.javaClass.simpleName)
            false
        } else true
        if (verifyArchivedMediaCleanupSynthetic) result.putString("archiveCleanup",
            if (cleanupPassed) "PASS" else "FAIL")
        val authChecked = if (verifyImouEventCapability) {
            try {
                val header = SavedOnvifEventProbe.digestAuthorization(
                    "Digest realm=\"fixture\", nonce=\"fixture-nonce\", qop=\"auth\"",
                    "fixture-user", "fixture-secret", "/onvif/device_service")
                check(header?.startsWith("Digest username=\"fixture-user\"") == true)
                check(!header.contains("fixture-secret"))
                check(SavedOnvifEventProbe.digestAuthorization(
                    "Basic realm=\"fixture\"", "fixture-user", "fixture-secret",
                    "/onvif/device_service") == null)
                check(SavedOnvifEventProbe.digestAuthorization(
                    "Digest realm=\"fixture\", nonce=\"fixture-nonce\", qop=\"auth-int\"",
                    "fixture-user", "fixture-secret", "/onvif/device_service") == null)
                true
            } catch (_: Exception) { false }
        } else true
        var xmlChecked = true
        if (verifyImouEventCapability) {
            result.putString("onvifAuthSynthetic", if (authChecked) "PASS" else "FAIL")
            val fixtureXml = "<s:Envelope xmlns:s='http://www.w3.org/2003/05/soap-envelope' " +
                "xmlns:tds='http://www.onvif.org/ver10/device/wsdl'>" +
                "<s:Body><tds:GetServicesResponse/></s:Body></s:Envelope>"
            val fixtureBytes = fixtureXml.toByteArray(Charsets.UTF_8)
            xmlChecked = OnvifProbeXml.classifyServices(fixtureBytes) ==
                "EVENT_SERVICE_NOT_LISTED" &&
                OnvifProbeXml.classifyServices(
                    "<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]>$fixtureXml"
                        .toByteArray(Charsets.UTF_8)) == "INVALID_RESPONSE"
            val pullFixture = "<e:PullMessagesResponse " +
                "xmlns:e='http://www.onvif.org/ver10/events/wsdl' " +
                "xmlns:n='http://docs.oasis-open.org/wsn/b-2' " +
                "xmlns:t='http://www.onvif.org/ver10/topics' " +
                "xmlns:s='http://www.onvif.org/ver10/schema'>" +
                listOf("true", "false").joinToString("") { value ->
                    "<n:NotificationMessage><n:Topic>" +
                    "t:RuleEngine/CellMotionDetector/Motion</n:Topic>" +
                    "<s:Message PropertyOperation='Changed'><s:Data>" +
                    "<s:SimpleItem Name='State' Value='$value'/>" +
                    "</s:Data></s:Message></n:NotificationMessage>"
                } + "</e:PullMessagesResponse>"
            val parsedTransitions = OnvifProbeXml.motionTransitions(
                pullFixture.toByteArray(Charsets.UTF_8))
            val edges = parsedTransitions?.map { it.edge }
            val transitionChecked = edges == listOf("START", "END")
            val episodeChecked = if (parsedTransitions?.size == 2) {
                val reducer = EventEpisodePolicy()
                reducer.accept(parsedTransitions[0], 1000L) == EventEpisodePolicy.Action.OPEN &&
                    reducer.accept(parsedTransitions[1], 2000L) == EventEpisodePolicy.Action.CLOSE &&
                    !reducer.isActive
            } else false
            xmlChecked = xmlChecked && transitionChecked
            result.putString("onvifXmlSynthetic", if (xmlChecked) "PASS" else "FAIL")
            result.putString("onvifTransitionSynthetic",
                if (transitionChecked) "PASS" else "FAIL")
            result.putString("eventEpisodeSynthetic",
                if (episodeChecked) "PASS" else "FAIL")
            xmlChecked = xmlChecked && episodeChecked
            val codes = try {
                val camera = ANvrDatabase.get(targetContext).cameras().list()
                    .single { it.name == "Imou Ranger 2" }
                Pair(OnvifEventServiceProbe.checkStandardPath(targetContext,
                    camera.host), OnvifEventServiceProbe.check(targetContext, camera.host))
            } catch (_: Exception) { Pair("PROBE_FAILED", "PROBE_FAILED") }
            result.putString("imouStandardOnvif", codes.first)
            result.putString("imouEventAdvertisement", codes.second)
            val authenticated = try {
                val camera = ANvrDatabase.get(targetContext).cameras().list()
                    .single { it.name == "Imou Ranger 2" }
                SavedOnvifEventProbe.check(targetContext, camera.id)
            } catch (_: Exception) { "PROBE_FAILED" }
            result.putString("imouAuthenticatedOnvif", authenticated)
            val topics = try {
                val camera = ANvrDatabase.get(targetContext).cameras().list()
                    .single { it.name == "Imou Ranger 2" }
                SavedOnvifEventProbe.checkTopics(targetContext, camera.id)
            } catch (_: Exception) { "PROBE_FAILED" }
            result.putString("imouEventTopics", topics)
        }
        if (verifyImouLiveEvents) {
            val liveCode = try {
                val camera = ANvrDatabase.get(targetContext).cameras().list()
                    .single { it.name == "Imou Ranger 2" }
                SavedOnvifEventProbe.checkLiveEvents(targetContext, camera.id) {
                    sendStatus(0, Bundle().apply { putString("imouListener", "READY") })
                }
            } catch (_: Exception) { "PROBE_FAILED" }
            result.putString("imouLiveEventProbe", liveCode)
        }
        finish(if (passed && policyPassed && gapPassed && livePassed && offlinePassed &&
                seekPassed &&
                imagePassed && activeImagePassed && stoppedImagePassed && intervalPassed &&
                imageOnlyPassed && videoOnlyPassed && gridPassed && gridRecorderPassed &&
                thumbnailPassed && galleryPassed && concurrentHomePassed && expandPassed &&
                bridgePassed && archivePassed && cleanupPassed && authChecked && xmlChecked)
            Activity.RESULT_OK else
            Activity.RESULT_CANCELED, result)
    }

    private fun checkRealImouSnapshot(result: Bundle, existing: Boolean) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val matches = database.cameras().list().filter { it.name == "Imou Ranger 2" }
        check(matches.size == 1)
        val cameraId = matches.single().id
        check(SnapshotRecovery.repairReadyPaths(cameraId, targetContext.filesDir,
            database.snapshots()))
        val imageId = if (existing)
            database.snapshots().readyPage(cameraId, null, null, 1).single().id
            else UUID.randomUUID().toString()
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            if (!existing) targetContext.startForegroundService(Intent(targetContext,
                SnapshotCaptureService::class.java)
                .setAction(SnapshotCaptureService.START)
                .putExtra(SnapshotCaptureService.CAMERA_ID, cameraId)
                .putExtra(SnapshotCaptureService.IMAGE_ID, imageId))
            var row: SnapshotEntity? = null
            for (attempt in 0 until 160) {
                row = database.snapshots().find(cameraId, imageId)
                if (row?.state in setOf("READY", "RECOVERED", "QUARANTINED")) break
                Thread.sleep(250)
            }
            result.putString("imageState", row?.state ?: "NO_ROW")
            if (row?.state == "QUARANTINED")
                result.putString("imageCode", row.errorCode ?: "UNKNOWN")
            check(row?.state == "READY")
            if (!existing) check(row.captureReason == "MANUAL")
            check(row.width in 2..1280 && row.height in 2..2160)
            result.putString("imageStage", "READY_DIMENSIONS")
            val file = SnapshotRecovery.owned(cameraId, targetContext.filesDir,
                row.relativePath, false)
            result.putString("imagePathPolicy",
                OwnedMediaPathPolicy.imagePath(cameraId, row.relativePath, false).toString())
            result.putString("imagePathHasExpectedPrefix",
                row.relativePath.startsWith("media/v1/$cameraId/image/").toString())
            result.putString("imagePathHasJpegSuffix",
                row.relativePath.endsWith(".jpg").toString())
            result.putString("imageOwnedPath", (file != null).toString())
            result.putString("imageFilePresent", (file?.isFile == true).toString())
            result.putString("imageByteCountMatches",
                (file?.length() == row.byteSize).toString())
            result.putString("imageMetadataValid",
                (file != null && SnapshotRecovery.valid(file,
                    row.width, row.height, row.byteSize)).toString())
            check(file != null && SnapshotRecovery.valid(file,
                row.width, row.height, row.byteSize))
            result.putString("imageStage", "FILE_VALID")
            val snapshotDao = database.snapshots()
            check(snapshotDao.setPinned(cameraId, imageId, true) == 1)
            try { check(snapshotDao.markDeleting(cameraId, imageId) == 0) }
            finally { check(snapshotDao.setPinned(cameraId, imageId, false) == 1) }
            result.putString("imageActions", "PIN_GUARD_PASS")
            SnapshotViewActivity.verifiedImageRendered.set(false)
            val viewer = startActivitySync(Intent(targetContext,
                SnapshotViewActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(SnapshotViewActivity.CAMERA_ID, cameraId)
                .putExtra(SnapshotViewActivity.IMAGE_ID, imageId))
            result.putString("imageStage", "VIEWER_OPENED")
            try {
                for (attempt in 0 until 100) {
                    if (SnapshotViewActivity.verifiedImageRendered.get()) break
                    Thread.sleep(100)
                }
                check(SnapshotViewActivity.verifiedImageRendered.get())
                result.putString("imageStage", "VIEWER_RENDERED")
                runOnMainSync {
                    val zoom = findZoomView(viewer.window.decorView)
                        ?: error("ZOOM_VIEW_MISSING")
                    check(zoom.width > 0 && zoom.height > 0)
                    zoom.zoomBy(2f, zoom.width / 2f, zoom.height / 2f)
                    check(zoom.scaleX == 2f && zoom.scaleY == 2f)
                    zoom.panBy(10_000f, 0f)
                    check(zoom.translationX <= zoom.width / 2f)
                    zoom.resetZoom()
                    check(zoom.scaleX == 1f && zoom.translationX == 0f)
                }
                result.putString("imageZoom", "PASS")
            } finally { runOnMainSync { viewer.finish() } }
            SnapshotExportActivity.verifiedPickerRequested.set(false)
            val exporter = startActivitySync(Intent(targetContext,
                SnapshotExportActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(SnapshotExportActivity.CAMERA_ID, cameraId)
                .putExtra(SnapshotExportActivity.IMAGE_ID, imageId))
            try {
                for (attempt in 0 until 100) {
                    if (SnapshotExportActivity.verifiedPickerRequested.get()) break
                    Thread.sleep(100)
                }
                check(SnapshotExportActivity.verifiedPickerRequested.get())
                result.putString("imageExport", "PICKER_OPENED")
            } finally {
                runOnMainSync { exporter.finish() }
            }
        } finally { runOnMainSync { home.finish() } }
    }

    private fun checkActiveImouSnapshot(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val matches = database.cameras().list().filter { it.name == "Imou Ranger 2" }
        check(matches.size == 1)
        val cameraId = matches.single().id
        val before = database.recorder().readyCount(cameraId)
        val imageId = UUID.randomUUID().toString()
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            targetContext.startForegroundService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.START)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId))
            var writing = false
            for (attempt in 0 until 200) {
                if (database.recorder().intent(cameraId)?.state == "WRITING_UNVERIFIED") {
                    writing = true
                    break
                }
                Thread.sleep(100)
            }
            check(writing)
            result.putString("activeImageStage", "RECORDER_WRITING")
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.SNAPSHOT)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId)
                .putExtra(ContinuousRecordingService.IMAGE_ID, imageId))
            var row: SnapshotEntity? = null
            for (attempt in 0 until 160) {
                row = database.snapshots().find(cameraId, imageId)
                if (row?.state in setOf("READY", "RECOVERED", "QUARANTINED")) break
                Thread.sleep(100)
            }
            result.putString("activeImageState", row?.state ?: "NO_ROW")
            if (row?.state == "QUARANTINED")
                result.putString("activeImageCode", row.errorCode ?: "UNKNOWN")
            check(row?.state == "READY" && row.source == "LIVE_RECORDER")
            check(row.captureReason == "MANUAL")
            val file = SnapshotRecovery.owned(cameraId, targetContext.filesDir,
                row.relativePath, false)
            check(file != null && SnapshotRecovery.valid(file,
                row.width, row.height, row.byteSize))
            result.putString("activeImageStage", "JPEG_VALID")
            val segmentSeconds = database.recorder().policy(cameraId)?.segmentSeconds ?: 60
            val segmentChecks = (segmentSeconds * 15).coerceIn(400, 1500)
            for (attempt in 0 until segmentChecks) {
                if (database.recorder().readyCount(cameraId) > before) break
                Thread.sleep(100)
            }
            result.putString("activeVideoCountAdvanced",
                (database.recorder().readyCount(cameraId) > before).toString())
            check(database.recorder().readyCount(cameraId) > before)
            result.putString("activeImageStage", "VIDEO_SEGMENT_READY")
        } finally {
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.STOP))
            for (attempt in 0 until 100) {
                if (ContinuousRecordingService.activeCameraId.get() == null) break
                Thread.sleep(100)
            }
            runOnMainSync { home.finish() }
        }
    }

    private fun checkActiveSnapshotStop(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val cameraId = database.cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val imageId = UUID.randomUUID().toString()
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            targetContext.startForegroundService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.START)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId))
            var writing = false
            for (attempt in 0 until 200) {
                if (database.recorder().intent(cameraId)?.state == "WRITING_UNVERIFIED") {
                    writing = true
                    break
                }
                Thread.sleep(100)
            }
            check(writing)
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.SNAPSHOT)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId)
                .putExtra(ContinuousRecordingService.IMAGE_ID, imageId))
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.STOP))
            for (attempt in 0 until 200) {
                val state = database.snapshots().find(cameraId, imageId)?.state
                if (state in setOf("READY", "QUARANTINED") &&
                    ContinuousRecordingService.activeSnapshotId.get() == null &&
                    ContinuousRecordingService.activeCameraId.get() == null) break
                Thread.sleep(100)
            }
            val row = database.snapshots().find(cameraId, imageId)
            result.putString("stoppedImageState", row?.state ?: "NO_ROW")
            check(row?.state in setOf("READY", "QUARANTINED"))
            val finished = requireNotNull(row)
            check(ContinuousRecordingService.activeSnapshotId.get() == null)
            check(ContinuousRecordingService.activeCameraId.get() == null)
            if (finished.state == "READY") {
                val file = SnapshotRecovery.owned(cameraId, targetContext.filesDir,
                    finished.relativePath, false)
                check(file != null && SnapshotRecovery.valid(file,
                    finished.width, finished.height, finished.byteSize))
            } else {
                check(database.snapshots().readyPage(cameraId, null, null, 100)
                    .none { it.id == imageId })
            }
        } finally {
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.STOP))
            runOnMainSync { home.finish() }
        }
    }

    private fun checkIntervalImouSnapshot(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val cameraId = database.cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val recorder = database.recorder()
        val images = database.snapshots()
        val original = recorder.policy(cameraId) ?: error("POLICY_NOT_SAVED")
        val beforeImages = images.readyCount(cameraId)
        val beforeVideo = recorder.readyCount(cameraId)
        val startedUtc = System.currentTimeMillis()
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            recorder.savePolicy(original.copy(snapshotIntervalSeconds = 10,
                imageEnabled = true,
                updatedUtc = System.currentTimeMillis()))
            targetContext.startForegroundService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.START)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId))
            for (attempt in 0 until 1500) {
                if (images.readyCount(cameraId) >= beforeImages + 2 &&
                    recorder.readyCount(cameraId) > beforeVideo) break
                Thread.sleep(100)
            }
            result.putString("intervalImagesAdvanced",
                (images.readyCount(cameraId) >= beforeImages + 2).toString())
            result.putString("intervalVideoAdvanced",
                (recorder.readyCount(cameraId) > beforeVideo).toString())
            check(images.readyCount(cameraId) >= beforeImages + 2)
            check(recorder.readyCount(cameraId) > beforeVideo)
            val newImages = images.readyPage(cameraId, null, null, 100)
                .filter { it.createdUtc >= startedUtc && it.source == "LIVE_RECORDER" }
            check(newImages.size >= 2)
            for (row in newImages.take(2)) {
                check(row.captureReason == "INTERVAL")
                val file = SnapshotRecovery.owned(cameraId, targetContext.filesDir,
                    row.relativePath, false)
                check(file != null && SnapshotRecovery.valid(file,
                    row.width, row.height, row.byteSize))
            }
            result.putString("intervalSkipped",
                ContinuousRecordingService.skippedImageIntervals.get().toString())
        } finally {
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.STOP))
            for (attempt in 0 until 200) {
                if (ContinuousRecordingService.activeCameraId.get() == null) break
                Thread.sleep(100)
            }
            recorder.savePolicy(original)
            runOnMainSync { home.finish() }
        }
    }

    private fun checkImageOnlyImou(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val cameraId = database.cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val recorder = database.recorder()
        val images = database.snapshots()
        val original = recorder.policy(cameraId) ?: error("POLICY_NOT_SAVED")
        val beforeImages = images.readyCount(cameraId)
        val beforeVideo = recorder.readyCount(cameraId)
        val startedUtc = System.currentTimeMillis()
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            recorder.savePolicy(original.copy(mode = "CONTINUOUS", videoEnabled = false,
                imageEnabled = true, snapshotIntervalSeconds = 10,
                updatedUtc = System.currentTimeMillis()))
            targetContext.startForegroundService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.START)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId))
            var imageOnlySeen = false
            for (attempt in 0 until 400) {
                if (recorder.intent(cameraId)?.state == "IMAGE_ONLY") {
                    imageOnlySeen = true
                    break
                }
                Thread.sleep(100)
            }
            check(imageOnlySeen)
            for (attempt in 0 until 500) {
                if (images.readyCount(cameraId) >= beforeImages + 2) break
                Thread.sleep(100)
            }
            check(images.readyCount(cameraId) >= beforeImages + 2)
            check(recorder.readyCount(cameraId) == beforeVideo)
            val newImages = images.readyPage(cameraId, null, null, 100)
                .filter { it.createdUtc >= startedUtc && it.source == "LIVE_RECORDER" }
            check(newImages.size >= 2)
            for (row in newImages.take(2)) {
                check(row.captureReason == "INTERVAL")
                val file = SnapshotRecovery.owned(cameraId, targetContext.filesDir,
                    row.relativePath, false)
                check(file != null && SnapshotRecovery.valid(file,
                    row.width, row.height, row.byteSize))
            }
            result.putString("imageOnlyNewImages", newImages.size.toString())
            result.putString("imageOnlyVideoUnchanged", "true")
        } finally {
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.STOP))
            for (attempt in 0 until 200) {
                if (ContinuousRecordingService.activeCameraId.get() == null) break
                Thread.sleep(100)
            }
            recorder.savePolicy(original)
            runOnMainSync { home.finish() }
        }
    }

    private fun checkVideoOnlyImou(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val cameraId = database.cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val recorder = database.recorder()
        val images = database.snapshots()
        val original = recorder.policy(cameraId) ?: error("POLICY_NOT_SAVED")
        val beforeImages = images.readyCount(cameraId)
        val beforeVideo = recorder.readyCount(cameraId)
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            recorder.savePolicy(original.copy(mode = "CONTINUOUS", videoEnabled = true,
                imageEnabled = false, snapshotIntervalSeconds = 10, segmentSeconds = 30,
                updatedUtc = System.currentTimeMillis()))
            targetContext.startForegroundService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.START)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId))
            var packetMeasured = false
            var writeMeasured = false
            for (attempt in 0 until 900) {
                val progress = ContinuousRecordingService.measuredProgress(cameraId)
                val now = System.currentTimeMillis()
                if (progress != null && progress.size == 2) {
                    if (progress[0] in 1..now) packetMeasured = true
                    if (progress[1] in 1..now) writeMeasured = true
                }
                if (recorder.readyCount(cameraId) > beforeVideo) break
                Thread.sleep(100)
            }
            check(recorder.readyCount(cameraId) > beforeVideo)
            check(packetMeasured && writeMeasured)
            result.putString("recorderPacketTimeMeasured", "true")
            result.putString("recorderMuxWriteTimeMeasured", "true")
            check(images.readyCount(cameraId) == beforeImages)
            result.putString("videoOnlyImagesUnchanged", "true")
        } finally {
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.STOP))
            for (attempt in 0 until 200) {
                if (ContinuousRecordingService.activeCameraId.get() == null) break
                Thread.sleep(100)
            }
            recorder.savePolicy(original)
            runOnMainSync { home.finish() }
        }
    }

    private fun checkHomeGridImou() {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val cameraId = ANvrDatabase.get(targetContext).cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val preferences = targetContext.getSharedPreferences("home_layout", 0)
        val previous = preferences.getString("layout", null)
        check(preferences.edit().putString("layout", "HOME_GRID").commit())
        HomeLiveTile.firstFrameCameraId = null
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            for (attempt in 0 until 450) {
                if (HomeLiveTile.firstFrameCameraId == cameraId) break
                Thread.sleep(100)
            }
            check(HomeLiveTile.firstFrameCameraId == cameraId)
            clickAccessible("Camera List")
            for (attempt in 0 until 100) {
                var active = -1
                runOnMainSync { active = HomeLiveTileRegistry.activePlayers() }
                if (active == 0) break
                Thread.sleep(100)
            }
            var listPlayers = -1
            runOnMainSync { listPlayers = HomeLiveTileRegistry.activePlayers() }
            check(listPlayers == 0)
            check(preferences.getString("layout", null) == "HOME_LIST")
            HomeLiveTile.firstFrameCameraId = null
            clickAccessible("Live Grid")
            for (attempt in 0 until 450) {
                if (HomeLiveTile.firstFrameCameraId == cameraId) break
                Thread.sleep(100)
            }
            check(HomeLiveTile.firstFrameCameraId == cameraId)
            uiAutomation.executeShellCommand("input keyevent 223").close()
            var stopped = false
            for (attempt in 0 until 100) {
                var active = -1
                runOnMainSync { active = HomeLiveTileRegistry.activePlayers() }
                if (active == 0) { stopped = true; break }
                Thread.sleep(100)
            }
            check(stopped)
        } finally {
            uiAutomation.executeShellCommand("input keyevent 224").close()
            runOnMainSync { home.finish() }
            check(preferences.edit().putString("layout", previous).commit())
        }
    }

    private fun checkHomeExpandImou(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val cameraId = ANvrDatabase.get(targetContext).cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val preferences = targetContext.getSharedPreferences("home_layout", 0)
        val previous = preferences.getString("layout", null)
        check(preferences.edit().putString("layout", "HOME_GRID").commit())
        HomeLiveTile.firstFrameCameraId = null
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            runOnMainSync { home.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            result.putString("homeExpandStage", "HOME_OPEN")
            for (attempt in 0 until 450) {
                if (HomeLiveTile.firstFrameCameraId == cameraId) break
                Thread.sleep(100)
            }
            check(HomeLiveTile.firstFrameCameraId == cameraId)
            result.putString("homeExpandStage", "FIRST_FRAME")
            clickAccessible("Expand Imou Ranger 2 live tile")
            result.putString("homeExpandStage", "EXPANDED")
            checkRenderedHomeTile(cameraId)
            clickAccessible("Show all cameras")
            result.putString("homeExpandStage", "RESTORED")
            checkRenderedHomeTile(cameraId)
            check(ContinuousRecordingService.activeCameraId.get() == null)
            result.putString("homeExpandStage", "RESTORED_FRAME")
        } finally {
            runOnMainSync { home.finish() }
            check(preferences.edit().putString("layout", previous).commit())
        }
    }

    private fun checkRenderedHomeTile(cameraId: String) {
        for (attempt in 0 until 200) {
            var rendered = 0
            runOnMainSync { rendered = HomeLiveTileRegistry.renderedPlayersFor(cameraId) }
            if (rendered == 1) return
            Thread.sleep(100)
        }
        error("HOME_TILE_FRAME_NOT_RENDERED")
    }

    private fun checkHomeGridRecorderImou(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val cameraId = database.cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val recorder = database.recorder()
        val originalPolicy = recorder.policy(cameraId) ?: error("POLICY_NOT_SAVED")
        val previousLayout = targetContext.getSharedPreferences("home_layout", 0)
            .getString("layout", null)
        val preferences = targetContext.getSharedPreferences("home_layout", 0)
        val beforeVideo = recorder.readyCount(cameraId)
        check(preferences.edit().putString("layout", "HOME_GRID").commit())
        HomeLiveTile.firstFrameCameraId = null
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            for (attempt in 0 until 450) {
                if (HomeLiveTile.firstFrameCameraId == cameraId) break
                Thread.sleep(100)
            }
            check(HomeLiveTile.firstFrameCameraId == cameraId)
            recorder.savePolicy(originalPolicy.copy(mode = "CONTINUOUS",
                videoEnabled = true, segmentSeconds = 30,
                updatedUtc = System.currentTimeMillis()))
            targetContext.startForegroundService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.START)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId))
            var previewReleased = false
            for (attempt in 0 until 100) {
                var active = -1
                runOnMainSync { active = HomeLiveTileRegistry.activePlayers() }
                if (active == 0 && ContinuousRecordingService.activeCameraId.get() == cameraId) {
                    previewReleased = true
                    break
                }
                Thread.sleep(100)
            }
            check(previewReleased)
            for (attempt in 0 until 900) {
                if (recorder.readyCount(cameraId) > beforeVideo) break
                Thread.sleep(100)
            }
            check(recorder.readyCount(cameraId) > beforeVideo)
            result.putString("gridPreviewReleasedForRecorder", "true")
            result.putString("gridRecorderVideoAdvanced", "true")
        } finally {
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.STOP))
            for (attempt in 0 until 200) {
                if (ContinuousRecordingService.activeCameraId.get() == null) break
                Thread.sleep(100)
            }
            recorder.savePolicy(originalPolicy)
            runOnMainSync { home.finish() }
            check(preferences.edit().putString("layout", previousLayout).commit())
        }
    }

    private fun checkConcurrentImouHome(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val camera = database.cameras().list().single { it.name == "Imou Ranger 2" }
        val cameraId = camera.id
        val recorder = database.recorder()
        val originalPolicy = recorder.policy(cameraId) ?: error("POLICY_NOT_SAVED")
        val originalPreview = database.cameras().preview(cameraId)
        val beforeVideo = recorder.readyCount(cameraId)
        var success = false
        var previewActivity: Activity? = null
        var home: Activity? = null
        try {
            result.putString("concurrentStage", "SETUP")
            database.cameras().savePreview(CameraPreviewEntity(cameraId,
                "/cam/realmonitor?channel=1&subtype=1", camera.updatedUtc,
                "CANDIDATE", null))
            recorder.savePolicy(originalPolicy.copy(mode = "CONTINUOUS",
                videoEnabled = true, segmentSeconds = 30,
                updatedUtc = System.currentTimeMillis()))
            val startedUtc = System.currentTimeMillis()
            targetContext.startForegroundService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.START)
                .putExtra(ContinuousRecordingService.CAMERA_ID, cameraId))
            var sessionReady = false
            for (attempt in 0 until 200) {
                if (ContinuousRecordingService.activeCameraId.get() == cameraId &&
                    recorder.latestSession(cameraId)?.startedUtc?.let { it >= startedUtc } == true) {
                    sessionReady = true
                    break
                }
                Thread.sleep(100)
            }
            check(sessionReady)
            result.putString("concurrentStage", "RECORDER_SESSION_READY")
            check(PhaseZeroLiveActivity.pendingConcurrentCameraId.compareAndSet(null,
                cameraId))
            PhaseZeroLiveActivity.concurrentPreviewVerified.set(false)
            previewActivity = startActivitySync(Intent(targetContext,
                PhaseZeroLiveActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result.putString("concurrentStage", "PREVIEW_ACTIVITY_OPEN")
            for (attempt in 0 until 1500) {
                if (PhaseZeroLiveActivity.concurrentPreviewVerified.get()) break
                if (ContinuousRecordingService.activeCameraId.get() != cameraId) break
                Thread.sleep(100)
            }
            result.putString("concurrentPreviewFrameRendered",
                PhaseZeroLiveActivity.concurrentPreviewFrameRendered.get().toString())
            result.putString("concurrentRecorderStillActive",
                (ContinuousRecordingService.activeCameraId.get() == cameraId).toString())
            result.putString("concurrentVideoCountAdvanced",
                (recorder.readyCount(cameraId) > beforeVideo).toString())
            check(PhaseZeroLiveActivity.concurrentPreviewVerified.get())
            result.putString("concurrentStage", "PREVIEW_VERIFIED")
            check(database.cameras().preview(cameraId)?.state == "VERIFIED_CONCURRENT")
            check(recorder.readyCount(cameraId) > beforeVideo)
            val afterVerification = recorder.readyCount(cameraId)
            runOnMainSync { previewActivity?.finish() }
            HomeLiveTile.firstFrameCameraId = null
            home = startActivitySync(Intent(targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            for (attempt in 0 until 450) {
                if (HomeLiveTile.firstFrameCameraId == cameraId) break
                Thread.sleep(100)
            }
            check(HomeLiveTile.firstFrameCameraId == cameraId)
            result.putString("concurrentStage", "HOME_FRAME")
            result.putString("concurrentHomeGridFrame", "true")
            for (attempt in 0 until 700) {
                if (recorder.readyCount(cameraId) > afterVerification) break
                if (ContinuousRecordingService.activeCameraId.get() != cameraId) break
                Thread.sleep(100)
            }
            check(recorder.readyCount(cameraId) > afterVerification)
            check(ContinuousRecordingService.activeCameraId.get() == cameraId)
            result.putString("concurrentHomeVideoAdvanced", "true")
            result.putString("concurrentStage", "HOME_VIDEO_ADVANCED")
            success = true
        } finally {
            runOnMainSync {
                home?.finish()
                previewActivity?.finish()
            }
            PhaseZeroLiveActivity.pendingConcurrentCameraId.compareAndSet(cameraId,
                null)
            targetContext.startService(Intent(targetContext,
                ContinuousRecordingService::class.java)
                .setAction(ContinuousRecordingService.STOP))
            for (attempt in 0 until 200) {
                if (ContinuousRecordingService.activeCameraId.get() == null) break
                Thread.sleep(100)
            }
            recorder.savePolicy(originalPolicy)
            if (!success) {
                if (originalPreview == null) database.cameras().clearPreview(cameraId)
                else database.cameras().savePreview(originalPreview)
            }
        }
    }

    private fun checkExistingImouThumbnail() {
        val database = ANvrDatabase.get(targetContext)
        val cameraId = database.cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val imageId = database.snapshots().readyPage(cameraId, null, null, 1)
            .single().id
        SnapshotThumbnailView.lastRenderedImageId = null
        var thumbnail: SnapshotThumbnailView? = null
        runOnMainSync {
            thumbnail = SnapshotThumbnailView(targetContext, cameraId, imageId)
        }
        try {
            for (attempt in 0 until 100) {
                if (SnapshotThumbnailView.lastRenderedImageId == imageId) break
                Thread.sleep(100)
            }
            check(SnapshotThumbnailView.lastRenderedImageId == imageId)
            check(!MediaLeaseRegistry.leased(imageId))
        } finally {
            runOnMainSync { thumbnail?.dispose() }
        }
    }

    private fun findAccessible(node: AccessibilityNodeInfo?, label: String):
        AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.contentDescription?.toString()?.contains(label) == true) return node
        for (index in 0 until node.childCount) {
            findAccessible(node.getChild(index), label)?.let { return it }
        }
        return null
    }

    private fun findZoomView(view: View): ZoomableSnapshotImageView? {
        if (view is ZoomableSnapshotImageView) return view
        if (view is ViewGroup) for (index in 0 until view.childCount) {
            findZoomView(view.getChildAt(index))?.let { return it }
        }
        return null
    }

    private fun clickAccessible(label: String) {
        for (attempt in 0 until 100) {
            val node = findAccessible(uiAutomation.rootInActiveWindow, label)
            if (node != null && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            Thread.sleep(100)
        }
        error("ACCESSIBILITY_ACTION_UNAVAILABLE")
    }

    private fun checkImouThumbnailGallery() {
        val database = ANvrDatabase.get(targetContext)
        val cameraId = database.cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        check(database.snapshots().readyCount(cameraId) > 0)
        SnapshotThumbnailView.lastRenderedImageId = null
        val home = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            clickAccessible("Images\nTab 3 of 4")
            clickAccessible("Imou Ranger 2\nRecorder:")
            for (attempt in 0 until 150) {
                if (SnapshotThumbnailView.lastRenderedImageId != null) break
                Thread.sleep(100)
            }
            val imageId = SnapshotThumbnailView.lastRenderedImageId
            check(imageId != null)
            check(database.snapshots().find(cameraId, imageId)?.state in
                setOf("READY", "RECOVERED"))
            SnapshotViewActivity.verifiedImageRendered.set(false)
            clickAccessible("Open camera image")
            for (attempt in 0 until 100) {
                if (SnapshotViewActivity.verifiedImageRendered.get()) break
                Thread.sleep(100)
            }
            check(SnapshotViewActivity.verifiedImageRendered.get())
        } finally {
            uiAutomation.executeShellCommand("input keyevent 4").close()
            runOnMainSync { home.finish() }
        }
    }

    private fun checkOfflineImouPlayback() {
        val connectivity = targetContext.getSystemService(ConnectivityManager::class.java)
        check(connectivity.allNetworks.none { network ->
            connectivity.getNetworkCapabilities(network)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        })
        val database = ANvrDatabase.get(targetContext)
        val matches = database.cameras().list().filter { it.name == "Imou Ranger 2" }
        check(matches.size == 1)
        val cameraId = matches.single().id
        val clip = database.recorder().readySegmentsPage(cameraId, null, null, 100)
            .firstOrNull { it.durationMs != null && it.durationMs in 25_000L..40_000L }
        if (clip == null) throw OfflineCheckFailure("NO_25_40_SECOND_CLIP")
        val activity = startActivitySync(Intent(targetContext,
            ContinuousPlaybackActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContinuousPlaybackActivity.CAMERA_ID, cameraId)
            .putExtra(ContinuousPlaybackActivity.SEGMENT_ID, clip.id))
        var started = false
        var completed = false
        var controlsChecked = false
        try {
            for (attempt in 0 until 180) {
                val state = playbackState(activity)
                if (state == "Playback started") started = true
                if (started && !controlsChecked) {
                    runOnMainSync {
                        val content = activity.findViewById<ViewGroup>(android.R.id.content)
                        val layout = content.getChildAt(0) as LinearLayout
                        val seek = layout.getChildAt(4) as SeekBar
                        val pause = layout.getChildAt(5) as Button
                        if (!seek.isEnabled || seek.max <= 0)
                            throw OfflineCheckFailure("SEEK_CONTROL_NOT_READY")
                        pause.performClick()
                        if ((layout.getChildAt(1) as TextView).text.toString() !=
                            "Playback paused") throw OfflineCheckFailure("PAUSE_NOT_CONFIRMED")
                        pause.performClick()
                        if ((layout.getChildAt(1) as TextView).text.toString() !=
                            "Playback resumed") throw OfflineCheckFailure("RESUME_NOT_CONFIRMED")
                    }
                    controlsChecked = true
                }
                if (state == "Playback completed") {
                    completed = true
                    break
                }
                if (state == "Playback failed")
                    throw OfflineCheckFailure("PLAYER_FAILED")
                if (state == "Recording unavailable")
                    throw OfflineCheckFailure("SEGMENT_UNAVAILABLE")
                Thread.sleep(250)
            }
            if (!started) throw OfflineCheckFailure("PLAYBACK_NOT_STARTED")
            if (!controlsChecked) throw OfflineCheckFailure("CONTROLS_NOT_CHECKED")
            if (!completed) throw OfflineCheckFailure("PLAYBACK_NOT_COMPLETED")
        } finally {
            runOnMainSync { activity.finish() }
        }
    }

    private fun checkImouPlaybackSeek(result: Bundle) {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val cameraId = database.cameras().list()
            .single { it.name == "Imou Ranger 2" }.id
        val clip = database.recorder().readySegmentsPage(cameraId, null, null, 100)
            .firstOrNull { it.durationMs != null && it.durationMs in 25_000L..40_000L }
            ?: error("NO_SUITABLE_CLIP")
        val activity = startActivitySync(Intent(targetContext,
            ContinuousPlaybackActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContinuousPlaybackActivity.CAMERA_ID, cameraId)
            .putExtra(ContinuousPlaybackActivity.SEGMENT_ID, clip.id))
        try {
            runOnMainSync { activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            result.putString("seekStage", "PLAYER_OPEN")
            var started = false
            for (attempt in 0 until 120) {
                val state = playbackState(activity)
                if (state == "Playback started") { started = true; break }
                if (state in setOf("Playback failed", "Recording unavailable")) break
                Thread.sleep(100)
            }
            check(started)
            result.putString("seekStage", "PLAYING")
            val coords = IntArray(4)
            var maximum = 0
            runOnMainSync {
                val layout = activity.findViewById<ViewGroup>(android.R.id.content)
                    .getChildAt(0) as LinearLayout
                val bar = layout.getChildAt(4) as SeekBar
                check(bar.isEnabled && bar.max >= 25_000)
                val origin = IntArray(2)
                bar.getLocationOnScreen(origin)
                coords[0] = origin[0] + bar.paddingLeft + 4
                coords[1] = origin[1] + bar.height / 2
                coords[2] = origin[0] + (bar.width * 7 / 10)
                coords[3] = coords[1]
                maximum = bar.max
            }
            uiAutomation.executeShellCommand("input swipe ${coords[0]} ${coords[1]} " +
                "${coords[2]} ${coords[3]} 350").close()
            result.putString("seekStage", "GESTURE_SENT")
            var seekCompleted = false
            for (attempt in 0 until 150) {
                if (playbackState(activity) == "Seek completed") {
                    seekCompleted = true
                    break
                }
                Thread.sleep(100)
            }
            check(seekCompleted)
            result.putString("seekStage", "SEEK_COMPLETED")
            var position = 0
            runOnMainSync {
                val layout = activity.findViewById<ViewGroup>(android.R.id.content)
                    .getChildAt(0) as LinearLayout
                position = (layout.getChildAt(4) as SeekBar).progress
            }
            check(position >= maximum / 2)
            var completed = false
            for (attempt in 0 until 300) {
                if (playbackState(activity) == "Playback completed") {
                    completed = true
                    break
                }
                Thread.sleep(100)
            }
            check(completed)
            result.putString("seekStage", "PLAYBACK_COMPLETED")
        } finally {
            runOnMainSync { activity.finish() }
        }
    }

    private fun playbackState(activity: Activity): String {
        var state = ""
        runOnMainSync {
            val content = activity.findViewById<ViewGroup>(android.R.id.content)
            val layout = content.getChildAt(0) as? LinearLayout
            state = (layout?.getChildAt(1) as? TextView)?.text?.toString() ?: ""
        }
        return state
    }

    private fun checkSavedImouLive() {
        check(ContinuousRecordingService.activeCameraId.get() == null)
        val database = ANvrDatabase.get(targetContext)
        val matches = database.cameras().list().filter { it.name == "Imou Ranger 2" }
        check(matches.size == 1)
        val cameraId = matches.single().id
        PhaseZeroLiveActivity.savedFirstFrameRendered.set(false)
        check(PhaseZeroLiveActivity.pendingSavedCameraId.compareAndSet(null, cameraId))
        var liveActivity: Activity? = null
        try {
            liveActivity = startActivitySync(Intent(targetContext,
                PhaseZeroLiveActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            for (attempt in 0 until 100) {
                if (PhaseZeroLiveActivity.savedFirstFrameRendered.get()) break
                Thread.sleep(250)
            }
            check(PhaseZeroLiveActivity.savedFirstFrameRendered.get())
            var observed: CameraCapabilityEntity? = null
            for (attempt in 0 until 40) {
                observed = database.cameras().capability(cameraId)
                if (observed != null) break
                Thread.sleep(100)
            }
            check(observed?.mainOk == true)
            check(observed.width > 0 && observed.height > 0)
            check(observed.connectionUpdatedUtc == matches.single().updatedUtc)
        } finally {
            PhaseZeroLiveActivity.pendingSavedCameraId.compareAndSet(cameraId, null)
            liveActivity?.let { activity -> runOnMainSync { activity.finish() } }
        }
    }

    private fun checkImouReconnectGap() {
        val database = ANvrDatabase.get(targetContext)
        val matches = database.cameras().list().filter { it.name == "Imou Ranger 2" }
        check(matches.size == 1)
        check(database.recorder().gapsPage(matches.single().id, null, null, 100)
            .any { it.reason == "RECONNECT" && it.endUtc != null })
    }

    private fun checkSavedImouPolicy() {
        val database = ANvrDatabase.get(targetContext)
        val matches = database.cameras().list().filter { it.name == "Imou Ranger 2" }
        check(matches.size == 1)
        val policy = checkNotNull(database.recorder().policy(matches.single().id))
        check(policy.segmentSeconds == 60)
        check(policy.mode == "CONTINUOUS")
        check(policy.quotaBytes == 1024L * 1024 * 1024)
        check(policy.retentionDays == null)
    }

    private fun checkCameraArchiveSynthetic() {
        val database = Room.inMemoryDatabaseBuilder(targetContext,
            ANvrDatabase::class.java).build()
        val root = File(targetContext.cacheDir, "archive-selftest-${UUID.randomUUID()}")
        check(root.mkdirs())
        val cameraId = UUID.randomUUID().toString()
        val interruptedId = UUID.randomUUID().toString()
        val credentials = CameraCredentialStore(targetContext)
        try {
            check(credentials.save(cameraId, byteArrayOf(1, 2, 3)))
            val camera = CameraEntity(cameraId, "Archive fixture", "192.168.0.2",
                554, "/synthetic", "fixture", cameraId, "MAIN", false,
                1, 1, true)
            database.cameras().insert(camera)
            val segment = addSyntheticSegment(root, database.recorder(), cameraId,
                1_800_000_000_000, false)
            check(CameraArchiveCoordinator.archive(database, credentials, cameraId,
                1_800_000_100_000) == "ARCHIVED")
            val archived = database.cameras().find(cameraId)!!
            check(!archived.enabled && archived.archivedUtc == 1_800_000_100_000L)
            check(archived.host.isEmpty() && archived.port == 0 &&
                archived.path.isEmpty() && archived.username.isEmpty() &&
                archived.credentialRef == null && credentials.load(cameraId) == null)
            check(database.recorder().segment(cameraId, segment.id)?.id == segment.id)
            check(File(root, segment.relativePath).isFile)
            check(database.cameras().updateNameAndEnabled(cameraId, "Changed", true,
                1_800_000_200_000) == 0)
            check(database.cameras().updateConnection(cameraId, "192.168.0.3",
                554, "/changed", "user", cameraId, 1_800_000_200_000) == 0)
            check(CameraArchiveCoordinator.archive(database, credentials, cameraId,
                1_800_000_300_000) == "ARCHIVED")
            check(database.cameras().find(cameraId)?.archivedUtc == 1_800_000_100_000L)
            check(credentials.save(interruptedId, byteArrayOf(4, 5, 6)))
            database.cameras().insert(camera.copy(id = interruptedId,
                credentialRef = interruptedId))
            check(database.cameras().markArchived(interruptedId,
                1_800_000_400_000) == 1)
            check(CameraArchiveCoordinator.reconcileArchived(database, credentials))
            val repaired = database.cameras().find(interruptedId)!!
            check(repaired.archivedUtc == 1_800_000_400_000L &&
                repaired.credentialRef == null && repaired.host.isEmpty() &&
                credentials.load(interruptedId) == null)
        } finally {
            credentials.delete(cameraId)
            credentials.delete(interruptedId)
            database.close()
            root.deleteRecursively()
        }
    }

    private fun checkArchivedMediaCleanupSynthetic() {
        val database = Room.inMemoryDatabaseBuilder(targetContext,
            ANvrDatabase::class.java).build()
        val root = File(targetContext.cacheDir, "archive-media-selftest-${UUID.randomUUID()}")
        check(root.mkdirs())
        val cameraId = UUID.randomUUID().toString()
        val otherId = UUID.randomUUID().toString()
        var leasedId: String? = null
        try {
            database.cameras().insert(CameraEntity(cameraId, "Archived fixture", "", 0,
                "", "", null, "MAIN", false, 1, 1, true))
            database.cameras().insert(CameraEntity(otherId, "Other fixture", "", 0,
                "", "", null, "MAIN", false, 1, 1, true))
            val removable = addSyntheticSegment(root, database.recorder(), cameraId,
                1_800_000_000_000, false)
            val pinned = addSyntheticSegment(root, database.recorder(), cameraId,
                1_800_000_100_000, true)
            val leased = addSyntheticSegment(root, database.recorder(), cameraId,
                1_800_000_200_000, false)
            leasedId = leased.id
            MediaLeaseRegistry.acquire(leased.id)
            val other = addSyntheticSegment(root, database.recorder(), otherId,
                1_800_000_300_000, false)
            val imageId = UUID.randomUUID().toString()
            val imagePath = "media/v1/$cameraId/image/2027/01/01/" +
                "1800000000000_$imageId.jpg"
            val imageFile = File(root, imagePath)
            check(imageFile.parentFile!!.mkdirs())
            imageFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            database.snapshots().insert(SnapshotEntity(imageId, cameraId, null,
                imagePath, "READY", 1_800_000_000_000, 4, 2, 2,
                false, "LIVE_RTSP", 1_800_000_000_000, null))
            val unknown = File(root, "media/v1/$cameraId/video/2027/01/01/unknown.mkv")
            check(unknown.parentFile!!.mkdirs())
            unknown.writeBytes(byteArrayOf(9))
            check(ArchivedMediaCleanup.run(database, root, cameraId) == null)
            check(database.cameras().markArchived(cameraId, 1_800_000_400_000) == 1)
            val first = ArchivedMediaCleanup.run(database, root, cameraId)!!
            check(first.deletedVideo == 1 && first.deletedImages == 1 &&
                first.remainingVideo == 2 && first.remainingImages == 0 &&
                !first.eligibleCleared)
            check(!File(root, removable.relativePath).exists() && !imageFile.exists())
            check(File(root, pinned.relativePath).isFile &&
                File(root, leased.relativePath).isFile &&
                File(root, other.relativePath).isFile && unknown.isFile)
            MediaLeaseRegistry.release(leased.id)
            leasedId = null
            val second = ArchivedMediaCleanup.run(database, root, cameraId)!!
            check(second.deletedVideo == 1 && second.remainingVideo == 1 &&
                !second.eligibleCleared)
            check(File(root, pinned.relativePath).isFile &&
                File(root, other.relativePath).isFile && unknown.isFile)
            val interrupted = addSyntheticSegment(root, database.recorder(), cameraId,
                1_800_000_500_000, false)
            check(database.recorder().markDeleting(cameraId, interrupted.id) == 1)
            val recovered = ArchivedMediaCleanup.run(database, root, cameraId)!!
            check(recovered.deletedVideo == 1 && recovered.remainingVideo == 1)
            check(database.recorder().segment(cameraId, interrupted.id)?.state == "DELETED")
            check(!File(root, interrupted.relativePath).exists() &&
                File(root, pinned.relativePath).isFile && unknown.isFile)
            val operationId = ArchivedMediaOperation.begin(database, cameraId)!!
            val blocked = ArchivedMediaOperation.run(database, root, cameraId,
                operationId)!!
            check(blocked.state == "BLOCKED" && blocked.remainingVideo == 1 &&
                blocked.unknownFiles == 1 && blocked.remainingFiles == 2)
            check(ArchivedMediaOperation.begin(database, cameraId) == operationId)
            check(database.mediaCleanup().update(cameraId, operationId, "RUNNING",
                System.currentTimeMillis(), blocked.deletedVideo, blocked.deletedImages,
                blocked.remainingVideo, blocked.remainingImages, blocked.remainingFiles,
                blocked.unknownFiles, blocked.inventoryTruncated, null) == 1)
            ArchivedMediaOperation.resumeInterrupted(database, root)
            check(database.mediaCleanup().find(cameraId, operationId)?.state == "BLOCKED")
            ArchivedMediaOperation.recordFailure(database, cameraId, operationId)
            check(database.mediaCleanup().find(cameraId, operationId)
                ?.lastErrorCode == "CLEANUP_FAILED")
            val durableName = "archive-op-selftest-${UUID.randomUUID()}.db"
            val durableId = UUID.randomUUID().toString()
            try {
                val firstDb = Room.databaseBuilder(targetContext,
                    ANvrDatabase::class.java, durableName).build()
                val durableOperation: String
                try {
                    firstDb.cameras().insert(CameraEntity(durableId, "Durable fixture",
                        "", 0, "", "", null, "MAIN", false, 1, 1, false,
                        1_800_000_000_000))
                    durableOperation = ArchivedMediaOperation.begin(firstDb, durableId)!!
                    val pending = firstDb.mediaCleanup().find(durableId,
                        durableOperation)!!
                    check(firstDb.mediaCleanup().update(durableId, durableOperation,
                        "RUNNING", System.currentTimeMillis(), pending.deletedVideo,
                        pending.deletedImages, 0, 0, 0, 0, false, null) == 1)
                } finally { firstDb.close() }
                val reopened = Room.databaseBuilder(targetContext,
                    ANvrDatabase::class.java, durableName).build()
                try {
                    ArchivedMediaOperation.resumeInterrupted(reopened, root)
                    check(reopened.mediaCleanup().find(durableId,
                        durableOperation)?.state == "COMPLETED")
                } finally { reopened.close() }
            } finally { targetContext.deleteDatabase(durableName) }
        } finally {
            leasedId?.let { MediaLeaseRegistry.release(it) }
            database.close()
            root.deleteRecursively()
        }
    }

    private fun checkRetention() {
        val root = File(targetContext.cacheDir, "retention-selftest-${UUID.randomUUID()}")
        check(root.mkdirs())
        val database = Room.inMemoryDatabaseBuilder(targetContext,
            ANvrDatabase::class.java).build()
        try {
            val dao = database.recorder()
            val cameraId = UUID.randomUUID().toString()
            database.cameras().insert(CameraEntity(cameraId, "Fixture", "", 0, "",
                "", null, "MAIN", false, 1, 1, true))
            val imageId = UUID.randomUUID().toString()
            val imagePartPath = "media/v1/$cameraId/image/2027/01/15/" +
                "1800000000000_$imageId.jpg.part"
            val imagePart = File(root, imagePartPath)
            check(imagePart.parentFile!!.mkdirs())
            val syntheticImage = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            try {
                syntheticImage.eraseColor(0xff336699.toInt())
                imagePart.outputStream().use { output ->
                    check(syntheticImage.compress(Bitmap.CompressFormat.JPEG, 80, output))
                }
            } finally { syntheticImage.recycle() }
            val images = database.snapshots()
            images.insert(SnapshotEntity(imageId, cameraId, null, imagePartPath,
                "WRITING", 1_800_000_000_000, 0, 0, 0, false,
                "LIVE_RTSP", 1_800_000_000_000, null))
            check(images.finalizing(cameraId, imageId, 1_800_000_000_000,
                imagePart.length(), 8, 8) == 1)
            check(SnapshotRecovery.reconcile(cameraId, root, images))
            check(images.find(cameraId, imageId)?.state == "RECOVERED")
            val misplacedPath = "../../media/v1/$cameraId/image/2027/01/15/" +
                "1800000000000_$imageId.jpg"
            check(images.repairPath(cameraId, imageId,
                images.find(cameraId, imageId)!!.relativePath, misplacedPath) == 1)
            check(SnapshotRecovery.repairReadyPaths(cameraId, root, images))
            check(images.find(cameraId, imageId)?.relativePath ==
                imagePartPath.removeSuffix(".part"))
            check(images.readyPage(cameraId, null, null, 10).single().id == imageId)
            check(images.readyPageFiltered(cameraId, 1_800_000_000_000,
                1_800_000_000_001, null, null, 10).single().id == imageId)
            check(images.readyPageFiltered(cameraId, 1_800_000_000_001,
                1_800_000_000_002, null, null, 10).isEmpty())
            check(images.readyPage(UUID.randomUUID().toString(),
                null, null, 10).isEmpty())
            check(!imagePart.exists())
            check(images.setPinned(UUID.randomUUID().toString(), imageId, true) == 0)
            check(images.setPinned(cameraId, imageId, true) == 1)
            check(images.markDeleting(cameraId, imageId) == 0)
            check(images.setPinned(cameraId, imageId, false) == 1)
            check(images.markDeleting(UUID.randomUUID().toString(), imageId) == 0)
            check(images.markDeleting(cameraId, imageId) == 1)
            MediaLeaseRegistry.acquire(imageId)
            check(!SnapshotRecovery.finishDeleting(cameraId, root, images,
                images.find(cameraId, imageId)!!))
            MediaLeaseRegistry.release(imageId)
            check(SnapshotRecovery.reconcileDeleting(cameraId, root, images))
            check(images.find(cameraId, imageId)?.state == "DELETED")
            check(!File(root, imagePartPath.removeSuffix(".part")).exists())
            check(images.readyPage(cameraId, null, null, 10).isEmpty())
            val interruptedId = UUID.randomUUID().toString()
            val interruptedPath = "media/v1/$cameraId/image/2027/01/15/" +
                "1800000000001_$interruptedId.jpg.part"
            val interruptedFile = File(root, interruptedPath)
            interruptedFile.writeBytes(byteArrayOf(1, 2, 3))
            images.insert(SnapshotEntity(interruptedId, cameraId, null,
                interruptedPath, "WRITING", 1_800_000_000_001, 0, 0, 0,
                false, "LIVE_RTSP", 1_800_000_000_001, null))
            check(SnapshotRecovery.reconcile(cameraId, root, images))
            check(images.find(cameraId, interruptedId)?.state == "QUARANTINED")
            check(interruptedFile.exists())
            val imageRetentionCamera = UUID.randomUUID().toString()
            database.cameras().insert(CameraEntity(imageRetentionCamera,
                "Image retention fixture", "", 0, "", "", null,
                "MAIN", false, 1, 1, true))
            fun addImage(ordinal: Int, pinned: Boolean,
                reason: String = "UNKNOWN"): SnapshotEntity {
                val id = UUID.randomUUID().toString()
                val utc = 1_800_000_100_000L + ordinal
                val path = "media/v1/$imageRetentionCamera/image/2027/01/15/" +
                    "${utc}_$id.jpg"
                val file = File(root, path)
                check(file.parentFile!!.isDirectory || file.parentFile!!.mkdirs())
                val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(0xff336699.toInt())
                    file.outputStream().use { output ->
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 80, output))
                    }
                } finally { bitmap.recycle() }
                return SnapshotEntity(id, imageRetentionCamera, null, path,
                    "READY", utc, file.length(), 8, 8, pinned,
                    "SYNTHETIC", utc, null, reason).also { images.insert(it) }
            }
            val imageCandidate = addImage(1, false)
            val imagePinned = addImage(2, true)
            val imageQuota = 64L * 1024 * 1024 + imagePinned.byteSize
            MediaLeaseRegistry.acquire(imageCandidate.id)
            try {
                check(!RetentionCoordinator.enforce(imageRetentionCamera, root, dao,
                    imageQuota, null, cancelled = { false }, snapshotDao = images))
                check(images.find(imageRetentionCamera, imageCandidate.id)?.state == "READY")
            } finally { MediaLeaseRegistry.release(imageCandidate.id) }
            check(RetentionCoordinator.enforce(imageRetentionCamera, root, dao,
                imageQuota, null, cancelled = { false }, snapshotDao = images))
            check(images.find(imageRetentionCamera, imageCandidate.id)?.state == "DELETED")
            check(images.find(imageRetentionCamera, imagePinned.id)?.state == "READY")
            check(!File(root, imageCandidate.relativePath).exists())
            check(File(root, imagePinned.relativePath).isFile)
            val imageExpired = addImage(3, false)
            check(RetentionCoordinator.enforce(imageRetentionCamera, root, dao,
                64L * 1024 * 1024 + 10L * 1024 * 1024, null,
                retentionDays = 1, nowUtc = imageExpired.capturedUtc + 2L * 86_400_000,
                cancelled = { false }, snapshotDao = images))
            check(images.find(imageRetentionCamera, imageExpired.id)?.state == "DELETED")
            check(images.find(imageRetentionCamera, imagePinned.id)?.state == "READY")
            val manualImage = addImage(4, false, "MANUAL")
            val intervalImage = addImage(5, false, "INTERVAL")
            check(images.readyPageByReason(imageRetentionCamera, "MANUAL", null,
                null, 50).single().id == manualImage.id)
            check(images.readyPageByReason(imageRetentionCamera, "INTERVAL", null,
                null, 50).single().id == intervalImage.id)
            check(images.readyPageFilteredByReason(imageRetentionCamera,
                manualImage.capturedUtc, intervalImage.capturedUtc + 1,
                "MANUAL", null, null, 50).single().id == manualImage.id)
            check(images.readyPageByReason(cameraId, "MANUAL", null,
                null, 50).isEmpty())
            dao.savePolicy(RecorderPolicyEntity(cameraId, 60,
                1024L * 1024 * 1024, 2L * 1024 * 1024 * 1024,
                null, 1, "OFF"))
            check(dao.policy(cameraId)?.mode == "OFF")
            check(SnapshotIntervalPolicy.valid(null))
            check(SnapshotIntervalPolicy.valid(10) &&
                SnapshotIntervalPolicy.valid(30) &&
                SnapshotIntervalPolicy.valid(60) &&
                SnapshotIntervalPolicy.valid(300))
            check(!SnapshotIntervalPolicy.valid(1))
            dao.savePolicy(dao.policy(cameraId)!!.copy(snapshotIntervalSeconds = 10))
            check(dao.policy(cameraId)?.snapshotIntervalSeconds == 10)
            check(CaptureModePolicy.continuousStartError("OFF") == "POLICY_OFF")
            check(CaptureModePolicy.continuousStartError("CONTINUOUS") == null)
            check(!CaptureModePolicy.canSave("CAMERA_EVENT"))
            check(CaptureModePolicy.continuousStartError("CAMERA_EVENT") ==
                "EVENT_RECORDING_UNAVAILABLE")
            val configured = dao.policy(cameraId)!!.copy(mode = "CONTINUOUS")
            check(CaptureModePolicy.continuousStartError(configured) == null)
            check(CaptureModePolicy.continuousStartError(configured.copy(
                videoEnabled = false, imageEnabled = false)) == "NO_AUTOMATIC_OUTPUT")
            check(CaptureModePolicy.continuousStartError(configured.copy(
                videoEnabled = false, imageEnabled = true,
                snapshotIntervalSeconds = null)) == "NO_AUTOMATIC_OUTPUT")
            check(CaptureModePolicy.continuousStartError(configured.copy(
                videoEnabled = false, imageEnabled = true,
                snapshotIntervalSeconds = 10)) == null)
            val imageIntent = RecorderIntentEntity(cameraId, true, "CONTINUOUS",
                "IMAGE_ONLY", "synthetic-session", null, null, null, 1)
            check(!CaptureModePolicy.interruptedVideoOutput(imageIntent))
            check(CaptureModePolicy.interruptedVideoOutput(imageIntent.copy(
                state = "WRITING_UNVERIFIED")))
            check(CaptureModePolicy.interruptedVideoOutput(imageIntent.copy(
                state = "RECONNECT_WAIT", lastDurableEndUtc = 2)))
            check(SnapshotZoomPolicy.scale(1f, 2f) == 2f)
            check(SnapshotZoomPolicy.scale(2f, 3f) == 4f)
            check(SnapshotZoomPolicy.scale(2f, 0.1f) == 1f)
            check(SnapshotZoomPolicy.scale(2f, Float.NaN) == 2f)
            check(SnapshotZoomPolicy.translation(500f, 200, 2f) == 100f)
            val oldest = addSyntheticSegment(root, dao, cameraId, 1, false)
            val pinned = addSyntheticSegment(root, dao, cameraId, 2, true)
            val leased = addSyntheticSegment(root, dao, cameraId, 3, false)
            val newest = addSyntheticSegment(root, dao, cameraId, 4, false)
            val firstGap = RecordingGapEntity(UUID.randomUUID().toString(),
                cameraId, "synthetic-session", 10, 20, "RECONNECT", "RECEIPT_TIME")
            val secondGap = RecordingGapEntity(UUID.randomUUID().toString(),
                cameraId, "synthetic-session", 30, 40, "SOURCE_DISCONTINUITY",
                "SOURCE_DTS")
            dao.insertGap(firstGap)
            dao.insertGap(secondGap)
            check(dao.reconnectGapCount(cameraId, "synthetic-session") == 1)
            check(dao.gapsPage(cameraId, null, null, 1).single().id == secondGap.id)
            check(dao.gapsPage(cameraId, secondGap.startUtc, secondGap.id,
                1).single().id == firstGap.id)
            check(dao.gapsPage(UUID.randomUUID().toString(), null, null, 1).isEmpty())
            check(database.cameras().updateNameAndEnabled(cameraId,
                "Renamed fixture", false, 2) == 1)
            check(database.cameras().find(cameraId)?.name == "Renamed fixture")
            check(database.cameras().find(cameraId)?.enabled == false)
            check(database.cameras().find(cameraId)?.id == cameraId)
            val replacementRef = UUID.randomUUID().toString()
            check(database.cameras().updateConnection(cameraId, "10.0.0.2", 554,
                "/fixture", "fixture", replacementRef, 3) == 1)
            check(database.cameras().find(cameraId)?.credentialRef == replacementRef)
            check(database.cameras().find(cameraId)?.id == cameraId)
            database.cameras().saveCapability(CameraCapabilityEntity(cameraId,
                4, 3, "H264", 1280, 720, null, true))
            check(database.cameras().capability(cameraId)?.width == 1280)
            check(database.cameras().clearCapability(cameraId) == 1)
            check(database.cameras().capability(cameraId) == null)
            val candidate = CameraPreviewEntity(cameraId, "/preview", 3,
                "CANDIDATE", null)
            database.cameras().savePreview(candidate)
            check(database.cameras().preview(cameraId) == candidate)
            check(database.cameras().markPreviewVerified(
                UUID.randomUUID().toString(), "/preview", 3, 4) == 0)
            check(database.cameras().markPreviewVerified(cameraId, "/other", 3, 4) == 0)
            check(database.cameras().markPreviewVerified(cameraId, "/preview", 2, 4) == 0)
            check(database.cameras().markPreviewVerified(cameraId, "/preview", 3, 4) == 1)
            check(database.cameras().preview(cameraId)?.state == "VERIFIED_CONCURRENT")
            check(database.cameras().clearPreview(cameraId) == 1)
            check(database.cameras().preview(cameraId) == null)
            check(dao.readySegmentsPage(cameraId, null, null, 10).isNotEmpty())
            val firstPage = dao.readySegmentsPage(cameraId, null, null, 2)
            check(firstPage.map { it.id } == listOf(newest.id, leased.id))
            val secondPage = dao.readySegmentsPage(cameraId,
                firstPage.last().startUtc, firstPage.last().id, 2)
            check(secondPage.map { it.id } == listOf(pinned.id, oldest.id))
            check(dao.readySegmentsInWindow(cameraId, 30_001, 30_003,
                null, null, 10).map { it.id } == listOf(newest.id, leased.id, pinned.id))
            check(dao.readySegmentsInWindow(UUID.randomUUID().toString(),
                30_001, 30_003, null, null, 10).isEmpty())
            check(dao.readySegmentsInWindow(cameraId, 30_001, 30_003,
                null, null, 2).map { it.id } == listOf(newest.id, leased.id))
            val quota = 64L * 1024 * 1024 + 150
            MediaLeaseRegistry.acquire(leased.id)
            try {
                check(!RetentionCoordinator.enforce(cameraId, root, dao,
                    quota, null) { false })
                check(dao.segment(cameraId, oldest.id)?.state == "DELETED")
                check(dao.segment(cameraId, newest.id)?.state == "DELETED")
                check(dao.segment(cameraId, pinned.id)?.state == "READY")
                check(dao.segment(cameraId, leased.id)?.state == "READY")
                check(File(root, pinned.relativePath).isFile)
                check(File(root, leased.relativePath).isFile)
            } finally {
                MediaLeaseRegistry.release(leased.id)
            }
            check(RetentionCoordinator.enforce(cameraId, root, dao,
                quota, null) { false })
            check(dao.segment(cameraId, leased.id)?.state == "DELETED")
            check(dao.segment(cameraId, pinned.id)?.state == "READY")

            val cancelledCamera = UUID.randomUUID().toString()
            val cancelled = addSyntheticSegment(root, dao, cancelledCamera, 1, false)
            check(!RetentionCoordinator.enforce(cancelledCamera, root, dao,
                quota - 150, null) { true })
            check(dao.segment(cancelledCamera, cancelled.id)?.state == "READY")
            check(File(root, cancelled.relativePath).isFile)

            val deletingCamera = UUID.randomUUID().toString()
            val deleting = addSyntheticSegment(root, dao, deletingCamera, 1, false)
            check(dao.markDeleting(deletingCamera, deleting.id) == 1)
            val deletingRow = dao.segment(deletingCamera, deleting.id)!!
            check(RetentionCoordinator.finishDeleting(deletingCamera, root, dao, deletingRow))
            check(dao.segment(deletingCamera, deleting.id)?.state == "DELETED")
            check(!File(root, deleting.relativePath).exists())

            val ageCamera = UUID.randomUUID().toString()
            val old = addSyntheticSegment(root, dao, ageCamera, 1, false)
            val oldPinned = addSyntheticSegment(root, dao, ageCamera, 2, true)
            val nowUtc = 10L * 86_400_000
            val recent = addSyntheticSegment(root, dao, ageCamera, nowUtc - 5_000, false)
            check(RetentionCoordinator.enforce(ageCamera, root, dao,
                quota + 1_000, null, retentionDays = 1, nowUtc = nowUtc) { false })
            check(dao.segment(ageCamera, old.id)?.state == "DELETED")
            check(dao.segment(ageCamera, oldPinned.id)?.state == "READY")
            check(dao.segment(ageCamera, recent.id)?.state == "READY")

            val pinCamera = UUID.randomUUID().toString()
            val protectedByAction = addSyntheticSegment(root, dao, pinCamera, 1, false)
            check(dao.setPinned(pinCamera, protectedByAction.id, true) == 1)
            check(dao.setPinned(ageCamera, protectedByAction.id, false) == 0)
            check(!RetentionCoordinator.enforce(pinCamera, root, dao,
                quota - 150, null) { false })
            check(dao.segment(pinCamera, protectedByAction.id)?.state == "READY")
            check(dao.setPinned(pinCamera, protectedByAction.id, false) == 1)
            check(RetentionCoordinator.enforce(pinCamera, root, dao,
                quota - 150, null) { false })
            check(dao.segment(pinCamera, protectedByAction.id)?.state == "DELETED")

            val exportCamera = UUID.randomUUID().toString()
            val exported = addSyntheticSegment(root, dao, exportCamera, 1, false)
            val copy = ByteArrayOutputStream()
            check(RecordingExportCopier.copy(File(root, exported.relativePath),
                copy, exported.byteSize) { false })
            check(copy.toByteArray().contentEquals(ByteArray(100) { 0x5a.toByte() }))
            check(!RecordingExportCopier.copy(File(root, exported.relativePath),
                ByteArrayOutputStream(), exported.byteSize + 1) { false })
            check(!RecordingExportCopier.copy(File(root, exported.relativePath),
                ByteArrayOutputStream(), exported.byteSize) { true })

            val credentials = CameraCredentialStore(targetContext)
            val rotationCamera = UUID.randomUUID().toString()
            val oldRef = UUID.randomUUID().toString()
            val abortedRef = UUID.randomUUID().toString()
            val committedRef = UUID.randomUUID().toString()
            try {
                check(credentials.save(oldRef, byteArrayOf(1, 2, 3)))
                check(credentials.stage(rotationCamera, oldRef, abortedRef,
                    byteArrayOf(4, 5, 6)))
                check(credentials.finish(rotationCamera, oldRef))
                check(credentials.load(abortedRef) == null)
                check(credentials.load(oldRef)?.contentEquals(byteArrayOf(1, 2, 3)) == true)
                check(credentials.stage(rotationCamera, oldRef, committedRef,
                    byteArrayOf(7, 8, 9)))
                check(credentials.finish(rotationCamera, committedRef))
                check(credentials.load(oldRef) == null)
                check(credentials.load(committedRef)?.contentEquals(byteArrayOf(7, 8, 9)) == true)
            } finally {
                credentials.finish(rotationCamera, committedRef)
                credentials.delete(oldRef)
                credentials.delete(abortedRef)
                credentials.delete(committedRef)
            }
        } finally {
            database.close()
            root.deleteRecursively()
        }
    }

    private fun addSyntheticSegment(root: File, dao: RecorderDao,
        cameraId: String, order: Long, pinned: Boolean): RecordingSegmentEntity {
        val id = UUID.randomUUID().toString()
        val path = "media/v1/$cameraId/video/2026/12/30/1700000000000_$id.mkv"
        val file = File(root, path)
        check(file.parentFile!!.mkdirs() || file.parentFile!!.isDirectory)
        file.writeBytes(ByteArray(100) { 0x5a.toByte() })
        val row = RecordingSegmentEntity(id, cameraId, "synthetic-session", path,
            "READY", order, order + 30_000, 30_000, 100, "H264", "LIVE_RTSP",
            "UNCERTAIN", pinned, order, null)
        dao.insertSegment(row)
        return row
    }
}
