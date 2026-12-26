package com.example.guardian

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.RunsApplication
import com.example.data.local.AppLimitEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Escudo imediato de Navegador e Apps via AccessibilityService:
 * - Intercepta URLs na barra de endereços, termos de pesquisa (?q=...) e abas já abertas
 *   em navegadores populares, bloqueando na primeira tentativa antes do carregamento completo.
 * - Aplica limites diários de uso por aplicativo em tempo real.
 *
 * Conformidade rigorosa com Google Play Policy:
 * - Nunca inspeciona Configurações do Android (`com.android.settings`), campos de senha
 *   ou o próprio app Runs.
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
    private var lastTriggerMs: Long = 0L

    @Volatile
    private var lastTriggeredKey: String = ""

    @Volatile
    private var cachedUsageMap: Map<String, Int> = emptyMap()

    @Volatile
    private var lastUsagePollMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
        val app = applicationContext as RunsApplication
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
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString()?.trim() ?: return
        if (pkg.isBlank() || pkg == packageName || pkg in EXCLUDED_PACKAGES) return

        // 1. Limite diário de aplicativo (quando excedido)
        val appLimit = activeAppLimits[pkg]
        if (appLimit != null) {
            val now = System.currentTimeMillis()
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
                return
            }
        }

        // 2. Inspeção exclusiva em navegadores conhecidos (URLs, buscas e abas já abertas)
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

        // Também captura texto recém-digitado na barra de endereço/pesquisa se o nó raiz atrasar 1 frame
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
                else -> "Conteúdo bloqueado pelo Escudo Runs"
            }
        )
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

        performGlobalAction(if (repeatedRapidly) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)

        ContentShieldActivity.launch(
            context = this,
            blockedTarget = targetLabel,
            reason = reason
        )

        scope.launch {
            val repo = (applicationContext as RunsApplication).repository
            if (ruleKind == "app_limit") {
                repo.logEvent("APP_BLOCKED", targetLabel, reason)
                repo.recordMascotEvent("APP_BLOCKED", "ALERTA", reason)
            } else {
                repo.recordRuleBlocked(
                    kind = ruleKind,
                    ruleKey = ruleKey,
                    targetLabel = targetLabel,
                    detail = "$reason (Escudo de Navegador)"
                )
            }
        }
    }

    private fun extractBrowserSignals(
        root: AccessibilityNodeInfo,
        pkg: String
    ): Pair<String, String> {
        // Primeiro tenta IDs oficiais conhecidos da barra de endereços (mais rápido e preciso)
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

        // Varredura limitada (máx 45 nós) por EditText visível / título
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

    override fun onInterrupt() {
        _isConnected.value = false
    }

    override fun onDestroy() {
        _isConnected.value = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val EXCLUDED_PACKAGES = setOf(
            "com.android.settings",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.systemui"
        )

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
