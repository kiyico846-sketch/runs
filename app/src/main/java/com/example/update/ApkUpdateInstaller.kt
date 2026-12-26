package com.example.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

sealed class ApkLaunchResult {
    data object Launched : ApkLaunchResult()
    data object NeedsPermission : ApkLaunchResult()
    data object MissingFile : ApkLaunchResult()
    data class Incompatible(val message: String, val shouldDeleteCached: Boolean = true) : ApkLaunchResult()
    data class Failed(val message: String) : ApkLaunchResult()
}

sealed class UpdateInstallStatus {
    data object Idle : UpdateInstallStatus()
    data object WaitingSystemPrompt : UpdateInstallStatus()
    data object Succeeded : UpdateInstallStatus()
    data object Cancelled : UpdateInstallStatus()
    data class Failed(val message: String, val code: Int) : UpdateInstallStatus()
}

data class ApkInspectionResult(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val isValid: Boolean,
    val errorMessage: String? = null
)

/**
 * Gerencia o arquivo APK baixado em cache privado:
 * 1) Valida o APK real via PackageManager (manifesto, applicationId, versionCode e assinatura);
 * 2) Instala usando a API oficial PackageInstaller.Session (com diagnóstico exato de erros);
 * 3) Faz fallback seguro para Intent.ACTION_VIEW com ClipData caso o fabricante bloqueie sessões.
 */
object ApkUpdateInstaller {

    private val _installStatus = MutableStateFlow<UpdateInstallStatus>(UpdateInstallStatus.Idle)
    val installStatus: StateFlow<UpdateInstallStatus> = _installStatus.asStateFlow()

    fun reportInstallStatus(status: UpdateInstallStatus) {
        _installStatus.value = status
    }

    fun resetInstallStatus() {
        _installStatus.value = UpdateInstallStatus.Idle
    }

    fun updatesCacheDir(context: Context): File = File(context.cacheDir, "updates")

    fun existingValidApk(context: Context, versionName: String): File? {
        val candidate = File(updatesCacheDir(context), AppUpdateChecker.sanitizedApkFileName(versionName))
        if (!candidate.exists() || candidate.length() <= 1024L || !AppUpdateChecker.hasZipMagicHeader(candidate)) {
            return null
        }
        val inspection = inspectApk(context, candidate)
        return if (inspection.isValid) {
            candidate
        } else {
            // Remove cache antigo/corrompido/incompatível para forçar download limpo.
            runCatching { candidate.delete() }
            null
        }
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

    /**
     * Inspeciona o APK baixado antes de chamar o instalador do Android,
     * evitando falhas silenciosas de "App não instalado".
     */
    fun inspectApk(context: Context, apkFile: File): ApkInspectionResult {
        if (!apkFile.exists() || apkFile.length() <= 1024L || !AppUpdateChecker.hasZipMagicHeader(apkFile)) {
            return ApkInspectionResult("", "", 0L, isValid = false, errorMessage = "O arquivo baixado não é um APK válido.")
        }
        val pm = context.packageManager
        val sigFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(sigFlag.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, sigFlag)
            }
        } catch (_: Exception) {
            null
        } ?: return ApkInspectionResult(
            "", "", 0L, isValid = false,
            errorMessage = "O APK baixado está corrompido ou incompleto."
        )

        val apkPackage = archiveInfo.packageName.orEmpty()
        val apkVersionName = archiveInfo.versionName.orEmpty()
        val apkVersionCode = versionCodeOf(archiveInfo)

        if (apkPackage != context.packageName) {
            return ApkInspectionResult(
                packageName = apkPackage,
                versionName = apkVersionName,
                versionCode = apkVersionCode,
                isValid = false,
                errorMessage = "Este APK pertence a outro pacote ($apkPackage) e não pode atualizar o Runs."
            )
        }

