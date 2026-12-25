package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

sealed class ApkLaunchResult {
    data object Launched : ApkLaunchResult()
    data object NeedsPermission : ApkLaunchResult()
    data object MissingFile : ApkLaunchResult()
    data class Failed(val message: String) : ApkLaunchResult()
}

/**
 * Gerencia o arquivo APK baixado em cache privado e aciona o instalador nativo
 * via FileProvider, respeitando a permissão de instalação de fontes conhecidas do sistema.
 */
object ApkUpdateInstaller {

    fun updatesCacheDir(context: Context): File = File(context.cacheDir, "updates")

    fun existingValidApk(context: Context, versionName: String): File? {
        val candidate = File(updatesCacheDir(context), AppUpdateChecker.sanitizedApkFileName(versionName))
        return candidate.takeIf { it.exists() && it.length() > 1024L && AppUpdateChecker.hasZipMagicHeader(it) }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.isSuccess
    }

    fun launchApkInstaller(context: Context, apkFile: File): ApkLaunchResult {
        if (!apkFile.exists() || !AppUpdateChecker.hasZipMagicHeader(apkFile)) {
            return ApkLaunchResult.MissingFile
        }
        if (!canRequestPackageInstalls(context)) {
            return ApkLaunchResult.NeedsPermission
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            }
            context.startActivity(intent)
            ApkLaunchResult.Launched
        }.getOrElse { err ->
            ApkLaunchResult.Failed(err.localizedMessage ?: "Não foi possível abrir o instalador do sistema.")
        }
    }
}
