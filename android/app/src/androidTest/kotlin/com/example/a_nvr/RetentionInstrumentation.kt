package com.example.a_nvr

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.ViewGroup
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
    private var verifyOfflineImouPlayback = false

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        verifySavedImouPolicy = arguments?.getString("verifySavedImouPolicy") == "true"
        verifyImouReconnectGap = arguments?.getString("verifyImouReconnectGap") == "true"
        verifySavedImouLive = arguments?.getString("verifySavedImouLive") == "true"
        verifyOfflineImouPlayback = arguments?.getString("verifyOfflineImouPlayback") == "true"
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
        finish(if (passed && policyPassed && gapPassed && livePassed && offlinePassed)
            Activity.RESULT_OK else
            Activity.RESULT_CANCELED, result)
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
            dao.savePolicy(RecorderPolicyEntity(cameraId, 60,
                1024L * 1024 * 1024, 2L * 1024 * 1024 * 1024,
                null, 1, "OFF"))
            check(dao.policy(cameraId)?.mode == "OFF")
            check(CaptureModePolicy.continuousStartError("OFF") == "POLICY_OFF")
            check(CaptureModePolicy.continuousStartError("CONTINUOUS") == null)
            check(!CaptureModePolicy.canSave("CAMERA_EVENT"))
            check(CaptureModePolicy.continuousStartError("CAMERA_EVENT") ==
                "EVENT_SOURCE_UNVERIFIED")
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
