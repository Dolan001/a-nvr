package com.example.a_nvr

import android.graphics.BitmapFactory
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Reconcile known JPEG rows only; never delete an unknown or partial image. */
internal object SnapshotRecovery {
    /** Repair only the v8 canonical-root mismatch, using the original generated ID/time. */
    fun repairReadyPaths(cameraId: String, root: File, dao: SnapshotDao): Boolean {
        var beforeUtc: Long? = null
        var beforeId: String? = null
        repeat(20) {
            val page = dao.readyPage(cameraId, beforeUtc, beforeId, 100)
            if (page.isEmpty()) return true
            for (row in page) {
                if (OwnedMediaPathPolicy.imagePath(cameraId, row.relativePath, false))
                    continue
                val day = SimpleDateFormat("yyyy/MM/dd", Locale.ROOT).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.format(Date(row.createdUtc))
                val expected = "media/v1/$cameraId/image/$day/" +
                    "${row.createdUtc}_${row.id}.jpg"
                val candidate = owned(cameraId, root, expected, false)
                if (candidate != null && valid(candidate, row.width, row.height,
                        row.byteSize)) {
                    if (dao.repairPath(cameraId, row.id, row.relativePath,
                            expected) != 1) return false
                } else if (dao.markMissing(cameraId, row.id) != 1) return false
            }
            if (page.size < 100) return true
            beforeUtc = page.last().capturedUtc
            beforeId = page.last().id
        }
        return false
    }
    fun owned(cameraId: String, root: File, path: String, partial: Boolean): File? {
        if (!OwnedMediaPathPolicy.imagePath(cameraId, path, partial)) return null
        val base = File(root, "media/v1/$cameraId/image").canonicalFile
        val raw = File(root, path)
        if (Files.isSymbolicLink(raw.toPath())) return null
        val file = raw.canonicalFile
        return file.takeIf { it.path.startsWith(base.path + File.separator) }
    }

    fun finishDeleting(cameraId: String, root: File, dao: SnapshotDao,
        row: SnapshotEntity): Boolean {
        if (row.state != "DELETING" || row.pinned ||
            MediaLeaseRegistry.leased(row.id)) return false
        val file = owned(cameraId, root, row.relativePath, false) ?: return false
        return try {
            Files.deleteIfExists(file.toPath())
            syncDirectory(file.parentFile!!)
            dao.markDeleted(cameraId, row.id) == 1
        } catch (_: Exception) { false }
    }

    fun reconcileDeleting(cameraId: String, root: File, dao: SnapshotDao): Boolean {
        repeat(20) {
            val rows = dao.deleting(cameraId, 100)
            if (rows.isEmpty()) return true
            for (row in rows) {
                if (!finishDeleting(cameraId, root, dao, row)) return false
            }
        }
        return dao.deleting(cameraId, 1).isEmpty()
    }

    fun valid(file: File, width: Int, height: Int, bytes: Long): Boolean {
        if (!file.isFile || bytes !in 100L..8_388_608L || file.length() != bytes ||
            width !in 2..1280 || height !in 2..2160) return false
        return try {
            RandomAccessFile(file, "r").use { input ->
                if (input.readUnsignedByte() != 0xff ||
                    input.readUnsignedByte() != 0xd8) return false
                input.seek(bytes - 2)
                if (input.readUnsignedByte() != 0xff ||
                    input.readUnsignedByte() != 0xd9) return false
            }
            val image = BitmapFactory.decodeFile(file.absolutePath) ?: return false
            try { image.width == width && image.height == height }
            finally { image.recycle() }
        } catch (_: Exception) { false }
    }

    fun syncDirectory(directory: File) {
        val fd = Os.open(directory.absolutePath, OsConstants.O_RDONLY, 0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }

    fun reconcile(cameraId: String, root: File, dao: SnapshotDao): Boolean {
        repeat(20) {
            val rows = dao.unsettled(cameraId, 100)
            if (rows.isEmpty()) return true
            for (row in rows) {
                val part = owned(cameraId, root, row.relativePath, true)
                if (part == null || row.state == "WRITING") {
                    if (dao.quarantine(cameraId, row.id, "INTERRUPTED_PART") != 1) return false
                    continue
                }
                val final = File(part.path.removeSuffix(".part"))
                if (part.exists() && final.exists()) {
                    if (dao.quarantine(cameraId, row.id, "DUPLICATE_PATHS") != 1) return false
                    continue
                }
                val candidate = if (final.isFile) final else part
                if (!valid(candidate, row.width, row.height, row.byteSize)) {
                    if (dao.quarantine(cameraId, row.id, "RECOVERY_VALIDATION_FAILED") != 1) return false
                    continue
                }
                try {
                    if (candidate == part)
                        Files.move(part.toPath(), final.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    syncDirectory(final.parentFile!!)
                    if (dao.recovered(cameraId, row.id,
                            final.relativeTo(root.canonicalFile).path) != 1)
                        return false
                } catch (_: Exception) {
                    if (dao.quarantine(cameraId, row.id, "RECOVERY_FINALIZE_FAILED") != 1) return false
                }
            }
        }
        return dao.unsettled(cameraId, 1).isEmpty()
    }
}
