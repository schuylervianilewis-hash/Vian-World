package com.example.feature.system_hub

import android.os.Bundle
import java.io.File
import java.util.UUID

internal object KnittingCameraSessionState {
    fun restore(state: Bundle?, cacheDir: File, ui: KnittingCameraUiState): File {
        val restored = state?.getString("KNITTING_SESSION_DIRECTORY")?.let(::File)?.takeIf { it.exists() }
        val directory = restored ?: File(cacheDir, "knitting_session_" + UUID.randomUUID().toString()).apply { mkdirs() }
        state?.getStringArrayList("KNITTING_SESSION_FILES")?.map(::File)?.filter { it.exists() }?.let { ui.sessionFiles = it }
        state?.getStringArrayList("KNITTING_SELECTED_PATHS")?.let { ui.selectedPaths = it.toSet() }
        return directory
    }

    fun save(outState: Bundle, sessionDirectory: File?, ui: KnittingCameraUiState) {
        outState.putString("KNITTING_SESSION_DIRECTORY", sessionDirectory?.absolutePath)
        outState.putStringArrayList("KNITTING_SESSION_FILES", ArrayList(ui.sessionFiles.map { it.absolutePath }))
        outState.putStringArrayList("KNITTING_SELECTED_PATHS", ArrayList(ui.selectedPaths))
    }
}
