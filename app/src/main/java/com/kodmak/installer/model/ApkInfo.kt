package com.kodmak.installer.model

import android.graphics.Bitmap
import android.net.Uri

enum class InstallRelation {
    NEW_INSTALL,
    UPDATE,
    REINSTALL,
    DOWNGRADE
}

data class ApkInfo(
    val uri: Uri,
    val fileName: String,
    val fileSizeBytes: Long,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int?,
    val targetSdk: Int?,
    val icon: Bitmap?,
    val signingSha256: String?,
    val installedVersionName: String?,
    val installedVersionCode: Long?,
    val cachedFilePath: String? = null
) {
    val relation: InstallRelation
        get() = when {
            installedVersionCode == null -> InstallRelation.NEW_INSTALL
            versionCode > installedVersionCode -> InstallRelation.UPDATE
            versionCode == installedVersionCode -> InstallRelation.REINSTALL
            else -> InstallRelation.DOWNGRADE
        }
}
