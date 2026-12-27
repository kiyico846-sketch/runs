package com.example.guardian

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.UserManager
import android.provider.Settings
import com.example.RunsApplication
import com.example.mascot.FloatingMascotOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Restaura automaticamente serviços elegíveis após reinício do celular ou atualização do app:
 * VPN DNS local, mascote flutuante e notificação de retomada.
 */
class RunsBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        // Evita acessar DataStore/Room enquanto o armazenamento criptografado ainda está bloqueado.
        val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
        if (userManager != null && !userManager.isUserUnlocked) return

        val app = context.applicationContext as? RunsApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cfg = app.preferences.getBootRestoreSnapshot()
                val restored = mutableListOf<String>()
                val pending = mutableListOf<String>()

                if (cfg.autoStartOnBoot) {
                    if (cfg.vpnDesiredActive) {
                        if (VpnService.prepare(context) == null) {
                            runCatching { RunsVpnService.start(context) }
                                .onSuccess { restored.add("VPN DNS local") }
                                .onFailure { pending.add("VPN DNS local") }
                        } else {
                            pending.add("permissão da VPN")
                        }
                    }

                    if (cfg.restoreOverlayOnBoot && cfg.overlayEnabled) {
                        if (Settings.canDrawOverlays(context)) {
                            val emotionKey = runCatching {
                                app.repository.mascotProfile.firstOrNull()?.emotion
                            }.getOrNull() ?: "FELIZ"
                            runCatching {
                                FloatingMascotOverlayService.start(
                                    context = context,
                                    sizeDp = cfg.overlaySizeDp,
                                    emotionKey = emotionKey,
                                    styleKey = cfg.mascotVisualStyle,
                                    autoHideEnabled = cfg.overlayAutoHideEnabled,
                                    autoHideSeconds = cfg.overlayAutoHideSeconds
                                )
                            }.onSuccess {
                                restored.add("mascote flutuante")
                            }.onFailure {
                                pending.add("mascote flutuante")
                            }
                        } else {
                            pending.add("permissão de sobreposição")
                        }
                    }

                    if (cfg.mcpServer24hEnabled) {
                        runCatching { RunsCoachBackgroundService.start(context) }
                            .onSuccess { restored.add("Proteção Winners 24h") }
                            .onFailure { pending.add("Proteção Winners 24h") }
                    }
                }

                val isUpdate = action == Intent.ACTION_MY_PACKAGE_REPLACED
                val triggerLabel = if (isUpdate) "atualização do app" else "reinício do celular"

                when {
                    !cfg.autoStartOnBoot -> {
                        app.repository.logEvent(
                            "BOOT_RESTORED",
                            "Winners",
                            "Início automático desativado após $triggerLabel"
                        )
                    }
                    pending.isNotEmpty() -> {
                        val detail = buildString {
                            if (restored.isNotEmpty()) append("Retomado: ${restored.joinToString(", ")}. ")
                            append("Ação pendente: ${pending.joinToString(", ")}.")
                        }
                        app.repository.logEvent("BOOT_ATTENTION_NEEDED", "Winners", detail)
                        if (cfg.bootNotifyEnabled && cfg.notificationsEnabled) {
                            RunsSystemAlerts.showBootStatusNotification(
                                context,
                                "Ação necessária após $triggerLabel",
                                detail
                            )
                        }
                    }
                    restored.isNotEmpty() -> {
                        val detail = "Retomado após $triggerLabel: ${restored.joinToString(" e ")}."
                        app.repository.logEvent("BOOT_RESTORED", "Winners", detail)
                        if (cfg.bootNotifyEnabled && cfg.notificationsEnabled) {
                            RunsSystemAlerts.showBootStatusNotification(
                                context,
                                "Proteção Winners retomada",
                                detail
                            )
                        }
                    }
                    else -> {
                        app.repository.logEvent(
                            "BOOT_RESTORED",
                            "Winners",
                            "Winners pronto após $triggerLabel (nenhum serviço ativo anteriormente)"
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            ACTION_QUICKBOOT_POWERON
        )
    }
}
