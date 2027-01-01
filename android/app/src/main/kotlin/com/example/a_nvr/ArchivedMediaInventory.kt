package com.example.a_nvr

import java.io.File
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/** Counts camera-owned files without opening media or following links. */
internal object ArchivedMediaInventory {
    private const val MAX_FILES = 1_000
    data class Result(val files: Int, val unknown: Int, val truncated: Boolean)

    fun scan(root: File, cameraId: String, videos: RecorderDao,
        images: SnapshotDao): Result {
        if (!CameraSecretEnvelope.isValidCameraId(cameraId))
            return Result(0, 0, true)
        val base = root.toPath()
        var files = 0
        var unknown = 0
        var truncated = false
        for (kind in listOf("video", "image")) {
            val mediaRoot = base.resolve("media/v1/$cameraId/$kind")
            if (!Files.exists(mediaRoot) && !Files.isSymbolicLink(mediaRoot)) continue
            try {
                Files.walkFileTree(mediaRoot, object : SimpleFileVisitor<Path>() {
                    override fun visitFile(file: Path, attributes: BasicFileAttributes)
                        : FileVisitResult {
                        files++
                        val relative = base.relativize(file).toString()
                        val known = attributes.isRegularFile && if (kind == "video")
                            videos.pathCount(cameraId, relative) > 0 else
                            images.pathCount(cameraId, relative) > 0
                        if (!known) unknown++
                        if (files >= MAX_FILES) {
                            truncated = true
                            return FileVisitResult.TERMINATE
                        }
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, error: java.io.IOException)
                        : FileVisitResult {
                        truncated = true
                        return FileVisitResult.TERMINATE
                    }
                })
            } catch (_: Exception) { truncated = true }
            if (truncated) break
        }
        return Result(files, unknown, truncated)
    }
}
