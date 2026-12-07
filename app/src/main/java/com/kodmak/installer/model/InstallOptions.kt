package com.kodmak.installer.model

import android.os.Build

data class InstallOptions(
    val replaceExisting: Boolean = true,
    val allowDowngrade: Boolean = false,
    val allowTestPackages: Boolean = true,
    val grantAllPermissions: Boolean = false,
    val bypassLowTargetSdkBlock: Boolean = true,
    val customInstallerPackage: String = ""
) {
    fun toPmFlags(): List<String> = buildList {
        if (replaceExisting) add("-r")
        if (allowDowngrade) add("-d")
        if (allowTestPackages) add("-t")
        if (grantAllPermissions) add("-g")
        if (bypassLowTargetSdkBlock && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            add("--bypass-low-target-sdk-block")
        }
    }
}