        val installedInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(sigFlag.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, sigFlag)
            }
        }.getOrNull()

        if (installedInfo != null) {
            val installedCode = versionCodeOf(installedInfo)
            if (apkVersionCode < installedCode) {
                return ApkInspectionResult(
                    packageName = apkPackage,
                    versionName = apkVersionName,
                    versionCode = apkVersionCode,
                    isValid = false,
                    errorMessage = "O APK da atualização tem versionCode $apkVersionCode, menor que o instalado ($installedCode). Publique um build com versionCode maior."
                )
            }
            val installedDigests = certificateSha256Set(installedInfo)
            val apkDigests = certificateSha256Set(archiveInfo)
            if (installedDigests.isNotEmpty() && apkDigests.isNotEmpty() && installedDigests.intersect(apkDigests).isEmpty()) {
                return ApkInspectionResult(
                    packageName = apkPackage,
                    versionName = apkVersionName,
                    versionCode = apkVersionCode,
                    isValid = false,
                    errorMessage = "O APK foi assinado com uma chave diferente da versão instalada. Instale a nova versão usando a mesma assinatura ou remova a versão anterior."
                )
            }
        }

        return ApkInspectionResult(
            packageName = apkPackage,
            versionName = apkVersionName,
            versionCode = apkVersionCode,
            isValid = true
        )
    }

    fun launchApkInstaller(context: Context, apkFile: File): ApkLaunchResult {
        if (!apkFile.exists() || !AppUpdateChecker.hasZipMagicHeader(apkFile)) {
            return ApkLaunchResult.MissingFile
        }
        val inspection = inspectApk(context, apkFile)
        if (!inspection.isValid) {
            runCatching { apkFile.delete() }
            return ApkLaunchResult.Incompatible(
                inspection.errorMessage ?: "O APK baixado é incompatível com a versão instalada."
            )
        }
        if (!canRequestPackageInstalls(context)) {
            return ApkLaunchResult.NeedsPermission
        }

        val sessionAttempt = launchViaPackageInstallerSession(context, apkFile)
        if (sessionAttempt is ApkLaunchResult.Launched) {
            return sessionAttempt
        }
        // Fallback seguro para ACTION_VIEW com ClipData caso o OEM falhe ao criar sessão.
        return launchViaActionViewFallback(context, apkFile)
    }

    private fun launchViaPackageInstallerSession(context: Context, apkFile: File): ApkLaunchResult {
        val installer = context.packageManager.packageInstaller
        var sessionId = -1
        return runCatching {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                FileInputStream(apkFile).use { input ->
                    session.openWrite("runs_update.apk", 0, apkFile.length()).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                        }
                        session.fsync(output)
                    }
                }

                val callbackIntent = Intent(context, UpdateInstallResultReceiver::class.java).apply {
                    action = UpdateInstallResultReceiver.ACTION_INSTALL_RESULT
                    setPackage(context.packageName)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE
                } else {
                    0
                }
                val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
                _installStatus.value = UpdateInstallStatus.WaitingSystemPrompt
                session.commit(pendingIntent.intentSender)
            }
            ApkLaunchResult.Launched
        }.getOrElse { err ->
            if (sessionId != -1) {
                runCatching { installer.abandonSession(sessionId) }
            }
            ApkLaunchResult.Failed(err.localizedMessage ?: "Falha na sessão de instalação.")
        }
    }

    private fun launchViaActionViewFallback(context: Context, apkFile: File): ApkLaunchResult {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = android.content.ClipData.newRawUri("runs_update", uri)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            _installStatus.value = UpdateInstallStatus.WaitingSystemPrompt
            context.startActivity(intent)
            ApkLaunchResult.Launched
        }.getOrElse { err ->
            ApkLaunchResult.Failed(err.localizedMessage ?: "Não foi possível abrir o instalador do sistema.")
        }
    }

    private fun versionCodeOf(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    private fun certificateSha256Set(info: PackageInfo): Set<String> {
        val rawSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()

        val md = runCatching { MessageDigest.getInstance("SHA-256") }.getOrNull() ?: return emptySet()
        return rawSigs.mapNotNull { sig ->
            runCatching {
                md.reset()
                md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }
}
