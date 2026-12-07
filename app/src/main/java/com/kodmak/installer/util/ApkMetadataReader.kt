package com.kodmak.installer.util

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.kodmak.installer.R
import com.kodmak.installer.model.ApkInfo
import java.io.File
import java.security.MessageDigest

object ApkMetadataReader {

    fun read(context: Context, uri: Uri): Result<ApkInfo> = runCatching {
        val resolver = context.contentResolver
        var displayName = "app.apk"
        var reportedSize = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        reportedSize = cursor.getLong(sizeIdx)
                    }
                }
            }

        val cacheDir = File(context.cacheDir, "staged_apks").apply {
            if (!exists()) mkdirs()
            listFiles()?.forEach { it.delete() }
        }
        val stagedFile = File(cacheDir, "staged_${System.currentTimeMillis()}.apk")

        resolver.openInputStream(uri)?.use { input ->
            stagedFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: error(context.getString(R.string.err_apk_read))

        val actualSize = stagedFile.length().takeIf { it > 0L } ?: reportedSize
        val pm = context.packageManager
        val archiveInfo = getArchiveInfo(pm, stagedFile.absolutePath)
            ?: error(context.getString(R.string.err_invalid_apk))

        val appInfo = archiveInfo.applicationInfo?.apply {
            sourceDir = stagedFile.absolutePath
            publicSourceDir = stagedFile.absolutePath
        }

        val appName = appInfo?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
            ?: archiveInfo.packageName
        val iconBitmap = appInfo?.loadIcon(pm)?.toBitmapOrNull()
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }

        val installedInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(archiveInfo.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(archiveInfo.packageName, 0)
            }
        }.getOrNull()

        val installedVersionCode = installedInfo?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                it.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                it.versionCode.toLong()
            }
        }

        val sha256 = extractSigningSha256(archiveInfo)

        ApkInfo(
            uri = uri,
            fileName = displayName,
            fileSizeBytes = actualSize,
            appName = appName,
            packageName = archiveInfo.packageName,
            versionName = archiveInfo.versionName ?: "—",
            versionCode = versionCode,
            minSdk = appInfo?.minSdkVersion,
            targetSdk = appInfo?.targetSdkVersion,
            icon = iconBitmap,
            signingSha256 = sha256,
            installedVersionName = installedInfo?.versionName,
            installedVersionCode = installedVersionCode,
            cachedFilePath = stagedFile.absolutePath
        )
    }

    private fun getArchiveInfo(pm: PackageManager, path: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val flags = PackageManager.PackageInfoFlags.of(
                PackageManager.GET_SIGNING_CERTIFICATES.toLong()
            )
            pm.getPackageArchiveInfo(path, flags)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)
        }
    }

    private fun extractSigningSha256(info: PackageInfo): String? {
        val bytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                ?: info.signingInfo?.signingCertificateHistory?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        }
        if (bytes == null) return null
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    private fun Drawable.toBitmapOrNull(sizePx: Int = 144): Bitmap? = runCatching {
        if (this is BitmapDrawable && bitmap != null) {
            bitmap
        } else {
            val w = intrinsicWidth.takeIf { it > 0 } ?: sizePx
            val h = intrinsicHeight.takeIf { it > 0 } ?: sizePx
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            setBounds(0, 0, canvas.width, canvas.height)
            draw(canvas)
            bmp
        }
    }.getOrNull()

    fun clearStagedCache(context: Context) {
        runCatching {
            File(context.cacheDir, "staged_apks").listFiles()?.forEach { it.delete() }
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> "%.2f MB".format(mb)
            kb >= 1.0 -> "%.1f KB".format(kb)
            else -> "$bytes B"
        }
    }
}
