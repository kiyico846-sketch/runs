package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BlockedDomainEntity
import com.example.data.local.BlockedKeywordEntity
import com.example.data.local.ScreenScheduleEntity
import com.example.guardian.InstalledAppInfo
import com.example.guardian.ProtectionPreset
import com.example.ui.RunsUiState
import com.example.ui.components.*
import com.example.ui.theme.RunsTheme

@Composable
fun ProtectionScreen(
    state: RunsUiState,
    onRequestToggleVpn: () -> Unit,
    onAddDomain: (String, String) -> Unit,
    onToggleDomain: (BlockedDomainEntity) -> Unit,
    onAddKeyword: (String) -> Unit,
    onToggleKeyword: (BlockedKeywordEntity) -> Unit,
    onSaveAppLimit: (InstalledAppInfo, Int) -> Unit,
    onAddSchedule: (String, Int, Int, Int, Int, String) -> Unit,
    onToggleSchedule: (ScreenScheduleEntity) -> Unit,
    onDeleteSchedule: (ScreenScheduleEntity) -> Unit,
    onStartFocus: (Int) -> Unit,
    onCancelFocus: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBrowserShieldSettings: () -> Unit = {},
    onOpenPersistenceSettings: () -> Unit = {},
    onStartVisualShield: () -> Unit = {},
    onTogglePauseVisualShield: () -> Unit = {},
    onStopVisualShield: () -> Unit = {},
    onSetVisualScanInterval: (Int) -> Unit = {},
    onTogglePinterestLinkBlock: (Boolean) -> Unit = {},
    onToggleSettingsSelfProtect: (Boolean) -> Unit = {},
    onRequestTempSettingsUnlock: () -> Unit = {},
    onApplyPreset: (ProtectionPreset) -> Unit = {}
) {
    val haptics = rememberRunsHaptics()
    var showDetails by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showLimitations by remember { mutableStateOf(false) }
    var domainInput by remember { mutableStateOf("") }
    var keywordInput by remember { mutableStateOf("") }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var selectedAppForLimit by remember { mutableStateOf<InstalledAppInfo?>(null) }

    val tabs = listOf("Domínios", "Palavras", "Apps", "Agendas")
    val activeDomains = state.domains.count { it.isEnabled }
    val activeKeywords = state.keywords.count { it.isEnabled }
    val activePreset = state.protectionPreset
    val totalFocusSec = (state.focusDurationMin * 60L).coerceAtLeast(1L)
    val focusProgress = if (state.focusRemainingSeconds > 0L) {
        1f - (state.focusRemainingSeconds.toFloat() / totalFocusSec.toFloat())
    } else 0f

    val statusLabel = when {
        activePreset == ProtectionPreset.LEVE -> "Suave"
        state.isVpnActive -> "Protegido"
        else -> "Falta 1 passo"
    }
    val statusColor = when {
        activePreset == ProtectionPreset.LEVE -> RunsTheme.colors.coach
        state.isVpnActive -> RunsTheme.colors.success
        else -> RunsTheme.colors.warning
    }
    val statusSentence = when {
        activePreset == ProtectionPreset.LEVE -> "Avisos gentis ativos. Liga um modo mais forte quando precisares."
        state.isVpnActive -> "Modo ${activePreset.labelPt} ativo. ${state.blockedTodayCount} tentações barradas hoje."
        else -> "Escolheste o modo ${activePreset.labelPt}. Só falta ligar o filtro principal."
    }

    val pendingStepTitle: String?
    val pendingStepAction: (() -> Unit)?
    val pendingStepButtonLabel: String
    when {
        activePreset.requiresVpn && !state.isVpnActive -> {
            pendingStepTitle = "Ativar filtro principal do modo ${activePreset.labelPt}"
            pendingStepAction = onRequestToggleVpn
            pendingStepButtonLabel = "Ativar"
        }
        activePreset != ProtectionPreset.LEVE && !state.permissions.isBrowserShieldEnabled -> {
            pendingStepTitle = "Ativar escudo para buscas e apps"
            pendingStepAction = onOpenBrowserShieldSettings
            pendingStepButtonLabel = "Configurar"
        }
        activePreset == ProtectionPreset.BLINDADO && !state.permissions.isDeviceAdminActive -> {
            pendingStepTitle = "Proteger contra desinstalação acidental"
            pendingStepAction = onOpenPersistenceSettings
            pendingStepButtonLabel = "Reforçar"
        }
        else -> {
            pendingStepTitle = null
            pendingStepAction = null
            pendingStepButtonLabel = ""
        }
    }

    val statusTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier = Modifier.fillMaxSize()) {
        Ios27AmbientOrbBackdrop(
            primaryOrb = MaterialTheme.colorScheme.primary,
            secondaryOrb = RunsTheme.colors.coach,
            tertiaryOrb = RunsTheme.colors.skyAccent
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp + statusTopInset, bottom = 112.dp + navBottomInset),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // Cabeçalho limpo e direto
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Proteção",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = statusSentence,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(label = statusLabel, dotColor = statusColor)
            }
        }

        // 3 Modos Simples: Leve, Equilibrado, Blindado
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProtectionPreset.entries.forEach { preset ->
                    ProtectionPresetCard(
                        preset = preset,
                        selected = activePreset == preset,
                        onClick = {
                            haptics.confirm()
                            onApplyPreset(preset)
                        }
                    )
                }
            }
        }

        // Lembrete curto de 1 linha apenas quando há um passo pendente
        if (pendingStepTitle != null && pendingStepAction != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = RunsTheme.colors.warningContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, RunsTheme.colors.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = RunsTheme.colors.warning
                        )
                        Text(
                            text = pendingStepTitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                haptics.confirm()
                                pendingStepAction()
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("protection_pending_step_button")
                        ) {
                            Text(pendingStepButtonLabel, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Card compacto de Sessão de Foco
        item {
            Ios27GlassCard(
                modifier = Modifier.runsStaggeredEntrance(1),
                cornerRadius = 28.dp,
                tintAccent = if (state.focusRemainingSeconds > 0L) MaterialTheme.colorScheme.primary else null
            ) {
                Text("Sessão de foco", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                if (state.focusRemainingSeconds > 0L) {
                    FocusArcGauge(
                        progress = focusProgress,
                        timeText = formatSecondsMmSs(state.focusRemainingSeconds),
                        label = "${state.focusDurationMin} min · em andamento",
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                    OutlinedButton(
                        onClick = onCancelFocus,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("focus_cancel_button")
                    ) {
                        Text("Encerrar sessão")
                    }
                } else {
                    Text(
                        text = "Escolhe um bloco curto para ficar longe de distrações:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 25, 45, 60).forEach { min ->
                            FilledTonalButton(
                                onClick = {
                                    haptics.confirm()
                                    onStartFocus(min)
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("focus_preset_$min")
                            ) {
                                Text("${min}m", style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                            }
                        }
                    }
                }
            }
        }

        // Acordeão único recolhido por defeito: "Personalizar detalhes"
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.9.dp, RunsTheme.colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .clickable {
                        haptics.tick()
                        showDetails = !showDetails
                    }
                    .testTag("protection_customize_accordion")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Personalizar detalhes",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${activeDomains + activeKeywords} regras · limites de apps, agendas e escudos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showDetails) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (showDetails) "Fechar detalhes" else "Abrir detalhes",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (showDetails) {
            // Controles individuais recolhidos (para utilizadores avançados)
            item {
                val unlockActive = state.tempSettingsUnlockUntilMs > System.currentTimeMillis()
                val unlockMinLeft = if (unlockActive) {
                    ((state.tempSettingsUnlockUntilMs - System.currentTimeMillis()) / 60_000L + 1L).coerceAtLeast(1L)
                } else 0L
                val vs = state.visualShieldStatus

                InsetGroupedSection(title = "Escudos individuais") {
                    DetailSwitchRow(
                        title = "Filtro principal de sites",
                        subtitle = if (state.isVpnActive) "Ligado (funciona em abas anónimas)" else "Desligado",
                        checked = state.isVpnActive,
                        onCheckedChange = {
                            haptics.confirm()
                            onRequestToggleVpn()
                        },
                        testTag = "protection_vpn_switch"
                    )
                    InsetDivider()
                    DetailActionRow(
                        title = "Escudo de buscas e navegador",
                        subtitle = if (state.permissions.isBrowserShieldEnabled) "Ativo" else "Pendente de permissão",
                        buttonLabel = if (state.permissions.isBrowserShieldEnabled) "Gerir" else "Ativar",
                        onClick = {
                            haptics.confirm()
                            onOpenBrowserShieldSettings()
                        },
                        testTag = "protection_browser_shield_button"
                    )
                    InsetDivider()
                    DetailSwitchRow(
                        title = "Bloquear links no Pinterest",
                        subtitle = "Impede abrir links externos dentro do Pinterest",
                        checked = state.pinterestLinkBlockEnabled,
                        onCheckedChange = {
                            haptics.confirm()
                            onTogglePinterestLinkBlock(it)
                        },
                        testTag = "pinterest_link_block_switch"
                    )
                    InsetDivider()
                    DetailSwitchRow(
                        title = "Proteger página do Winners",
                        subtitle = "Dificulta desligar a app nos Ajustes do telemóvel",
                        checked = state.settingsSelfProtectEnabled,
                        onCheckedChange = {
                            haptics.confirm()
                            onToggleSettingsSelfProtect(it)
                        },
                        testTag = "settings_self_protect_switch"
                    )
                    InsetDivider()
                    DetailActionRow(
                        title = "Acesso temporário aos Ajustes",
                        subtitle = if (unlockActive) "Liberado (${unlockMinLeft} min restantes)" else "Abre por 5 minutos se precisares",
                        buttonLabel = if (unlockActive) "Aberto" else "5 min",
                        onClick = {
                            haptics.confirm()
                            onRequestTempSettingsUnlock()
                        },
                        testTag = "temp_unlock_settings_button"
                    )
                    InsetDivider()
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Escudo visual automático",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                val isSnapshotMode = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R
                                Text(
                                    text = when {
                                        vs.isRunning && vs.isPaused -> "Pausado"
                                        vs.isRunning && isSnapshotMode -> "Análise pontual em memória (${state.visualScanIntervalSeconds}s) · sem gravar ecrã"
                                        vs.isRunning -> "A proteger o ecrã (${state.visualScanIntervalSeconds}s)"
                                        isSnapshotMode -> "Verificação pontual em memória a cada ${state.visualScanIntervalSeconds}s · sem gravar ecrã"
                                        else -> "Analisa conteúdo adulto no ecrã"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!vs.isRunning) {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.confirm()
                                        onStartVisualShield()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("start_visual_shield_button")
                                ) {
                                    Text("Ligar")
                                }
                            }
                        }
                        if (vs.isRunning) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(7, 10, 15).forEach { sec ->
                                    FilterChip(
                                        selected = state.visualScanIntervalSeconds == sec,
                                        onClick = { onSetVisualScanInterval(sec) },
                                        label = { Text("${sec}s") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onTogglePauseVisualShield,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("pause_visual_shield_button")
                                ) {
                                    Text(if (vs.isPaused) "Retomar" else "Pausar")
                                }
                                OutlinedButton(
                                    onClick = onStopVisualShield,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("stop_visual_shield_button")
                                ) {
                                    Text("Parar", color = RunsTheme.colors.danger)
                                }
                            }
                        }
                    }
                    InsetDivider()
                    DetailActionRow(
                        title = "Reinício & anti-desinstalação",
                        subtitle = "Ajustes avançados de permanência",
                        buttonLabel = "Abrir",
                        onClick = {
                            haptics.tick()
                            onOpenPersistenceSettings()
                        },
                        testTag = "protection_persistence_card"
                    )
                }
            }

            // Abas de Regras (Domínios, Palavras, Apps, Agendas)
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = selectedTab == index,
                            onClick = {
                                haptics.tick()
                                selectedTab = index
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("protection_tab_$index")
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = domainInput,
                                onValueChange = { domainInput = it },
                                placeholder = { Text("exemplo.com ou link") },
                                shape = RoundedCornerShape(16.dp),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("domain_input")
                            )
                            FilledIconButton(
                                onClick = {
                                    if (domainInput.isNotBlank()) {
                                        onAddDomain(domainInput, "personalizado")
                                        domainInput = ""
                                    }
                                },
                                modifier = Modifier.size(48.dp).testTag("add_domain_button")
                            ) {
                                Icon(RunsSymbols.PlusThin, contentDescription = "Adicionar domínio", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    item {
                        InsetGroupedSection(
                            title = "Domínios bloqueados (${state.domains.size})",
                            footer = "Lista fixa: sites adicionados não podem ser apagados."
                        ) {
                            state.domains.forEachIndexed { idx, item ->
                                if (idx > 0) InsetDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.domain, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${item.category}" + if (item.hitCount > 0) " · ${item.hitCount} bloq." else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AppleSwitch(checked = item.isEnabled, onCheckedChange = { onToggleDomain(item) })
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = keywordInput,
                                onValueChange = { keywordInput = it },
                                placeholder = { Text("Nova palavra-chave") },
                                shape = RoundedCornerShape(16.dp),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("keyword_input")
                            )
                            FilledIconButton(
                                onClick = {
                                    if (keywordInput.isNotBlank()) {
                                        onAddKeyword(keywordInput)
                                        keywordInput = ""
                                    }
                                },
                                modifier = Modifier.size(48.dp).testTag("add_keyword_button")
                            ) {
                                Icon(RunsSymbols.PlusThin, contentDescription = "Adicionar palavra-chave", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    item {
                        InsetGroupedSection(title = "Palavras-chave (${state.keywords.size})") {
                            state.keywords.forEachIndexed { idx, kw ->
                                if (idx > 0) InsetDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(kw.keyword, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    AppleSwitch(checked = kw.isEnabled, onCheckedChange = { onToggleKeyword(kw) })
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (!state.permissions.hasUsageAccess) {
                        item {
                            EmptyStatePanel(
                                icon = RunsSymbols.AppGrid,
                                title = "Acesso ao tempo de uso",
                                description = "Permite ver quanto tempo passas em cada app e definir limites diários.",
                                actionLabel = "Autorizar",
                                onAction = onOpenUsageAccessSettings
                            )
                        }
                    }
                    if (state.appLimits.isNotEmpty()) {
                        item {
                            InsetGroupedSection(title = "Limites ativos") {
                                state.appLimits.forEachIndexed { idx, limit ->
                                    if (idx > 0) InsetDivider()
                                    val realUsage = state.installedApps.firstOrNull { it.packageName == limit.packageName }?.usedTodayMinutes ?: limit.usedTodayMinutes
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(limit.appLabel, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "${realUsage}m hoje · limite ${limit.dailyLimitMinutes}m",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (realUsage >= limit.dailyLimitMinutes) RunsTheme.colors.danger else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusPill(label = "Fixo", dotColor = RunsTheme.colors.textTertiary)
                                    }
                                }
                            }
                        }
                    }
                    if (state.installedApps.isNotEmpty()) {
                        item {
                            InsetGroupedSection(title = "Apps instaladas") {
                                state.installedApps.take(20).forEachIndexed { idx, app ->
                                    if (idx > 0) InsetDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .clickable { selectedAppForLimit = app }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(app.label, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = if (state.permissions.hasUsageAccess) "${app.usedTodayMinutes} min hoje" else "Toca para definir limite",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(RunsSymbols.AlarmPlus, contentDescription = "Definir limite", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        Button(
                            onClick = { showScheduleDialog = true },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("add_schedule_button")
                        ) {
                            Icon(RunsSymbols.WindowClock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Novo horário de foco ou sono")
                        }
                    }
                    item {
                        InsetGroupedSection(title = "Agendas (${state.schedules.size})") {
                            state.schedules.forEachIndexed { idx, sch ->
                                if (idx > 0) InsetDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sch.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "%02d:%02d → %02d:%02d · %s".format(
                                                sch.startHour, sch.startMinute, sch.endHour, sch.endMinute,
                                                if (sch.mode == "sono") "Sono" else "Foco"
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AppleSwitch(checked = sch.isEnabled, onCheckedChange = { onToggleSchedule(sch) })
                                    IconButton(onClick = { onDeleteSchedule(sch) }) {
                                        Icon(RunsSymbols.TrashThin, contentDescription = "Excluir agendamento", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Nota técnica escondida dentro do acordeão
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = { showLimitations = !showLimitations },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(RunsSymbols.InfoDot, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (showLimitations) "Ocultar detalhes técnicos" else "Saber mais / limitações técnicas")
                    }
                    AnimatedVisibility(visible = showLimitations) {
                        Surface(
                            color = RunsTheme.colors.warningContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "O filtro local bloqueia tráfego que passa pela VPN do Winners. DNS criptografado externo (DoH/DoT), proxies ou outras VPNs podem contornar esta camada.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }

    selectedAppForLimit?.let { app ->
        var limitMin by remember { mutableFloatStateOf(45f) }
        AlertDialog(
            onDismissRequest = { selectedAppForLimit = null },
            title = { Text("Limite para ${app.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Limite diário: ${limitMin.toInt()} minutos", style = MaterialTheme.typography.titleMedium)
                    Slider(value = limitMin, onValueChange = { limitMin = it }, valueRange = 10f..240f, steps = 22)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveAppLimit(app, limitMin.toInt())
                        selectedAppForLimit = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { selectedAppForLimit = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showScheduleDialog) {
        var title by remember { mutableStateOf("") }
        var startH by remember { mutableFloatStateOf(22f) }
        var endH by remember { mutableFloatStateOf(7f) }
        var mode by remember { mutableStateOf("sono") }
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text("Novo horário") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nome (ex.: Descanso Noturno)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Início: ${startH.toInt()}:00", style = MaterialTheme.typography.bodySmall)
                    Slider(value = startH, onValueChange = { startH = it }, valueRange = 0f..23f)
                    Text("Fim: ${endH.toInt()}:00", style = MaterialTheme.typography.bodySmall)
                    Slider(value = endH, onValueChange = { endH = it }, valueRange = 0f..23f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = mode == "sono", onClick = { mode = "sono" }, label = { Text("Sono") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = mode == "foco", onClick = { mode = "foco" }, label = { Text("Foco") }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddSchedule(title, startH.toInt(), 0, endH.toInt(), 0, mode)
                        showScheduleDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showScheduleDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ProtectionPresetCard(
    preset: ProtectionPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = when (preset) {
        ProtectionPreset.LEVE -> RunsTheme.colors.coach
        ProtectionPreset.EQUILIBRADO -> MaterialTheme.colorScheme.primary
        ProtectionPreset.BLINDADO -> RunsTheme.colors.success
    }
    val icon = when (preset) {
        ProtectionPreset.LEVE -> Icons.Outlined.NotificationsActive
        ProtectionPreset.EQUILIBRADO -> Icons.Outlined.Shield
        ProtectionPreset.BLINDADO -> Icons.Outlined.VerifiedUser
    }
    val bgColor by animateColorAsState(
        if (selected) accent.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surface,
        label = "preset_bg"
    )
    val borderColor by animateColorAsState(
        if (selected) accent.copy(alpha = 0.65f) else Color.Transparent,
        label = "preset_border"
    )

    Ios27GlassCard(
        modifier = Modifier
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick)
            .testTag("protection_preset_${preset.name.lowercase()}"),
        containerColor = if (selected) MaterialTheme.colorScheme.surface else bgColor,
        cornerRadius = 26.dp,
        tintAccent = if (selected) accent else null,
        contentPadding = PaddingValues(0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(if (selected) accent.copy(alpha = 0.06f) else Color.Transparent)
                .border(
                    width = if (selected) 1.5.dp else 0.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(26.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = preset.labelPt,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = if (selected) 0.22f else 0.12f)
                    ) {
                        Text(
                            text = if (selected) "Ativo" else preset.badgePt,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = preset.shortSubtitlePt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = accent)
            )
            }
        }
    }
}

@Composable
private fun DetailSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AppleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun DetailActionRow(
    title: String,
    subtitle: String,
    buttonLabel: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalButton(
            onClick = onClick,
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag(testTag)
        ) {
            Text(buttonLabel, maxLines = 1)
        }
    }
}
