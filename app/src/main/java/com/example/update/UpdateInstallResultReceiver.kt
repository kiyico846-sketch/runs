package com.example.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * Recebe o resultado oficial do Android PackageInstaller para atualizações in-app,
 * abrindo o diálogo de confirmação do sistema e reportando falhas exatas para a UI.
 */
class UpdateInstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure {
                            ApkUpdateInstaller.reportInstallStatus(
                                UpdateInstallStatus.Failed(
                                    "O Android não permitiu abrir o instalador agora.",
                                    status
                                )
                            )
                        }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                ApkUpdateInstaller.reportInstallStatus(UpdateInstallStatus.Succeeded)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                ApkUpdateInstaller.reportInstallStatus(UpdateInstallStatus.Cancelled)
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                ApkUpdateInstaller.reportInstallStatus(
                    UpdateInstallStatus.Failed(
                        "Conflito de assinatura ou versão: verifique se o APK foi assinado com a mesma chave da versão instalada.",
                        status
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                ApkUpdateInstaller.reportInstallStatus(
                    UpdateInstallStatus.Failed(
                        "Este APK não é compatível com este aparelho ou versão do Android.",
                        status
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_INVALID -> {
                ApkUpdateInstaller.reportInstallStatus(
                    UpdateInstallStatus.Failed(
                        "APK inválido ou corrompido. Toque em Atualizar para baixar novamente.",
                        status
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                ApkUpdateInstaller.reportInstallStatus(
                    UpdateInstallStatus.Failed(
                        "Espaço insuficiente no aparelho para concluir a atualização.",
                        status
                    )
                )
            }
            else -> {
                val detail = rawMsg.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                ApkUpdateInstaller.reportInstallStatus(
                    UpdateInstallStatus.Failed(
                        "Não foi possível concluir a instalação$detail.",
                        status
                    )
                )
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.example.update.ACTION_INSTALL_RESULT"
    }
}
