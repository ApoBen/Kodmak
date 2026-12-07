package com.kodmak.installer.model

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY
}

sealed interface InstallState {
    data object Idle : InstallState
    data class Installing(
        val bytesWritten: Long = 0L,
        val totalBytes: Long = 0L,
        val phase: String = ""
    ) : InstallState {
        val progress: Float?
            get() = if (totalBytes > 0L) {
                (bytesWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class Success(
        val packageName: String,
        val rawOutput: String,
        val durationMs: Long
    ) : InstallState

    data class Error(
        val summary: String,
        val rawOutput: String
    ) : InstallState
}
