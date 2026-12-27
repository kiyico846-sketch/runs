package com.example.assistant

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.view.View
import android.widget.FrameLayout
import com.example.MainActivity
import com.example.guardian.RunsBrowserShieldService
import com.example.mascot.FloatingMascotOverlayService

/**
 * Serviços oficiais do Android para registrar o Winners como Assistente de IA principal (`ROLE_ASSISTANT`),
 * permitindo que o utilizador abra o Mini-Painel tátil do Coach IA sobre o app atual pelo gesto de assistente.
 */
class RunsVoiceInteractionService : VoiceInteractionService()

class RunsVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return RunsVoiceInteractionSession(this)
    }
}

private class RunsVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onCreateContentView(): View {
        return FrameLayout(context)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        // Sem voz/áudio nesta fase: abre o Mini-Painel flutuante tátil se a sobreposição estiver autorizada.
        if (Settings.canDrawOverlays(context)) {
            val fgPkg = RunsBrowserShieldService.currentForegroundPackage.takeIf {
                it.isNotBlank() && it != context.packageName
            }
            FloatingMascotOverlayService.openQuickCoach(context, fgPkg)
            hide()
            return
        }
        val assistIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            putExtra(RunsAssistantHelper.EXTRA_OPEN_COACH_ASSIST, true)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        runCatching { startAssistantActivity(assistIntent) }
            .onFailure { runCatching { context.startActivity(assistIntent) } }
        hide()
    }
}

class RunsRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) = Unit
    override fun onCancel(listener: Callback?) = Unit
    override fun onStopListening(listener: Callback?) = Unit
}

object RunsAssistantHelper {
    const val EXTRA_OPEN_COACH_ASSIST = "extra_open_coach_assist"

    fun isAssistantRoleAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val rm = context.getSystemService(RoleManager::class.java) ?: return false
        return runCatching { rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) }.getOrDefault(false)
    }

    fun isDefaultAssistantHeld(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && runCatching { rm.isRoleHeld(RoleManager.ROLE_ASSISTANT) }.getOrDefault(false)) {
                return true
            }
        }
        val activeAssistant = runCatching {
            Settings.Secure.getString(context.contentResolver, "assistant")
        }.getOrNull().orEmpty()
        return activeAssistant.startsWith("${context.packageName}/")
    }

    fun buildRequestAssistantRoleIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && runCatching { rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) }.getOrDefault(false)) {
                return rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
            }
        }
        return null
    }

    fun openAssistantSystemSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return candidates.any { runCatching { context.startActivity(it) }.isSuccess }
    }
}
