package com.example.a_nvr

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import androidx.room.Room
import java.io.File
import java.util.UUID

/** Device-only synthetic retention checks. Uses a private scratch root and in-memory Room. */
class RetentionInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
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
        finish(if (passed) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
    }

    private fun checkRetention() {
        val root = File(targetContext.cacheDir, "retention-selftest-${UUID.randomUUID()}")
        check(root.mkdirs())
        val database = Room.inMemoryDatabaseBuilder(targetContext,
            ANvrDatabase::class.java).build()
        try {
            val dao = database.recorder()
            val cameraId = UUID.randomUUID().toString()
            val oldest = addSyntheticSegment(root, dao, cameraId, 1, false)
            val pinned = addSyntheticSegment(root, dao, cameraId, 2, true)
            val leased = addSyntheticSegment(root, dao, cameraId, 3, false)
            val newest = addSyntheticSegment(root, dao, cameraId, 4, false)
            val firstPage = dao.readySegmentsPage(cameraId, null, null, 2)
            check(firstPage.map { it.id } == listOf(newest.id, leased.id))
            val secondPage = dao.readySegmentsPage(cameraId,
                firstPage.last().startUtc, firstPage.last().id, 2)
            check(secondPage.map { it.id } == listOf(pinned.id, oldest.id))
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
