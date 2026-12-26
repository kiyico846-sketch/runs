package com.example.guardian

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.RunsApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Administrador de Dispositivo opt-in.
 * Oferece camada extra contra desinstalação direta e desativação acidental:
 * exibe aviso do sistema ao tentar revogar, registra auditoria local e envia alerta.
 * Não promete bloqueio inquebrável (o provisionamento rígido exige Device Owner em aparelho dedicado).
 */
class RunsDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        val app = context.applicationContext as? RunsApplication ?: return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                app.repository.logEvent(
                    "ADMIN_ENABLED",
                    "Proteção",
                    "Runs ativado como Administrador do dispositivo"
                )
            }
        }
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val app = context.applicationContext as? RunsApplication
        if (app != null) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    app.repository.logEvent(
                        "ADMIN_DISABLE_REQUESTED",
                        "Proteção",
                        "Solicitação para desativar o Admin do dispositivo"
                    )
                    app.repository.recordMascotEvent(
                        "TAMPER_DETECTED",
                        "ALERTA",
                        "Alguém tentou desativar o Admin do Runs. Sua proteção contra desinstalação pode cair."
                    )
                }
            }
        }
        RunsSystemAlerts.showSecurityAlertNotification(
            context,
            "Tentativa de desativar proteção",
            "Foi solicitado remover o Runs como Administrador do dispositivo."
        )
        return "Atenção: desativar o Runs como Administrador do dispositivo remove a proteção contra desinstalação direta. Para sua segurança, confirme apenas se realmente deseja pausar esta barreira."
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        val app = context.applicationContext as? RunsApplication
        if (app != null) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    app.repository.logEvent(
                        "ADMIN_DISABLED",
                        "Proteção",
                        "Admin do dispositivo desativado pelo usuário"
                    )
                }
            }
        }
        RunsSystemAlerts.showSecurityAlertNotification(
            context,
            "Admin do Runs desativado",
            "A barreira contra desinstalação direta foi removida. Você pode reativá-la em Ajustes."
        )
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context, RunsDeviceAdminReceiver::class.java)

        fun isActive(context: Context): Boolean {
            return runCatching {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                dpm.isAdminActive(componentName(context))
            }.getOrDefault(false)
        }

        /**
         * Intent de ativação sem FLAG_ACTIVITY_NEW_TASK para uso com StartActivityForResult.
         * Lançar ACTION_ADD_DEVICE_ADMIN em uma nova tarefa faz o Android fechar ou cancelar o diálogo.
         */
        fun buildActivationIntent(context: Context): Intent {
            return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Impede a desinstalação direta do Runs e exibe aviso antes de desativar. Pode ser revogado manualmente nas configurações de administração do Android."
                )
            }
        }

        /**
         * Abre a tela de aplicativos de administração do dispositivo do Android,
         * com fallbacks seguros para Segurança e Ajustes gerais em diferentes fabricantes.
         */
        fun openDeviceAdminSettings(context: Context): Boolean {
            val candidates = listOf(
                Intent().apply {
                    component = ComponentName(
                        "com.android.settings",
                        "com.android.settings.DeviceAdminSettings"
                    )
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                Intent().apply {
                    component = ComponentName(
                        "com.android.settings",
                        "com.android.settings.Settings\$DeviceAdminSettingsActivity"
                    )
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            for (intent in candidates) {
                if (runCatching { context.startActivity(intent) }.isSuccess) {
                    return true
                }
            }
            return false
        }

        fun lockDeviceScreenNow(context: Context): Boolean {
            if (!isActive(context)) return false
            return runCatching {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                dpm.lockNow()
                true
            }.getOrDefault(false)
        }
    }
}
