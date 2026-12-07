package com.kodmak.installer.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import com.kodmak.installer.R
import com.kodmak.installer.model.ApkInfo
import com.kodmak.installer.model.InstallOptions
import com.kodmak.installer.model.ShizukuStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

data class InstallResult(
    val success: Boolean,
    val exitCode: Int,
    val rawOutput: String,
    val friendlyError: String? = null
)

class ShizukuManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE_SHIZUKU = 4201
        private const val INSTALL_TIMEOUT_SECONDS = 120L
    }

    private val _status = MutableStateFlow(ShizukuStatus.NOT_RUNNING)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val _privilegeLabel = MutableStateFlow<String?>(null)
    val privilegeLabel: StateFlow<String?> = _privilegeLabel.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        _privilegeLabel.value = null
        _status.value = ShizukuStatus.NOT_RUNNING
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    refreshStatus()
                } else {
                    _status.value = ShizukuStatus.PERMISSION_REQUIRED
                }
            }
        }

    fun start() {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshStatus()
    }

    fun stop() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
    }

    fun isShizukuInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun refreshStatus() {
        if (!Shizuku.pingBinder()) {
            _privilegeLabel.value = null
            _status.value = if (isShizukuInstalled()) {
                ShizukuStatus.NOT_RUNNING
            } else {
                ShizukuStatus.NOT_INSTALLED
            }
            return
        }

        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }

        if (!granted) {
            _privilegeLabel.value = null
            _status.value = ShizukuStatus.PERMISSION_REQUIRED
            return
        }

        val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
        _privilegeLabel.value = when (uid) {
            0 -> "Root (UID 0)"
            2000 -> "ADB / Shell (UID 2000)"
            else -> if (uid >= 0) "UID $uid" else "Shizuku"
        }
        _status.value = ShizukuStatus.READY
    }

    fun requestPermission() {
        if (!Shizuku.pingBinder()) {
            refreshStatus()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            refreshStatus()
        } else {
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
        }
    }

    fun installApk(
        apkInfo: ApkInfo,
        options: InstallOptions,
        onProgress: (written: Long, total: Long) -> Unit
    ): InstallResult {
        val binder = Shizuku.getBinder()
        if (binder == null || !binder.pingBinder()) {
            refreshStatus()
            return InstallResult(
                success = false,
                exitCode = -1,
                rawOutput = "Shizuku binder is not available.",
                friendlyError = context.getString(R.string.err_shizuku_not_ready)
            )
        }

        val (inputStream, exactSize) = openApkStream(apkInfo)
            ?: return InstallResult(
                success = false,
                exitCode = -1,
                rawOutput = "Unable to open APK stream: ${apkInfo.uri}",
                friendlyError = context.getString(R.string.err_apk_open_failed)
            )

        val cmd = buildList {
            add("cmd")
            add("package")
            add("install")
            add("-S")
            add(exactSize.toString())
            options.toPmFlags().forEach { add(it) }
            if (options.customInstallerPackage.isNotBlank()) {
                add("-i")
                add(options.customInstallerPackage.trim())
            }
        }

        var remoteProcess: IRemoteProcess? = null
        return try {
            val shizukuService = IShizukuService.Stub.asInterface(binder)
            remoteProcess = shizukuService.newProcess(cmd.toTypedArray(), null, null)
            val proc = remoteProcess

            val stdoutBuffer = StringBuffer()
            val stderrBuffer = StringBuffer()

            val stdoutThread = Thread { drainPfd(proc.inputStream, stdoutBuffer) }
            val stderrThread = Thread { drainPfd(proc.errorStream, stderrBuffer) }
            stdoutThread.start()
            stderrThread.start()

            // Catch broken-pipe IOException separately so we still collect pm's real stderr/stdout
            var streamError: IOException? = null
            try {
                inputStream.use { apkIn ->
                    ParcelFileDescriptor.AutoCloseOutputStream(proc.outputStream).use { procOut ->
                        val buffer = ByteArray(64 * 1024)
                        var totalWritten = 0L
                        var lastReported = 0L
                        while (true) {
                            val read = apkIn.read(buffer)
                            if (read <= 0) break
                            procOut.write(buffer, 0, read)
                            totalWritten += read
                            if (totalWritten - lastReported >= 128 * 1024 || totalWritten >= exactSize) {
                                lastReported = totalWritten
                                onProgress(totalWritten, exactSize)
                            }
                        }
                        procOut.flush()
                    }
                }
            } catch (ioe: IOException) {
                streamError = ioe
            }

            val exitCode = try {
                CompletableFuture.supplyAsync { proc.waitFor() }
                    .get(INSTALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (_: TimeoutException) {
                runCatching { proc.destroy() }
                stdoutThread.join(1_000)
                stderrThread.join(1_000)
                return InstallResult(
                    success = false,
                    exitCode = -1,
                    rawOutput = buildCombinedOutput(stdoutBuffer, stderrBuffer, -1, null),
                    friendlyError = context.getString(R.string.err_timeout)
                )
            }

            stdoutThread.join(5_000)
            stderrThread.join(5_000)

            val combinedOutput = buildCombinedOutput(stdoutBuffer, stderrBuffer, exitCode, streamError)
            val isSuccess = exitCode == 0 && combinedOutput.contains("Success", ignoreCase = true)
            InstallResult(
                success = isSuccess,
                exitCode = exitCode,
                rawOutput = combinedOutput,
                friendlyError = if (isSuccess) null else explainInstallError(combinedOutput)
            )
        } catch (t: Throwable) {
            runCatching { inputStream.close() }
            runCatching { remoteProcess?.destroy() }
            InstallResult(
                success = false,
                exitCode = -1,
                rawOutput = t.message ?: t.javaClass.simpleName,
                friendlyError = context.getString(R.string.err_shizuku_comm)
            )
        }
    }

    private fun buildCombinedOutput(
        stdoutBuffer: StringBuffer,
        stderrBuffer: StringBuffer,
        exitCode: Int,
        streamError: IOException?
    ): String = buildString {
        val out = stdoutBuffer.toString().trim()
        val err = stderrBuffer.toString().trim()
        if (out.isNotEmpty()) append(out)
        if (err.isNotEmpty()) {
            if (isNotEmpty()) append('\n')
            append(err)
        }
        if (isEmpty() && streamError != null) {
            append(streamError.message ?: streamError.javaClass.simpleName)
        }
    }.ifBlank { "Exit code: $exitCode" }

    private fun drainPfd(pfd: ParcelFileDescriptor?, target: StringBuffer) {
        if (pfd == null) return
        try {
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                BufferedReader(InputStreamReader(input)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        if (target.isNotEmpty()) target.append('\n')
                        target.append(line)
                        line = reader.readLine()
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun openApkStream(apkInfo: ApkInfo): Pair<InputStream, Long>? {
        val cachedFile = apkInfo.cachedFilePath?.let { File(it) }
        if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0L) {
            return cachedFile.inputStream() to cachedFile.length()
        }
        val stream = context.contentResolver.openInputStream(apkInfo.uri) ?: return null
        if (apkInfo.fileSizeBytes <= 0L) {
            runCatching { stream.close() }
            return null
        }
        return stream to apkInfo.fileSizeBytes
    }

    private fun explainInstallError(rawOutput: String): String = when {
        rawOutput.contains("INSTALL_FAILED_VERSION_DOWNGRADE", ignoreCase = true) ->
            context.getString(R.string.err_downgrade)
        rawOutput.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE", ignoreCase = true) ->
            context.getString(R.string.err_signature_mismatch)
        rawOutput.contains("INSTALL_FAILED_DEPRECATED_SDK_VERSION", ignoreCase = true) ->
            context.getString(R.string.err_low_sdk)
        rawOutput.contains("INSTALL_FAILED_OLDER_SDK", ignoreCase = true) ->
            context.getString(R.string.err_older_sdk)
        rawOutput.contains("INSTALL_FAILED_USER_RESTRICTED", ignoreCase = true) ->
            context.getString(R.string.err_user_restricted)
        rawOutput.contains("INSTALL_FAILED_ABORTED", ignoreCase = true) ||
            rawOutput.contains("INSTALL_FAILED_VERIFICATION_FAILURE", ignoreCase = true) ->
            context.getString(R.string.err_aborted)
        rawOutput.contains("INSTALL_FAILED_INVALID_APK", ignoreCase = true) ||
            rawOutput.contains("missing split", ignoreCase = true) ->
            context.getString(R.string.err_split_required)
        rawOutput.contains("INSTALL_FAILED_ALREADY_EXISTS", ignoreCase = true) ->
            context.getString(R.string.err_already_exists)
        rawOutput.contains("INSTALL_FAILED_TEST_ONLY", ignoreCase = true) ->
            context.getString(R.string.err_test_only)
        rawOutput.contains("INSTALL_FAILED_NO_MATCHING_ABIS", ignoreCase = true) ->
            context.getString(R.string.err_no_matching_abis)
        rawOutput.contains("INSTALL_FAILED_INSUFFICIENT_STORAGE", ignoreCase = true) ->
            context.getString(R.string.err_insufficient_storage)
        rawOutput.contains("INSTALL_PARSE_FAILED", ignoreCase = true) ->
            context.getString(R.string.err_parse_failed)
        else -> context.getString(R.string.err_generic)
    }
}
