package com.example.guardian

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.RunsApplication
import com.example.ai.VisualVerdict
import com.example.ai.WinnersAiEngine
import com.example.data.local.AppLimitEntity
import com.example.mascot.FloatingMascotOverlayService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Escudo imediato de Navegador, Pinterest e Proteção da página do Winners nos Ajustes:
 * - Intercepta URLs, termos de pesquisa e abas em navegadores populares.
 * - Bloqueia TODOS os links externos abertos dentro do Pinterest (WebView ou Custom Tab).
 * - Protege exclusivamente a página do Winners nos Ajustes do Android após ativação das permissões.
 * - Aplica limites diários de uso por aplicativo em tempo real.
 */
class RunsBrowserShieldService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeDomains: Set<String> = emptySet()

    @Volatile
    private var activeKeywords: Set<String> = emptySet()

    @Volatile
    private var activeAppLimits: Map<String, AppLimitEntity> = emptyMap()

    @Volatile
    private var pinterestLinkBlockEnabled: Boolean = true

    @Volatile
    private var settingsSelfProtectEnabled: Boolean = true

    @Volatile
    private var tempSettingsUnlockUntilMs: Long = 0L

    @Volatile
    private var lastTriggerMs: Long = 0L

    @Volatile
    private var lastTriggeredKey: String = ""

    @Volatile
    private var cachedUsageMap: Map<String, Int> = emptyMap()

    @Volatile
    private var lastUsagePollMs: Long = 0L

    @Volatile
    private var lastPinterestSeenMs: Long = 0L

    @Volatile
    private var lastKnownPkg: String = ""

    private var visualSnapshotJob: Job? = null

    @Volatile
    private var visualShieldIntervalSec: Int = 7

    @Volatile
    private var visualShieldPaused: Boolean = false

    @Volatile
    private var lastSnapshotHash: Long = 0L

    @Volatile
    private var lastVisualExplicitMs: Long = 0L

    @Volatile
    private var lastVisualSuggestiveMs: Long = 0L

    @Volatile
    private var isAnalyzingSnapshot: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        val app = applicationContext as RunsApplication
        scope.launch {
            // Ao ativar o Escudo, arma a proteção anti-desativação automaticamente.
            app.preferences.setArmedProtections(a11y = true)
        }
        scope.launch {
            app.repository.domains.collect { list ->
                activeDomains = list.filter { it.isEnabled }.map { it.domain.lowercase() }.toSet()
            }
        }
        scope.launch {
            app.repository.keywords.collect { list ->
                activeKeywords = list.filter { it.isEnabled }.map { it.keyword.lowercase() }.toSet()
            }
        }
        scope.launch {
            app.repository.appLimits.collect { list ->
                activeAppLimits = list.filter { it.isEnabled && it.blockWhenExceeded }
                    .associateBy { it.packageName }
            }
        }
        scope.launch {
            app.preferences.pinterestLinkBlockEnabled.collect { enabled ->
                pinterestLinkBlockEnabled = enabled
            }
        }
        scope.launch {
            app.preferences.settingsSelfProtectEnabled.collect { enabled ->
                settingsSelfProtectEnabled = enabled
            }
        }
        scope.launch {
            app.preferences.tempSettingsUnlockUntilMs.collect { untilMs ->
                tempSettingsUnlockUntilMs = untilMs
            }
        }
        scope.launch {
            app.preferences.visualScanIntervalSeconds.collect { sec ->
                visualShieldIntervalSec = sec.coerceIn(7, 20)
            }
        }
        scope.launch {
            app.preferences.visualShieldDesired.collect { desired ->
                if (desired && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (visualSnapshotJob?.isActive != true) {
                        startSnapshotLoop()
                    }
                } else if (!desired) {
                    stopSnapshotLoop(updatePrefs = false)
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString()?.trim() ?: return
        if (pkg.isBlank()) return

        currentForegroundPackage = pkg

        if (pkg == packageName) return

        // 0. Proteção anti-desativação: bloqueia APENAS a página do Winners nos Ajustes
        if (pkg in SETTINGS_PACKAGES) {
            if (settingsSelfProtectEnabled && System.currentTimeMillis() > tempSettingsUnlockUntilMs) {
                inspectSettingsForWinnersPage(event)
            }
            lastKnownPkg = pkg
            return
        }

        if (pkg in SYSTEM_EXCLUDED_PACKAGES) {
            lastKnownPkg = pkg
            return
        }

        val now = System.currentTimeMillis()
        if (pkg in PINTEREST_PACKAGES) {
            lastPinterestSeenMs = now
        }

        // 1. Limite diário de aplicativo (quando excedido)
        val appLimit = activeAppLimits[pkg]
        if (appLimit != null) {
            if (now - lastUsagePollMs > 12_000L) {
                lastUsagePollMs = now
                scope.launch {
                    cachedUsageMap = UsageStatsHelper.getTodayUsageByPackage(this@RunsBrowserShieldService)
                }
            }
            val usedMin = cachedUsageMap[pkg] ?: appLimit.usedTodayMinutes
            if (usedMin >= appLimit.dailyLimitMinutes) {
                enforceBlock(
                    ruleKind = "app_limit",
                    ruleKey = appLimit.packageName,
                    targetLabel = appLimit.appLabel,
                    reason = "Limite diário de ${appLimit.dailyLimitMinutes} min atingido ($usedMin min usados)."
                )
                lastKnownPkg = pkg
                return
            }
        }

        // 2. Bloqueio de TODOS os links externos abertos a partir do Pinterest
        if (pinterestLinkBlockEnabled && pkg in PINTEREST_PACKAGES) {
            if (detectExternalLinkInsidePinterest(event)) {
                enforceBlock(
                    ruleKind = "pinterest_link",
                    ruleKey = "pinterest_external_link",
                    targetLabel = "Link externo no Pinterest",
                    reason = "Links externos dentro do Pinterest estão bloqueados pelo Winners."
                )
                lastKnownPkg = pkg
                return
            }
        }

        // Se o utilizador acabou de sair do Pinterest diretamente para um navegador / Custom Tab
        if (pinterestLinkBlockEnabled &&
            pkg in BROWSER_PACKAGES &&
            lastKnownPkg in PINTEREST_PACKAGES &&
            now - lastPinterestSeenMs in 0..3_000L
        ) {
            enforceBlock(
                ruleKind = "pinterest_link",
                ruleKey = "pinterest_custom_tab",
                targetLabel = "Link externo do Pinterest",
                reason = "Abertura de links externos a partir do Pinterest bloqueada pelo Winners."
            )
            lastKnownPkg = pkg
            return
        }

        lastKnownPkg = pkg

        // 3. Inspeção de navegadores (URLs, buscas e abas já abertas)
        if (pkg !in BROWSER_PACKAGES) return
        if (activeDomains.isEmpty() && activeKeywords.isEmpty()) return

        val root = rootInActiveWindow ?: return
        var extractedUrlBar = ""
        var extractedTitle = ""
        try {
            val (urlBar, title) = extractBrowserSignals(root, pkg)
            extractedUrlBar = urlBar
            extractedTitle = title
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching { root.recycle() }
            }
        }

        val eventText = event.text?.joinToString(" ")?.take(300).orEmpty()
        val combinedSignal = listOf(extractedUrlBar, eventText)
            .filter { it.isNotBlank() }
            .joinToString(" ")

        if (combinedSignal.isBlank() && extractedTitle.isBlank()) return

        val matched = DnsRuleMatcher.matchUrlOrTextDetailed(
            rawUrlOrBar = combinedSignal,
            pageTitle = extractedTitle,
            blockedDomains = activeDomains,
            blockedKeywords = activeKeywords
        ) ?: return

        enforceBlock(
            ruleKind = matched.kind,
            ruleKey = matched.ruleKey,
            targetLabel = extractedUrlBar.ifBlank { matched.ruleKey }.take(90),
            reason = when (matched.kind) {
                "domain" -> "Site ou link bloqueado: ${matched.ruleKey}"
                "keyword" -> "Busca ou termo bloqueado: ${matched.ruleKey}"
                else -> "Conteúdo bloqueado pelo Escudo Winners"
            }
        )
    }

    private fun inspectSettingsForWinnersPage(event: AccessibilityEvent) {
        val root = rootInActiveWindow ?: return
        val texts = mutableListOf<String>()
        try {
            val eventJoined = event.text?.joinToString(" ").orEmpty()
            if (eventJoined.isNotBlank()) texts.add(eventJoined)

            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0
            while (queue.isNotEmpty() && visited < 40) {
                val node = queue.removeFirst()
                visited++
                if (!node.isPassword) {
                    val t = node.text?.toString()?.trim().orEmpty()
                    val cd = node.contentDescription?.toString()?.trim().orEmpty()
                    if (t.isNotBlank()) texts.add(t)
                    if (cd.isNotBlank()) texts.add(cd)
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.addLast(it) }
                }
                if (node !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching { root.recycle() }
            }
        }

        if (texts.isEmpty()) return
        val fullLower = texts.joinToString(" ").lowercase()
        val mentionsWinners = fullLower.contains("winners") ||
            fullLower.contains(packageName.lowercase())
        if (!mentionsWinners) return

        val isSensitiveManagementScreen = SETTINGS_SENSITIVE_KEYWORDS.any { it in fullLower }
        if (!isSensitiveManagementScreen) return

        enforceBlock(
            ruleKind = "tamper_blocked",
            ruleKey = "winners_settings_page",
            targetLabel = "Ajustes do Winners",
            reason = "Esta página está protegida. Desbloqueie temporariamente com PIN dentro do Winners."
        )
    }

    private fun detectExternalLinkInsidePinterest(event: AccessibilityEvent): Boolean {
        val className = event.className?.toString().orEmpty().lowercase()
        if (className.contains("webview") || className.contains("browseractivity") || className.contains("inappbrowser")) {
            return true
        }

        val root = rootInActiveWindow ?: return false
        var foundExternal = false
        try {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0
            while (queue.isNotEmpty() && visited < 55) {
                val node = queue.removeFirst()
                visited++
                val cls = node.className?.toString().orEmpty().lowercase()
                if (cls.contains("webview")) {
                    foundExternal = true
                    break
                }
                if (!node.isPassword) {
                    val txt = node.text?.toString()?.trim().orEmpty().lowercase()
                    if (txt.isNotBlank() && isExternalUrlNotPinterest(txt)) {
                        foundExternal = true
                        break
                    }
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.addLast(it) }
                }
                if (node !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching { root.recycle() }
            }
        }
        return foundExternal
    }

    private fun isExternalUrlNotPinterest(text: String): Boolean {
        val trimmed = text.trim()
        val hasHttp = trimmed.startsWith("http://") || trimmed.startsWith("https://")
        val match = EXTERNAL_URL_REGEX.find(trimmed) ?: return false
        val host = match.groupValues.getOrNull(1)?.lowercase()?.removePrefix("www.") ?: return false
        if (host.contains("pinterest.") || host == "pin.it" || host.endsWith(".pinimg.com") || host == "pinimg.com") {
            return false
        }
        return hasHttp || (trimmed.length <= 90 && trimmed.contains('.') && !trimmed.contains(' '))
    }

    private fun enforceBlock(
        ruleKind: String,
        ruleKey: String,
        targetLabel: String,
        reason: String
    ) {
        val now = System.currentTimeMillis()
        val debounceKey = "$ruleKind:$ruleKey"
        if (now - lastTriggerMs < 1_800L && lastTriggeredKey == debounceKey) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }
        val repeatedRapidly = (now - lastTriggerMs < 4_500L)
        lastTriggerMs = now
        lastTriggeredKey = debounceKey

        performGlobalAction(
            if (repeatedRapidly || ruleKind == "tamper_blocked" || ruleKind == "visual_adult") {
                GLOBAL_ACTION_HOME
            } else {
                GLOBAL_ACTION_BACK
            }
        )

        ContentShieldActivity.launch(
            context = this,
            blockedTarget = targetLabel,
            reason = reason
        )

        scope.launch {
            val repo = (applicationContext as RunsApplication).repository
            when (ruleKind) {
                "app_limit" -> {
                    repo.logEvent("APP_BLOCKED", targetLabel, reason)
                    repo.recordMascotEvent("APP_BLOCKED", "ALERTA", reason)
                }
                "tamper_blocked" -> {
                    repo.logEvent("TAMPER_BLOCKED", targetLabel, reason)
                    repo.recordMascotEvent("TAMPER_BLOCKED", "ALERTA", "Tentativa de desativar o Winners bloqueada!")
                }
                "pinterest_link" -> {
                    repo.logEvent("PINTEREST_LINK_BLOCKED", targetLabel, reason)
                    repo.recordMascotEvent("PINTEREST_LINK_BLOCKED", "ALERTA", reason)
                }
                "visual_adult" -> {
                    // Evento já registado pelo WinnersVisualShieldService
                }
                else -> {
                    repo.recordRuleBlocked(
                        kind = ruleKind,
                        ruleKey = ruleKey,
                        targetLabel = targetLabel,
                        detail = "$reason (Escudo de Navegador)"
                    )
                }
            }
        }
    }

    private fun extractBrowserSignals(
        root: AccessibilityNodeInfo,
        pkg: String
    ): Pair<String, String> {
        for (viewId in ADDRESS_BAR_VIEW_IDS) {
            val nodes = runCatching {
                root.findAccessibilityNodeInfosByViewId(viewId.replace("{pkg}", pkg))
            }.getOrDefault(emptyList())
            for (node in nodes) {
                val txt = if (!node.isPassword) node.text?.toString()?.trim().orEmpty() else ""
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runCatching { node.recycle() }
                }
                if (txt.isNotBlank() && !isGenericPlaceholder(txt)) {
                    return txt to findPageTitle(root)
                }
            }
        }

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var urlCandidate = ""
        var titleCandidate = ""

        while (queue.isNotEmpty() && visited < 45) {
            val current = queue.removeFirst()
            visited++
            if (!current.isPassword) {
                val cls = current.className?.toString().orEmpty()
                val text = current.text?.toString()?.trim().orEmpty()
                if (text.isNotBlank() && !isGenericPlaceholder(text)) {
                    val looksLikeUrlOrBar = cls.contains("EditText") ||
                        current.isEditable ||
                        text.contains('.') ||
                        text.startsWith("http", ignoreCase = true)
                    if (urlCandidate.isEmpty() && looksLikeUrlOrBar) {
                        urlCandidate = text.take(400)
                    } else if (titleCandidate.isEmpty() && text.length in 3..140) {
                        titleCandidate = text
                    }
                }
            }
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.addLast(it) }
            }
            if (current !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                runCatching { current.recycle() }
            }
        }
        return urlCandidate to titleCandidate
    }

    private fun findPageTitle(root: AccessibilityNodeInfo): String {
        for (titleId in TITLE_VIEW_IDS) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(titleId) }.getOrDefault(emptyList())
            for (n in nodes) {
                val txt = if (!n.isPassword) n.text?.toString()?.trim().orEmpty() else ""
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runCatching { n.recycle() }
                }
                if (txt.isNotBlank()) return txt.take(140)
            }
        }
        return ""
    }

    private fun isGenericPlaceholder(text: String): Boolean {
        val lower = text.lowercase().trim()
        return lower == "pesquisar ou digitar endereço" ||
            lower == "search or type web address" ||
            lower == "search or type url" ||
            lower == "pesquisar no google"
    }

    private fun startSnapshotLoop() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (visualSnapshotJob?.isActive == true) return
        visualShieldPaused = false
        WinnersVisualShieldService.updateExternalStatus {
            it.copy(
                isRunning = true,
                isPaused = false,
                mode = VisualShieldMode.ACCESSIBILITY_SNAPSHOT,
                lastError = null
            )
        }
        visualSnapshotJob = scope.launch {
            while (isActive) {
                val intervalMs = (visualShieldIntervalSec.coerceIn(7, 20) * 1000L)
                delay(intervalMs)
                if (visualShieldPaused || isAnalyzingSnapshot) continue
                if (!shouldCaptureCurrentScreen()) continue
                triggerSingleAccessibilitySnapshot()
            }
        }
    }

    private fun stopSnapshotLoop(updatePrefs: Boolean) {
        visualSnapshotJob?.cancel()
        visualSnapshotJob = null
        visualShieldPaused = false
        isAnalyzingSnapshot = false
        lastSnapshotHash = 0L
        WinnersVisualShieldService.updateExternalStatus { current ->
            if (current.mode == VisualShieldMode.ACCESSIBILITY_SNAPSHOT) {
                current.copy(isRunning = false, isPaused = false, lastError = null)
            } else current
        }
        if (updatePrefs) {
            scope.launch {
                (applicationContext as RunsApplication).preferences.setVisualShieldDesired(false)
            }
        }
    }

    private fun toggleSnapshotPause() {
        val next = !visualShieldPaused
        visualShieldPaused = next
        WinnersVisualShieldService.updateExternalStatus {
            if (it.mode == VisualShieldMode.ACCESSIBILITY_SNAPSHOT) {
                it.copy(isPaused = next)
            } else it
        }
    }

    private fun shouldCaptureCurrentScreen(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isInteractive) return false
        val km = getSystemService(KeyguardManager::class.java)
        if (km != null && km.isKeyguardLocked) return false
        val pkg = currentForegroundPackage
        if (pkg.isBlank() || pkg == packageName) return false
        if (pkg in SYSTEM_EXCLUDED_PACKAGES || pkg in SETTINGS_PACKAGES) return false
        return true
    }

    private fun triggerSingleAccessibilitySnapshot() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        isAnalyzingSnapshot = true
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val hwBuffer = screenshot.hardwareBuffer
                        val colorSpace = screenshot.colorSpace
                        val scaledBitmap: Bitmap? = try {
                            val wrapped = Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                            val software = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                            wrapped?.recycle()
                            software?.let { scaleDownSnapshot(it, maxDim = 512) }
                        } catch (e: Exception) {
                            Log.w(TAG, "Snapshot conversion failed", e)
                            null
                        } finally {
                            runCatching { hwBuffer.close() }
                        }

                        if (scaledBitmap == null) {
                            isAnalyzingSnapshot = false
                            return
                        }

                        scope.launch {
                            try {
                                val frameHash = computeSnapshotHash(scaledBitmap)
                                if (frameHash == lastSnapshotHash) {
                                    return@launch
                                }
                                lastSnapshotHash = frameHash
                                analyzeSnapshotBitmap(scaledBitmap)
                            } finally {
                                runCatching { scaledBitmap.recycle() }
                                isAnalyzingSnapshot = false
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        isAnalyzingSnapshot = false
                        when (errorCode) {
                            ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT,
                            ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY -> Unit
                            ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> {
                                // App bancária ou janela protegida pelo sistema: ignora silenciosamente.
                            }
                            else -> {
                                WinnersVisualShieldService.updateExternalStatus {
                                    it.copy(
                                        lastCheckedAtMs = System.currentTimeMillis(),
                                        lastError = "Leitura pontual pausada temporariamente."
                                    )
                                }
                            }
                        }
                    }
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "takeScreenshot threw", e)
            isAnalyzingSnapshot = false
        }
    }

    private suspend fun analyzeSnapshotBitmap(bitmap: Bitmap) {
        val app = applicationContext as RunsApplication
        try {
            val analysis = WinnersAiEngine.analyzeScreenFrame(bitmap)
            val now = System.currentTimeMillis()
            val fgPkg = currentForegroundPackage.ifBlank { "Ecrã atual" }

            WinnersVisualShieldService.updateExternalStatus {
                it.copy(
                    isRunning = true,
                    isPaused = visualShieldPaused,
                    mode = VisualShieldMode.ACCESSIBILITY_SNAPSHOT,
                    lastCheckedAtMs = now,
                    lastVerdict = analysis.verdict,
                    lastMessage = analysis.shortMessagePt,
                    lastError = null
                )
            }

            when (analysis.verdict) {
                VisualVerdict.ADULT_EXPLICIT -> {
                    if (analysis.confidence >= 60 && now - lastVisualExplicitMs > 4_000L) {
                        lastVisualExplicitMs = now
                        WinnersVisualShieldService.updateExternalStatus {
                            it.copy(blocksToday = it.blocksToday + 1)
                        }
                        val msg = analysis.shortMessagePt
                        enforceBlock(
                            ruleKind = "visual_adult",
                            ruleKey = "visual_ai_block",
                            targetLabel = fgPkg,
                            reason = msg
                        )
                        FloatingMascotOverlayService.wake(
                            context = this,
                            emotionKey = "ALERTA",
                            message = msg,
                            expressionKey = "alert_pulse"
                        )
                        app.repository.logEvent("VISUAL_ADULT_BLOCKED", fgPkg, "IA detetou ${analysis.category} (${analysis.confidence}%)")
                        app.repository.recordMascotEvent("VISUAL_ADULT_BLOCKED", "ALERTA", msg)
                        app.repository.addCoachMessage("COACH", msg, "ALERTA")
                    }
                }

                VisualVerdict.SUGGESTIVE -> {
                    if (analysis.confidence >= 65 && now - lastVisualSuggestiveMs > 20_000L) {
                        lastVisualSuggestiveMs = now
                        val msg = analysis.shortMessagePt
                        FloatingMascotOverlayService.wake(
                            context = this,
                            emotionKey = "SUSPEITO",
                            message = msg,
                            expressionKey = "alert_pulse"
                        )
                        app.repository.logEvent("VISUAL_SUGGESTIVE_WARNING", fgPkg, "IA detetou conteúdo sugestivo (${analysis.confidence}%)")
                        app.repository.recordMascotEvent("VISUAL_SUGGESTIVE_WARNING", "SUSPEITO", msg)
                        app.repository.addCoachMessage("COACH", msg, "SUSPEITO")
                    }
                }

                VisualVerdict.SAFE -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Visual snapshot AI error", e)
            WinnersVisualShieldService.updateExternalStatus {
                it.copy(
                    lastCheckedAtMs = System.currentTimeMillis(),
                    lastError = "Análise visual temporariamente indisponível."
                )
            }
        }
    }

    private fun scaleDownSnapshot(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(src.width, src.height)
        if (maxSide <= maxDim) return src
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val dstW = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val dstH = (src.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, dstW, dstH, true)
        if (scaled != src) src.recycle()
        return scaled
    }

    private fun computeSnapshotHash(bmp: Bitmap): Long {
        var h = 1125899906842597L
        val stepX = max(1, bmp.width / 8)
        val stepY = max(1, bmp.height / 8)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                h = 31L * h + bmp.getPixel(x, y).toLong()
                x += stepX
            }
            y += stepY
        }
        return h
    }

    override fun onInterrupt() {
        stopSnapshotLoop(updatePrefs = false)
        _isConnected.value = false
    }

    override fun onDestroy() {
        stopSnapshotLoop(updatePrefs = false)
        instance = null
        _isConnected.value = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BrowserShieldSvc"
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        private var instance: RunsBrowserShieldService? = null

        @Volatile
        var currentForegroundPackage: String = ""
            private set

        fun isAccessibilitySnapshotSupported(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        fun startAccessibilityVisualShield(): Boolean {
            val svc = instance ?: return false
            if (!isAccessibilitySnapshotSupported()) return false
            svc.startSnapshotLoop()
            return true
        }

        fun togglePauseAccessibilityVisualShield(): Boolean {
            val svc = instance ?: return false
            svc.toggleSnapshotPause()
            return true
        }

        fun stopAccessibilityVisualShield(): Boolean {
            val svc = instance ?: return false
            svc.stopSnapshotLoop(updatePrefs = true)
            return true
        }

        fun enforceVisualBlock(targetLabel: String, reason: String): Boolean {
            val svc = instance ?: return false
            svc.enforceBlock(
                ruleKind = "visual_adult",
                ruleKey = "visual_ai_block",
                targetLabel = targetLabel,
                reason = reason
            )
            return true
        }

        private val SETTINGS_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings"
        )

        private val SETTINGS_SENSITIVE_KEYWORDS = listOf(
            "desinstalar",
            "uninstall",
            "forçar parada",
            "force stop",
            "limpar dados",
            "clear data",
            "acessibilidade",
            "accessibility",
            "admin",
            "sobrepor",
            "overlay",
            "permiss",
            "vpn",
            "informações do app",
            "app info",
            "uso de bateria",
            "battery"
        )

        private val SYSTEM_EXCLUDED_PACKAGES = setOf(
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.systemui"
        )

        private val PINTEREST_PACKAGES = setOf(
            "com.pinterest",
            "com.pinterest.twa"
        )

        private val EXTERNAL_URL_REGEX = Regex("(?:https?://)?([a-z0-9-]+(?:\\.[a-z0-9-]+)+)(?:/|\\?|#|$)")

        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
            "com.google.android.googlequicksearchbox",
            "com.brave.browser",
            "com.microsoft.emmx",
            "org.mozilla.firefox",
            "org.mozilla.fenix",
            "org.mozilla.focus",
            "com.sec.android.app.sbrowser",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.opera.gx",
            "com.duckduckgo.mobile.android",
            "com.vivaldi.browser",
            "com.kiwibrowser.browser",
            "com.UCMobile.intl",
            "mark.via.gp"
        )

        private val ADDRESS_BAR_VIEW_IDS = listOf(
            "{pkg}:id/url_bar",
            "{pkg}:id/location_bar_status",
            "{pkg}:id/omnibox_text_input",
            "{pkg}:id/mozac_browser_toolbar_url_view",
            "{pkg}:id/url_field",
            "{pkg}:id/search_box_text",
            "{pkg}:id/search_src_text",
            "{pkg}:id/address_bar_edit_text",
            "com.android.chrome:id/url_bar",
            "com.brave.browser:id/url_bar",
            "com.microsoft.emmx:id/url_bar",
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "com.duckduckgo.mobile.android:id/omnibarTextInput",
            "com.google.android.googlequicksearchbox:id/googleapp_search_box"
        )

        private val TITLE_VIEW_IDS = listOf(
            "com.android.chrome:id/title",
            "org.mozilla.firefox:id/mozac_browser_toolbar_title_view"
        )

        fun isEnabledInSystem(context: Context): Boolean {
            if (_isConnected.value) return true
            val expected = ComponentName(context, RunsBrowserShieldService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = ComponentName.unflattenFromString(splitter.next())
                if (component == expected) return true
            }
            return false
        }

        fun openAccessibilitySettings(context: Context): Boolean {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching { context.startActivity(intent) }.isSuccess
        }
    }
}
