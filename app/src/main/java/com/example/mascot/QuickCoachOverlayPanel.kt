package com.example.mascot

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.RunsApplication
import com.example.ai.CoachSecurityGuard
import com.example.ai.ExecutedCoachAction
import com.example.ai.UsagePatternAnalyzer
import com.example.ai.WinnersActionEngine
import com.example.ai.WinnersAiEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mini-painel flutuante tátil do Coach IA (sem voz/áudio nesta fase).
 * Abre diretamente sobre a app atual a partir da mascote flutuante ou do gesto de assistente.
 */
class QuickCoachOverlayPanel(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onReaction: (emotionKey: String, expressionKey: String) -> Unit,
    private val onOpenFullApp: () -> Unit,
    private val onClose: () -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private fun dp(value: Int): Int = (value * density).toInt()
    private fun dpf(value: Float): Float = value * density

    private val app = context.applicationContext as RunsApplication
    private val repo = app.repository
    private val prefs = app.preferences

    private data class MiniMessage(val isUser: Boolean, val text: String)

    private val messages = mutableListOf<MiniMessage>()
    private val executedActions = mutableListOf<ExecutedCoachAction>()
    private var suggestedChips: List<String> = emptyList()
    private var currentForegroundPkg: String? = null
    private var currentForegroundLabel: String? = null
    private var isSending = false
    private var currentAccentColor: Int = Color.parseColor("#38BDF8")

    val rootView: LinearLayout = LinearLayout(context)
    private lateinit var messagesContainer: LinearLayout
    private lateinit var messagesScroll: ScrollView
    private lateinit var chipsContainer: LinearLayout
    private lateinit var statusLabel: TextView
    private lateinit var inputField: EditText
    private lateinit var sendButton: TextView
    private lateinit var muteButton: TextView

    init {
        buildView()
        messages += MiniMessage(
            isUser = false,
            text = "Olá! Diz-me o que queres ajustar — posso ativar foco, criar limites ou horários por ti."
        )
        renderMessages()
        renderChips()
    }

    fun prepareForOpen(foregroundPkg: String?, emotionKey: String) {
        currentForegroundPkg = foregroundPkg?.takeIf { it.isNotBlank() && it != context.packageName }
        currentForegroundLabel = currentForegroundPkg?.let {
            UsagePatternAnalyzer.resolveAppLabel(context, it).take(18)
        }
        applyAccent(emotionKey)
        updateMuteButtonState()
        renderChips()
        renderMessages()
        inputField.post {
            inputField.requestFocus()
        }
    }

    fun applyAccent(emotionKey: String) {
        currentAccentColor = FloatingRunsViewColorHelper.accentFor(emotionKey)
        rootView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpf(24f)
            setColor(Color.parseColor("#EE0E1320"))
            setStroke(dp(1).coerceAtLeast(1), withAlpha(currentAccentColor, 200))
        }
        sendButton.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpf(14f)
            setColor(withAlpha(currentAccentColor, 235))
        }
    }

    fun hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(inputField.windowToken, 0)
        inputField.clearFocus()
    }

    private fun buildView() {
        val maxPanelWidth = minOf(
            (context.resources.displayMetrics.widthPixels - dp(28)),
            dp(344)
        ).coerceAtLeast(dp(260))

        rootView.apply {
            orientation = LinearLayout.VERTICAL
            elevation = dpf(16f)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                maxPanelWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(24f)
                setColor(Color.parseColor("#EE0E1320"))
                setStroke(dp(1).coerceAtLeast(1), withAlpha(currentAccentColor, 200))
            }
        }

        // Cabeçalho
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleText = TextView(context).apply {
            text = "Winners Coach IA"
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }
        statusLabel = TextView(context).apply {
            text = "Pronto para agir • toque"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        titleCol.addView(titleText)
        titleCol.addView(statusLabel)

        muteButton = makeHeaderChip("1h") { toggleMuteOneHour() }
        val openAppBtn = makeHeaderChip("App") {
            hideKeyboard()
            onOpenFullApp()
        }
        val closeBtn = makeHeaderChip("×") {
            hideKeyboard()
            onClose()
        }

        header.addView(titleCol)
        header.addView(muteButton)
        header.addView(openAppBtn)
        header.addView(closeBtn)
        rootView.addView(header)

        // Linha de chips rápidos
        val chipsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(6)
            }
        }
        chipsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        chipsScroll.addView(chipsContainer)
        rootView.addView(chipsScroll)

        // Área rolável de mensagens e ações executadas
        messagesScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(168)
            ).apply {
                bottomMargin = dp(8)
            }
        }
        messagesContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        messagesScroll.addView(messagesContainer)
        rootView.addView(messagesScroll)

        // Entrada tátil de texto
        val inputRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        inputField = EditText(context).apply {
            hint = "Escreve um pedido ao Coach..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            maxLines = 2
            minHeight = dp(44)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(14f)
                setColor(Color.parseColor("#FF182135"))
                setStroke(dp(1).coerceAtLeast(1), Color.parseColor("#334155"))
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendPrompt(text.toString())
                    true
                } else {
                    false
                }
            }
        }

        sendButton = TextView(context).apply {
            text = "Enviar"
            setTextColor(Color.parseColor("#0B1120"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(64)
            minHeight = dp(44)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(14f)
                setColor(currentAccentColor)
            }
            setOnClickListener {
                sendPrompt(inputField.text.toString())
            }
        }

        inputRow.addView(inputField)
        inputRow.addView(sendButton)
        rootView.addView(inputRow)
    }

    private fun makeHeaderChip(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(38)
            minHeight = dp(34)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(12f)
                setColor(Color.parseColor("#FF1E293B"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun renderChips() {
        chipsContainer.removeAllViews()
        val defaults = buildList {
            add("Foco 25m")
            if (!currentForegroundLabel.isNullOrBlank()) {
                add("Limitar $currentForegroundLabel 30m")
            }
            add("Meu resumo")
            add("Preciso de ajuda")
        }
        val merged = (suggestedChips + defaults).distinct().take(6)
        merged.forEach { chipText ->
            val tv = TextView(context).apply {
                text = chipText
                setTextColor(Color.parseColor("#E2E8F0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(12), dp(7), dp(12), dp(7))
                minHeight = dp(36)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpf(16f)
                    setColor(Color.parseColor("#FF1A243A"))
                    setStroke(dp(1).coerceAtLeast(1), withAlpha(currentAccentColor, 110))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener {
                    sendPrompt(chipText)
                }
            }
            chipsContainer.addView(tv)
        }
    }

    private fun renderMessages() {
        messagesContainer.removeAllViews()
        messages.takeLast(8).forEach { msg ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (msg.isUser) Gravity.END else Gravity.START
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }
            val bubble = TextView(context).apply {
                text = msg.text
                setTextColor(Color.parseColor(if (msg.isUser) "#0B1120" else "#F1F5F9"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setLineSpacing(dpf(2f), 1f)
                maxWidth = dp(268)
                setPadding(dp(11), dp(8), dp(11), dp(8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpf(14f)
                    setColor(
                        if (msg.isUser) withAlpha(currentAccentColor, 235)
                        else Color.parseColor("#FF1E293B")
                    )
                }
            }
            row.addView(bubble)
            messagesContainer.addView(row)
        }

        // Cartões de ações executadas com botão Desfazer
        executedActions.takeLast(3).forEach { action ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(7), dp(10), dp(7))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpf(12f)
                    val color = when {
                        action.requiresPin -> Color.parseColor("#451A03")
                        action.isUndone -> Color.parseColor("#1E293B")
                        action.status == "FAILED" -> Color.parseColor("#450A0A")
                        else -> Color.parseColor("#064E3B")
                    }
                    setColor(color)
                    setStroke(dp(1).coerceAtLeast(1), Color.parseColor("#475569"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(5)
                }
            }
            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val t = TextView(context).apply {
                text = if (action.isUndone) "Desfeito: ${action.title}" else action.title
                setTextColor(Color.parseColor("#F8FAFC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
            }
            val d = TextView(context).apply {
                text = action.detail
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            }
            textCol.addView(t)
            textCol.addView(d)
            card.addView(textCol)

            if (action.undoable && !action.isUndone) {
                val undoBtn = TextView(context).apply {
                    text = "Desfazer"
                    setTextColor(Color.parseColor("#FDE68A"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener { handleUndo(action) }
                }
                card.addView(undoBtn)
            }
            messagesContainer.addView(card)
        }

        messagesScroll.post { messagesScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun sendPrompt(rawText: String) {
        val text = CoachSecurityGuard.sanitizeUserMessage(rawText)
        if (text.isEmpty() || isSending) return

        val threat = CoachSecurityGuard.inspectChatThreat(rawText)
        if (threat.blocked) {
            inputField.setText("")
            messages += MiniMessage(isUser = false, text = threat.safeReplyPt)
            statusLabel.text = "Pedido bloqueado"
            onReaction(MascotEmotion.SUSPEITO.name, MascotExpression.ALERT_PULSE.key)
            renderMessages()
            scope.launch(Dispatchers.IO) {
                repo.addAuditLog("SECURITY_BLOCKED", "CHAT_FIREWALL", "Painel rápido bloqueou: ${threat.category}", "BLOCKED")
                repo.logEvent("TAMPER_DETECTED", "Coach IA", "Tentativa bloqueada (${threat.category})")
                repo.recordMascotEvent("TAMPER_DETECTED", "SUSPEITO", threat.safeReplyPt, wakeOverlay = false)
            }
            return
        }

        if (!CoachSecurityGuard.chatRateLimiter.tryAcquire()) {
            val waitSec = CoachSecurityGuard.chatRateLimiter.retryAfterSeconds()
            messages += MiniMessage(
                isUser = false,
                text = "Calma! Aguarda cerca de ${waitSec}s antes de enviar outra mensagem ao Coach."
            )
            statusLabel.text = "Aguarda ${waitSec}s"
            renderMessages()
            return
        }

        isSending = true
        inputField.setText("")
        sendButton.alpha = 0.55f
        statusLabel.text = "A pensar..."
        onReaction(MascotEmotion.PENSANDO.name, MascotExpression.BLINK.key)

        messages += MiniMessage(isUser = true, text = text)
        renderMessages()

        scope.launch(Dispatchers.IO) {
            try {
                repo.addCoachMessage("user", text, "OUVINDO")
                val snapshot = UsagePatternAnalyzer.collectSnapshot(context, currentForegroundPkg)
                val historySnippet = messages.dropLast(1).takeLast(4).joinToString("\n") { msg ->
                    val role = if (msg.isUser) "Utilizador" else "Coach"
                    "$role: ${CoachSecurityGuard.sanitizeContextValue(msg.text, CoachSecurityGuard.MAX_HISTORY_ENTRY_CHARS)}"
                }
                val prompt = CoachSecurityGuard.buildIsolatedCoachPrompt(
                    contextSummary = snapshot.toPromptSummary(),
                    recentHistory = historySnippet,
                    userMessage = text,
                    extraDirective = "Origem: mini-painel flutuante tátil."
                )
                val structured = WinnersAiEngine.askCoachStructured(prompt)
                val actionResults = WinnersActionEngine.executeActions(context, structured.actions)
                repo.addCoachMessage("coach", structured.replyPt, structured.mascotEmotion)
                repo.recordMascotEvent(
                    trigger = "COACH_MESSAGE_RECEIVED",
                    emotion = structured.mascotEmotion,
                    message = structured.replyPt.take(110),
                    expression = structured.mascotExpression,
                    wakeOverlay = false
                )

                withContext(Dispatchers.Main) {
                    messages += MiniMessage(isUser = false, text = structured.replyPt)
                    executedActions += actionResults
                    if (structured.suggestedChips.isNotEmpty()) {
                        suggestedChips = structured.suggestedChips
                    }
                    applyAccent(structured.mascotEmotion)
                    onReaction(structured.mascotEmotion, structured.mascotExpression)
                    statusLabel.text = if (actionResults.any { it.status == "DONE" }) {
                        "Feito! Ação aplicada"
                    } else {
                        "Pronto para agir • toque"
                    }
                    renderChips()
                    renderMessages()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    val errText = e.message?.take(120)
                        ?: "Não consegui ligar ao Gemini agora. Tenta novamente."
                    messages += MiniMessage(isUser = false, text = errText)
                    statusLabel.text = "Sem ligação à IA"
                    onReaction(MascotEmotion.TRISTE.name, MascotExpression.ALERT_PULSE.key)
                    renderMessages()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isSending = false
                    sendButton.alpha = 1f
                }
            }
        }
    }

    private fun handleUndo(record: ExecutedCoachAction) {
        scope.launch(Dispatchers.IO) {
            val ok = WinnersActionEngine.undoAction(context, record)
            if (ok) {
                withContext(Dispatchers.Main) {
                    val idx = executedActions.indexOfFirst { it.id == record.id }
                    if (idx >= 0) {
                        executedActions[idx] = executedActions[idx].copy(isUndone = true)
                    }
                    statusLabel.text = "Ação desfeita"
                    renderMessages()
                }
            }
        }
    }

    private fun toggleMuteOneHour() {
        scope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val currentUntil = prefs.getMascotMuteUntilMsSnapshot()
            val nextUntil = if (currentUntil > now) 0L else now + 60 * 60_000L
            prefs.setMascotMuteUntilMs(nextUntil)
            withContext(Dispatchers.Main) {
                updateMuteButtonState(nextUntil)
                statusLabel.text = if (nextUntil > now) {
                    "Mascote silenciada por 1h"
                } else {
                    "Mascote reativada!"
                }
            }
        }
    }

    private fun updateMuteButtonState(knownMuteUntil: Long? = null) {
        if (knownMuteUntil != null) {
            val muted = knownMuteUntil > System.currentTimeMillis()
            muteButton.text = if (muted) "Ativar" else "1h"
            muteButton.setTextColor(Color.parseColor(if (muted) "#FDE68A" else "#E2E8F0"))
            return
        }
        scope.launch(Dispatchers.IO) {
            val until = prefs.getMascotMuteUntilMsSnapshot()
            withContext(Dispatchers.Main) {
                val muted = until > System.currentTimeMillis()
                muteButton.text = if (muted) "Ativar" else "1h"
                muteButton.setTextColor(Color.parseColor(if (muted) "#FDE68A" else "#E2E8F0"))
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private object FloatingRunsViewColorHelper {
        fun accentFor(emotionKey: String): Int = when (emotionKey.uppercase()) {
            "EMPOLGADO" -> Color.parseColor("#FFD60A")
            "CELEBRANDO" -> Color.parseColor("#4ADE80")
            "PENSANDO" -> Color.parseColor("#60A5FA")
            "FALANDO" -> Color.parseColor("#A78BFA")
            "SUSPEITO" -> Color.parseColor("#FF4D7D")
            "ALERTA" -> Color.parseColor("#FF6B6B")
            "TRISTE" -> Color.parseColor("#64748B")
            "DORMINDO" -> Color.parseColor("#818CF8")
            "CURIOSO" -> Color.parseColor("#5EEAD4")
            else -> Color.parseColor("#38BDF8")
        }
    }
}
