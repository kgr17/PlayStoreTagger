package com.kgr.playstoretagger

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.topjohnwu.superuser.Shell

object PlayStoreTaggerManager {

    fun loadApps(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val installedPackages = pm.getInstalledPackages(0)

        return installedPackages.mapNotNull { pkgInfo ->
            try {
                val packageName = pkgInfo.packageName
                val label = pm.getApplicationLabel(pkgInfo.applicationInfo).toString()
                val icon = pm.getApplicationIcon(packageName)
                val installerPackage = pm.getInstallSourceInfo(packageName).installingPackageName
                val installerLabel = when (installerPackage) {
                    "com.android.vending" -> "Play Store"
                    null -> "Unknown"
                    else -> {
                        try {
                            pm.getApplicationLabel(
                                pm.getApplicationInfo(installerPackage, 0)
                            ).toString()
                        } catch (e: PackageManager.NameNotFoundException) {
                            installerPackage
                        }
                    }
                }
                val isSystem = (pkgInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                AppInfo(packageName, label, icon, installerPackage, installerLabel, isSystem)
            } catch (e: Exception) {
                null
            }
        }.sortedBy { it.label.lowercase() }
    }

    fun setPlayInstaller(packageName: String, onProgress: (String) -> Unit): Boolean {
        return reinstall(packageName, installer = "com.android.vending", onProgress)
    }

    fun clearInstaller(packageName: String, onProgress: (String) -> Unit): Boolean {
        return reinstall(packageName, installer = null, onProgress)
    }

    private fun reinstall(
        packageName: String,
        installer: String?,
        onProgress: (String) -> Unit
    ): Boolean {
        val apkPath = "/data/app/$packageName*/base.apk"
        val resolveResult = Shell.cmd("ls $apkPath 2>/dev/null | head -1").exec()
        val apk = resolveResult.out.firstOrNull()?.trim()

        if (apk.isNullOrEmpty()) {
            onProgress("  ✗ Could not find APK for $packageName\n")
            return false
        }

        val cmd = if (installer != null) {
            "pm install -r -i $installer $apk"
        } else {
            "pm install -r $apk"
        }

        val result = Shell.cmd(cmd).exec()
        val output = result.out.joinToString("\n") + result.err.joinToString("\n")
        val success = result.isSuccess

        onProgress(if (success) "  ✓ $packageName\n" else "  ✗ $packageName: $output\n")
        return success
    }
}
