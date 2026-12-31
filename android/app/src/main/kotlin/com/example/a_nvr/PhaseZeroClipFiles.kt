package com.example.a_nvr

import android.content.Context
import java.io.File

/** Selects only private Phase 0 partial clips; never deletes or renames them. */
internal object PhaseZeroClipFiles {
    fun playable(context: Context, result: String): File? {
        val stored = context.getSharedPreferences("phase0_state", Context.MODE_PRIVATE)
            .getString("verified_clip", null)
        val name = PhaseZeroClipSelection.playableName(result, stored) ?: return null
        val clip = File(File(context.filesDir, "phase0"), name)
        return clip.takeIf { it.isFile }
    }

    fun newest(filesDir: File): File? =
        File(filesDir, "phase0").listFiles()
            ?.filter { it.isFile && it.name.matches(Regex("[0-9a-f-]{36}\\.mkv\\.part")) }
            ?.maxWithOrNull(compareBy<File> { it.lastModified() }.thenBy { it.name })
}
