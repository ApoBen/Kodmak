package com.kodmak.installer.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kodmak.installer.R
import com.kodmak.installer.model.ApkInfo
import com.kodmak.installer.model.InstallOptions
import com.kodmak.installer.model.InstallRelation
import com.kodmak.installer.model.InstallState
import com.kodmak.installer.model.ShizukuStatus
import com.kodmak.installer.shizuku.ShizukuManager
import com.kodmak.installer.util.ApkMetadataReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val shizukuManager = ShizukuManager(application)

    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuManager.status
    val privilegeLabel: StateFlow<String?> = shizukuManager.privilegeLabel

    private val _selectedApk = MutableStateFlow<ApkInfo?>(null)
    val selectedApk: StateFlow<ApkInfo?> = _selectedApk.asStateFlow()

    private val _isLoadingApk = MutableStateFlow(false)
    val isLoadingApk: StateFlow<Boolean> = _isLoadingApk.asStateFlow()

    private val _apkLoadError = MutableStateFlow<String?>(null)
    val apkLoadError: StateFlow<String?> = _apkLoadError.asStateFlow()

    private val _options = MutableStateFlow(InstallOptions())
    val options: StateFlow<InstallOptions> = _options.asStateFlow()

    private val _installState = MutableStateFlow<InstallState>(InstallState.Idle)
    val installState: StateFlow<InstallState> = _installState.asStateFlow()

    private var loadApkJob: Job? = null

    init {
        ApkMetadataReader.clearStagedCache(application)
        shizukuManager.start()
    }

    override fun onCleared() {
        super.onCleared()
        shizukuManager.stop()
        ApkMetadataReader.clearStagedCache(getApplication())
    }

    fun refreshShizuku() {
        shizukuManager.refreshStatus()
    }

    fun requestShizukuPermission() {
        shizukuManager.requestPermission()
    }

    fun loadApk(uri: Uri) {
        if (_installState.value is InstallState.Installing) return

        loadApkJob?.cancel()
        loadApkJob = viewModelScope.launch {
            _isLoadingApk.value = true
            _apkLoadError.value = null
            _installState.value = InstallState.Idle

            val result = withContext(Dispatchers.IO) {
                ApkMetadataReader.read(getApplication(), uri)
            }

            result.onSuccess { info ->
                _selectedApk.value = info
                _options.update { it.copy(allowDowngrade = info.relation == InstallRelation.DOWNGRADE) }
            }.onFailure { err ->
                _selectedApk.value = null
                _apkLoadError.value = err.message ?: getApplication<Application>().getString(R.string.err_apk_read)
            }

            _isLoadingApk.value = false
        }
    }

    fun clearSelectedApk() {
        if (_installState.value is InstallState.Installing) return
        loadApkJob?.cancel()
        _selectedApk.value = null
        _apkLoadError.value = null
        _installState.value = InstallState.Idle
        ApkMetadataReader.clearStagedCache(getApplication())
    }

    fun updateOptions(transform: (InstallOptions) -> InstallOptions) {
        if (_installState.value is InstallState.Installing) return
        _options.update(transform)
    }

    fun installSelectedApk() {
        val apk = _selectedApk.value ?: return
        if (_installState.value is InstallState.Installing) return

        viewModelScope.launch {
            val app = getApplication<Application>()
            val startTime = SystemClock.elapsedRealtime()
            _installState.value = InstallState.Installing(
                bytesWritten = 0L,
                totalBytes = apk.fileSizeBytes,
                phase = app.getString(R.string.phase_streaming)
            )

            val result = withContext(Dispatchers.IO) {
                shizukuManager.installApk(
                    apkInfo = apk,
                    options = _options.value,
                    onProgress = { written, total ->
                        val phase = if (written >= total && total > 0L) {
                            app.getString(R.string.phase_verifying)
                        } else {
                            app.getString(R.string.phase_streaming)
                        }
                        _installState.value = InstallState.Installing(
                            bytesWritten = written,
                            totalBytes = total,
                            phase = phase
                        )
                    }
                )
            }

            val elapsed = SystemClock.elapsedRealtime() - startTime
            _installState.value = if (result.success) {
                ApkMetadataReader.clearStagedCache(app)
                InstallState.Success(
                    packageName = apk.packageName,
                    rawOutput = result.rawOutput,
                    durationMs = elapsed
                )
            } else {
                InstallState.Error(
                    summary = result.friendlyError ?: app.getString(R.string.err_generic),
                    rawOutput = result.rawOutput
                )
            }
        }
    }
}
