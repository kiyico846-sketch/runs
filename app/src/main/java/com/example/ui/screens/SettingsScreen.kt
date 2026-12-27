package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ThemeMode
import com.example.mascot.MascotEmotion
import com.example.mascot.MascotExpression
import com.example.mascot.MascotVisualStyle
import com.example.ui.RunsUiState
import com.example.ui.UpdateDownloadState
import com.example.ui.components.*
import com.example.ui.theme.RunsTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    state: RunsUiState,
    expandPersistenceTrigger: Int = 0,
    onSetThemeMode: (ThemeMode) -> Unit,
    onPreviewEmotion: (MascotEmotion) -> Unit,
    onSetMascotVisualStyle: (MascotVisualStyle) -> Unit = {},
    onTriggerMascotExpression: (MascotExpression) -> Unit = {},
    onToggleArmsAndLegs: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onOverlaySizeChange: (Int) -> Unit,
    onSetOverlayAutoHide: (Boolean, Int?) -> Unit = { _, _ -> },
    onToggleAutoStartBoot: (Boolean) -> Unit,
    onToggleRestoreOverlayBoot: (Boolean) -> Unit,
    onToggleBootNotify: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onRequestSetPin: () -> Unit,
    onRequestRemovePin: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenBrowserShieldSettings: () -> Unit = {},
    onRequestDefaultAssistant: () -> Unit = {},
    onOpenOverlaySettings: () -> Unit,
    onOpenVpnSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onToggleBackgroundProtection: (Boolean) -> Unit,
    onToggleProactiveMascot: (Boolean) -> Unit = {},
    onMuteMascotOneHour: () -> Unit = {},
    onClearMascotMute: () -> Unit = {},
    onToggleSettingsSelfProtect: (Boolean) -> Unit = {},
    onRequestTempSettingsUnlock: () -> Unit = {},
    onToggleSleepScreenLock: (Boolean) -> Unit,
    onTriggerBedtimeLockNow: () -> Unit,
    onSignOut: () -> Unit,
    onConnectGoogleAccount: () -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onTriggerOneTapUpdate: () -> Unit,
    onCancelApkDownload: () -> Unit,
    onUpdateUserName: (String) -> Unit,
    onUpdateMascotName: (String) -> Unit,
    onUpdateDailyFocusGoal: (Int) -> Unit,
    onReopenOnboarding: () -> Unit,
    onOpenPrivacySummary: () -> Unit
) {
    val haptics = rememberRunsHaptics()
    val listState = rememberLazyListState()
    var editUserName by remember(state.userName) { mutableStateOf(state.userName) }
    var editMascotName by remember(state.mascotName) { mutableStateOf(state.mascotName) }

    // Seções recolhíveis para manter Ajustes minimalista e arejado estilo iOS
    var showProfileEditor by remember { mutableStateOf(false) }
    var showMascotPicker by remember { mutableStateOf(false) }

    LaunchedEffect(expandPersistenceTrigger) {
        if (expandPersistenceTrigger > 0) {
            listState.animateScrollToItem(4)
        }
    }

    LaunchedEffect(state.openUpdateConfigTrigger) {
        if (state.openUpdateConfigTrigger > 0) {
            listState.animateScrollToItem(5)
        }
    }

    val displayUser = state.userName.trim().ifEmpty { "Você" }
    val displayMascot = state.mascotName.trim().ifEmpty { "Winners" }

    val lastCheckText = remember(state.lastUpdateCheckMs) {
        if (state.lastUpdateCheckMs <= 0L) {
            "Nunca verificado"
        } else {
            val fmt = SimpleDateFormat("dd/MM 'às' HH:mm", Locale.forLanguageTag("pt-BR"))
            "Verificado em ${fmt.format(Date(state.lastUpdateCheckMs))}"
        }
    }

    val statusTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp + statusTopInset, bottom = 112.dp + navBottomInset),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header_section") {
            Text(
                text = "Ajustes",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Cartão minimalista de perfil estilo Apple Account com a nova logo azul
        item(key = "profile_section") {
            InsetGroupedSection(modifier = Modifier.runsStaggeredEntrance(0)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptics.tick()
                            showProfileEditor = !showProfileEditor
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_profile_header"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.runs_logo_blue),
                        contentDescription = "Logo do Winners",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = displayUser,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = if (state.isLocalMode) {
                                "$displayMascot · Modo local · Meta ${formatMinutesCompact(state.dailyFocusGoalMinutes)}/dia"
                            } else {
                                "$displayMascot · Meta ${formatMinutesCompact(state.dailyFocusGoalMinutes)}/dia"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (showProfileEditor) RunsSymbols.ChevronUp else RunsSymbols.ChevronRight,
                        contentDescription = if (showProfileEditor) "Recolher perfil" else "Editar perfil",
                        tint = RunsTheme.colors.textTertiary
                    )
                }

                AnimatedVisibility(visible = showProfileEditor) {
                    Column {
                        InsetDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = editUserName,
                                    onValueChange = { if (it.length <= 30) editUserName = it },
                                    label = { Text("Seu nome") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f).testTag("settings_user_name_input")
                                )
                                FilledTonalButton(
                                    onClick = {
                                        haptics.confirm()
                                        onUpdateUserName(editUserName)
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Salvar") }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = editMascotName,
                                    onValueChange = { if (it.length <= 20) editMascotName = it },
                                    label = { Text("Nome do mascote") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f).testTag("settings_mascot_name_input")
                                )
                                FilledTonalButton(
                                    onClick = {
                                        haptics.confirm()
                                        onUpdateMascotName(editMascotName)
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Salvar") }
                            }
                        }
                        InsetDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Meta diária de foco", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${state.dailyFocusGoalMinutes} minutos por dia",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        onUpdateDailyFocusGoal((state.dailyFocusGoalMinutes - 15).coerceAtLeast(15))
                                    },
                                    modifier = Modifier.testTag("settings_goal_minus")
                                ) {
                                    Icon(RunsSymbols.MinusRing, contentDescription = "Diminuir meta diária")
                                }
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        onUpdateDailyFocusGoal((state.dailyFocusGoalMinutes + 15).coerceAtMost(240))
                                    },
                                    modifier = Modifier.testTag("settings_goal_plus")
                                ) {
                                    Icon(RunsSymbols.PlusRing, contentDescription = "Aumentar meta diária")
                                }
                            }
                        }
                        InsetDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.isLocalMode) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = stringResource(R.string.settings_local_account_title),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_local_account_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        haptics.confirm()
                                        onConnectGoogleAccount()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_connect_google_button")
                                ) {
                                    Text(stringResource(R.string.settings_connect_google))
                                }
                            } else {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text("Conta sincronizada", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = state.accountEmail.ifBlank { "Conectada ao Cloud Firestore" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        onSignOut()
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_sign_out_button")
                                ) {
                                    Icon(RunsSymbols.SignOutExit, contentDescription = null, modifier = Modifier.size(16.dp), tint = RunsTheme.colors.danger)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sair", color = RunsTheme.colors.danger)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Aparência & Mascote (limpo com badges coloridos estilo iOS)
        item(key = "appearance_section") {
            InsetGroupedSection(
                title = "Aparência & Companheiro",
                modifier = Modifier.runsStaggeredEntrance(1)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsIconBadge(RunsSymbols.ThemeArc, Color(0xFF0A84FF))
                        Text("Tema do aplicativo", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = state.themeMode == mode,
                                onClick = {
                                    haptics.tick()
                                    onSetThemeMode(mode)
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = ThemeMode.entries.size),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("theme_mode_${mode.name.lowercase()}")
                            ) {
                                Text(mode.labelPt, maxLines = 1)
                            }
                        }
                    }
                }
                InsetDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsIconBadge(RunsSymbols.StreakSpark, state.mascotEmotion.ringColor)
                        Column {
                            Text("Estilo visual do mascote", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = state.mascotVisualStyle.subtitlePt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        MascotVisualStyle.entries.forEachIndexed { idx, style ->
                            SegmentedButton(
                                selected = state.mascotVisualStyle == style,
                                onClick = {
                                    haptics.tick()
                                    onSetMascotVisualStyle(style)
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = MascotVisualStyle.entries.size),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mascot_style_${style.name.lowercase()}")
                            ) {
                                Text(style.labelPt, maxLines = 1)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val quickExprs = listOf(
                            MascotExpression.BLINK to "Piscar",
                            MascotExpression.SMILE to "Sorrir",
                            MascotExpression.WINK to "Piscadela",
                            MascotExpression.ALERT_PULSE to "Alerta"
                        )
                        quickExprs.forEach { (expr, label) ->
                            FilledTonalButton(
                                onClick = {
                                    haptics.tick()
                                    onTriggerMascotExpression(expr)
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("mascot_expr_${expr.key}")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                InsetDivider()
                CollapsibleHeaderRow(
                    icon = RunsSymbols.SmileArc,
                    badgeColor = Color(0xFF0FB5B0),
                    title = "Mudar mascote",
                    subtitle = "${state.mascotEmotion.labelPt} · ${state.mascotEmotion.shapeLabelPt}",
                    expanded = showMascotPicker,
                    onClick = { showMascotPicker = !showMascotPicker }
                )
                AnimatedVisibility(visible = showMascotPicker) {
                    Column(modifier = Modifier.padding(bottom = 12.dp, start = 8.dp, end = 8.dp)) {
                        MascotGlassCardCarousel(
                            selectedEmotion = state.mascotEmotion,
                            showArmsAndLegs = state.showArmsAndLegs,
                            visualStyle = state.mascotVisualStyle,
                            onSelectEmotion = onPreviewEmotion
                        )
                    }
                }
                InsetDivider()
                SettingToggleRow(
                    icon = RunsSymbols.FigureJoint,
                    badgeColor = RunsTheme.colors.coach,
                    title = "Braços e pernas articulados",
                    subtitle = "Membros minimalistas na silhueta do mascote.",
                    checked = state.showArmsAndLegs,
                    onCheckedChange = { onToggleArmsAndLegs() }
                )
                InsetDivider()
                SettingToggleRow(
                    icon = RunsSymbols.FloatingWindow,
                    badgeColor = RunsTheme.colors.warning,
                    title = "Mascote flutuante",
                    subtitle = if (state.permissions.hasOverlayPermission) {
                        "Acompanha você sobre outros apps e reaparece em alertas."
                    } else {
                        "Requer permissão 'Sobrepor a outros apps'."
                    },
                    checked = state.overlayEnabled,
                    onCheckedChange = onToggleOverlay
                )
                AnimatedVisibility(visible = state.overlayEnabled) {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(start = 42.dp)) {
                            Text(
                                text = "Tamanho flutuante: ${state.overlaySizeDp} dp",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = state.overlaySizeDp.toFloat(),
                                onValueChange = { onOverlaySizeChange(it.toInt()) },
                                valueRange = 52f..96f,
                                modifier = Modifier.testTag("overlay_size_slider")
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 42.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Ocultar automaticamente em outros apps",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Desaparece suavemente e volta em infrações ou mensagens do coach.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.overlayAutoHideEnabled,
                                onCheckedChange = { enabled ->
                                    haptics.tick()
                                    onSetOverlayAutoHide(enabled, state.overlayAutoHideSeconds)
                                },
                                modifier = Modifier.testTag("overlay_auto_hide_switch")
                            )
                        }
                        AnimatedVisibility(visible = state.overlayAutoHideEnabled) {
                            Column(modifier = Modifier.padding(start = 42.dp)) {
                                Text(
                                    text = "Ocultar após ${state.overlayAutoHideSeconds} s de inatividade",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Slider(
                                    value = state.overlayAutoHideSeconds.toFloat(),
                                    onValueChange = { onSetOverlayAutoHide(true, it.toInt()) },
                                    valueRange = 4f..30f,
                                    modifier = Modifier.testTag("overlay_auto_hide_seconds_slider")
                                )
                            }
                        }

                        HorizontalDivider(color = RunsTheme.colors.border)

                        val isMutedNow = state.mascotMuteUntilMs > System.currentTimeMillis()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "Mascote proativa (modo ativo)",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = if (isMutedNow) {
                                        "Silenciada temporariamente · toca em Reativar para retomar check-ins."
                                    } else {
                                        "Check-ins frequentes, humor em apps de risco e avisos de limite/madrugada."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.proactiveMascotEnabled,
                                onCheckedChange = { enabled ->
                                    haptics.tick()
                                    onToggleProactiveMascot(enabled)
                                },
                                modifier = Modifier.testTag("proactive_mascot_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (isMutedNow) {
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        onClearMascotMute()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("mascot_unmute_button")
                                ) {
                                    Text("Reativar agora")
                                }
                            } else if (state.proactiveMascotEnabled) {
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        onMuteMascotOneHour()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("mascot_mute_1h_button")
                                ) {
                                    Text("Silenciar 1 hora")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Inteligência IA Integrada & Assistente do Winners 2.0 (sem MCP/API)
        item(key = "ai_assistant_section") {
            InsetGroupedSection(
                title = "Coach IA & Assistente",
                footer = "O Winners 2.0 usa IA integrada diretamente na app (sem chaves de API nem servidores MCP externos). Definir o Winners como Assistente principal abre o Coach IA pelo gesto do sistema.",
                modifier = Modifier.runsStaggeredEntrance(2)
            ) {
                PermissionActionRow(
                    icon = RunsSymbols.ChatCore,
                    badgeColor = RunsTheme.colors.coach,
                    title = if (state.permissions.isDefaultAssistantHeld) {
                        "Assistente de IA principal (Ativo)"
                    } else {
                        "Definir como Assistente de IA principal"
                    },
                    granted = state.permissions.isDefaultAssistantHeld,
                    actionText = if (state.permissions.isDefaultAssistantHeld) "Configurado" else "Ativar",
                    onClick = onRequestDefaultAssistant,
                    buttonTestTag = "settings_default_assistant_button"
                )
                InsetDivider()
                SettingToggleRow(
                    icon = RunsSymbols.SyncWaves,
                    badgeColor = if (state.backgroundProtectionRunning) RunsTheme.colors.success else RunsTheme.colors.coach,
                    title = "Proteção Winners 24h",
                    subtitle = if (state.backgroundProtectionRunning) "Ativo · vigia permissões e Modo Sono" else "Serviço em segundo plano pausado",
                    checked = state.backgroundProtectionEnabled,
                    onCheckedChange = onToggleBackgroundProtection,
                    switchTestTag = "settings_bg_protection_switch"
                )
            }
        }

        // Persistência após reinício & Anti-desinstalação
        item(key = "persistence_section") {
            InsetGroupedSection(
                title = "Reinício & Proteção Crítica",
                footer = "Desativar funções críticas exige digitar 15 frases aleatórias longas sem colar texto. O Modo Sono bloqueia a tela e restringe apps no horário de dormir.",
                modifier = Modifier.runsStaggeredEntrance(3)
            ) {
                SettingToggleRow(
                    icon = RunsSymbols.MoonSleep,
                    badgeColor = RunsTheme.colors.coach,
                    title = "Bloquear tela no Modo Sono",
                    subtitle = if (state.permissions.isDeviceAdminActive) {
                        "Bloqueia o celular ao iniciar o sono e libera só apps essenciais."
                    } else {
                        "Ative o Admin abaixo para bloquear a tela automaticamente ao dormir."
                    },
                    checked = state.sleepScreenLockEnabled,
                    onCheckedChange = onToggleSleepScreenLock,
                    switchTestTag = "settings_sleep_lock_switch"
                )
                InsetDivider()
                PermissionActionRow(
                    icon = RunsSymbols.LockArch,
                    badgeColor = RunsTheme.colors.warning,
                    title = "Testar bloqueio de tela do Modo Sono",
                    granted = state.permissions.isDeviceAdminActive,
                    actionText = "Bloquear",
                    onClick = onTriggerBedtimeLockNow,
                    neutralBadge = true
                )
                InsetDivider()
                SettingToggleRow(
                    icon = RunsSymbols.BootArc,
                    badgeColor = RunsTheme.colors.success,
                    title = "Reativar ao ligar o celular",
                    subtitle = "Retoma VPN DNS e Proteção 24h após reinício.",
                    checked = state.autoStartOnBoot,
                    onCheckedChange = onToggleAutoStartBoot,
                    switchTestTag = "settings_autostart_boot_switch"
                )
                InsetDivider()
                SettingToggleRow(
                    icon = RunsSymbols.WindowRestore,
                    badgeColor = RunsTheme.colors.warning,
                    title = "Restaurar mascote flutuante",
                    subtitle = "Reabre o mascote sobre apps após reiniciar.",
                    checked = state.restoreOverlayOnBoot,
                    onCheckedChange = onToggleRestoreOverlayBoot,
                    switchTestTag = "settings_restore_overlay_boot_switch"
                )
                InsetDivider()
                SettingToggleRow(
                    icon = RunsSymbols.BellWave,
                    badgeColor = Color(0xFF0A84FF),
                    title = "Aviso de retomada",
                    subtitle = "Notifica o status da proteção após ligar.",
                    checked = state.bootNotifyEnabled,
                    onCheckedChange = onToggleBootNotify,
                    switchTestTag = "settings_boot_notify_switch"
                )
                InsetDivider()
                PermissionActionRow(
                    icon = RunsSymbols.KeyTunnel,
                    badgeColor = Color(0xFF0FB5B0),
                    title = "VPN sempre ativa do Android",
                    granted = false,
                    actionText = "Abrir",
                    onClick = onOpenVpnSettings,
                    buttonTestTag = "settings_always_on_vpn_button",
                    neutralBadge = true
                )
                InsetDivider()
                PermissionActionRow(
                    icon = RunsSymbols.BatteryCell,
                    badgeColor = RunsTheme.colors.warning,
                    title = if (state.permissions.isIgnoringBatteryOptimizations) {
                        "Bateria sem restrições"
                    } else {
                        "Ignorar otimização de bateria"
                    },
                    granted = state.permissions.isIgnoringBatteryOptimizations,
                    actionText = if (state.permissions.isIgnoringBatteryOptimizations) "Gerenciar" else "Liberar",
                    onClick = onOpenBatterySettings,
                    buttonTestTag = "settings_battery_opt_button"
                )
                InsetDivider()
                PermissionActionRow(
                    icon = RunsSymbols.GuardHex,
                    badgeColor = RunsTheme.colors.success,
                    title = "Admin do dispositivo (anti-desinstalação)",
                    granted = state.permissions.isDeviceAdminActive,
                    actionText = if (state.permissions.isDeviceAdminActive) "Gerenciar" else "Ativar",
                    onClick = onRequestDeviceAdmin,
                    buttonTestTag = "settings_device_admin_button"
                )
                InsetDivider()
                SettingToggleRow(
                    icon = RunsSymbols.BellRing,
                    badgeColor = RunsTheme.colors.danger,
                    title = "Notificações contextuais",
                    subtitle = "Alertas de foco, sono e segurança.",
                    checked = state.notificationsEnabled,
                    onCheckedChange = onToggleNotifications
                )
                InsetDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        SettingsIconBadge(RunsSymbols.PadlockPin, Color(0xFF0A84FF))
                        Column {
                            Text("PIN de proteção", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (state.hasPin) "Ativo · ${state.failedPinAttempts} falha(s)"
                                else "Protege VPN, boot, mascote e Admin",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (state.hasPin) {
                        TextButton(onClick = onRequestRemovePin, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Remover")
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onRequestSetPin,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("settings_set_pin_button")
                        ) { Text("Definir") }
                    }
                }
                InsetDivider()
                SettingToggleRow(
                    icon = RunsSymbols.GuardHex,
                    badgeColor = RunsTheme.colors.coach,
                    title = "Bloquear página do Winners nos Ajustes",
                    subtitle = "Impede desativar permissões nos Ajustes e vigia revogações externas (incl. Shizuku/App Ops).",
                    checked = state.settingsSelfProtectEnabled,
                    onCheckedChange = onToggleSettingsSelfProtect,
                    switchTestTag = "settings_self_protect_toggle"
                )
                InsetDivider()
                PermissionActionRow(
                    icon = RunsSymbols.LockArch,
                    badgeColor = RunsTheme.colors.warning,
                    title = "Desbloquear Ajustes por 5 min",
                    granted = state.tempSettingsUnlockUntilMs > System.currentTimeMillis(),
                    actionText = "Liberar",
                    onClick = onRequestTempSettingsUnlock,
                    buttonTestTag = "settings_temp_unlock_button",
                    neutralBadge = true
                )
            }
        }

        // Atualizações do aplicativo (somente botão Atualizar app, sem exibir URL do repositório)
        item(key = "updates_section") {
            InsetGroupedSection(
                title = "Atualizações do app",
                footer = "Novas versões em APK são baixadas diretamente dentro do app e abrem o instalador oficial do Android.",
                modifier = Modifier.runsStaggeredEntrance(4)
            ) {
                val dlState = state.downloadState
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            SettingsIconBadge(RunsSymbols.UpdateCircle, Color(0xFF0A84FF))
                            Column {
                                Text(
                                    text = "Winners v${state.currentVersionName}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
                                )
                                val dlSubtitle = when (dlState) {
                                    is UpdateDownloadState.Downloading -> {
                                        val mb = String.format(Locale.US, "%.1f MB", dlState.downloadedMb)
                                        if (dlState.progressPercent != null) {
                                            "Baixando v${dlState.versionName}: ${dlState.progressPercent}% ($mb)"
                                        } else {
                                            "Baixando v${dlState.versionName} ($mb)..."
                                        }
                                    }
                                    is UpdateDownloadState.ReadyToInstall -> "APK v${dlState.versionName} pronto para instalar"
                                    is UpdateDownloadState.AwaitingInstallPermission -> "Autorize fontes conhecidas para instalar v${dlState.versionName}"
                                    is UpdateDownloadState.Error -> dlState.message
                                    UpdateDownloadState.Idle -> state.updateStatusMessage ?: lastCheckText
                                }
                                Text(
                                    text = dlSubtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                        when (dlState) {
                            is UpdateDownloadState.Downloading -> {
                                OutlinedButton(
                                    onClick = {
                                        haptics.tick()
                                        onCancelApkDownload()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_cancel_update_button")
                                ) {
                                    Text("Cancelar")
                                }
                            }
                            is UpdateDownloadState.ReadyToInstall,
                            is UpdateDownloadState.AwaitingInstallPermission -> {
                                Button(
                                    onClick = {
                                        haptics.confirm()
                                        onTriggerOneTapUpdate()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_check_update_button")
                                ) {
                                    Text("Instalar")
                                }
                            }
                            else -> {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.confirm()
                                        onTriggerOneTapUpdate()
                                    },
                                    enabled = !state.isCheckingUpdate,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_check_update_button")
                                ) {
                                    if (state.isCheckingUpdate) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text(
                                            when {
                                                state.availableUpdate != null -> "Atualizar"
                                                else -> "Atualizar app"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (dlState is UpdateDownloadState.Downloading) {
                        Column(modifier = Modifier.padding(start = 60.dp, end = 16.dp, bottom = 12.dp)) {
                            val pct = dlState.progressPercent
                            if (pct != null) {
                                LinearProgressIndicator(
                                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Permissões Android + Privacidade & Onboarding
        item(key = "system_privacy_section") {
            InsetGroupedSection(
                title = "Sistema & Privacidade",
                footer = "O Runs segue princípios de transparência total: o Escudo de Navegador inspeciona apenas barras de endereço e buscas em navegadores para bloqueio imediato, sem ler senhas ou Configurações do Android.",
                modifier = Modifier.runsStaggeredEntrance(5)
            ) {
                PermissionActionRow(
                    icon = RunsSymbols.ShieldHexBold,
                    badgeColor = RunsTheme.colors.success,
                    title = "Escudo de navegador (links, buscas e abas)",
                    granted = state.permissions.isBrowserShieldEnabled,
                    actionText = if (state.permissions.isBrowserShieldEnabled) "Gerenciar" else "Ativar",
                    onClick = onOpenBrowserShieldSettings,
                    buttonTestTag = "settings_browser_shield_button"
                )
                InsetDivider()
                PermissionActionRow(
                    icon = RunsSymbols.UsageBars,
                    badgeColor = Color(0xFF0A84FF),
                    title = "Acesso ao uso de apps",
                    granted = state.permissions.hasUsageAccess,
                    actionText = "Configurar",
                    onClick = onOpenUsageAccessSettings
                )
                InsetDivider()
                PermissionActionRow(
                    icon = RunsSymbols.LayersStack,
                    badgeColor = RunsTheme.colors.warning,
                    title = "Sobrepor a outros apps",
                    granted = state.permissions.hasOverlayPermission,
                    actionText = "Configurar",
                    onClick = onOpenOverlaySettings
                )
                InsetDivider()
                SimpleNavRow(RunsSymbols.EyeOffLine, Color(0xFF64748B), "Resumo de privacidade", onOpenPrivacySummary)
                InsetDivider()
                SimpleNavRow(RunsSymbols.ReplayArc, RunsTheme.colors.coach, "Rever boas-vindas do Runs", onReopenOnboarding)
            }
        }
    }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector, color: Color) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = color.copy(alpha = 0.16f),
        modifier = Modifier.size(32.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun CollapsibleHeaderRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onClick: () -> Unit,
    trailingBadge: String? = null,
    trailingBadgeColor: Color = RunsTheme.colors.textTertiary
) {
    val haptics = rememberRunsHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                haptics.tick()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon, badgeColor)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        if (trailingBadge != null) {
            StatusPill(label = trailingBadge, dotColor = trailingBadgeColor)
        }
        Icon(
            imageVector = if (expanded) RunsSymbols.ChevronUp else RunsSymbols.ChevronDown,
            contentDescription = if (expanded) "Recolher $title" else "Expandir $title",
            tint = RunsTheme.colors.textTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        ) {
            SettingsIconBadge(icon, badgeColor)
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AppleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    granted: Boolean,
    actionText: String,
    onClick: () -> Unit,
    buttonTestTag: String? = null,
    neutralBadge: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            SettingsIconBadge(
                icon = icon,
                color = if (granted && !neutralBadge) RunsTheme.colors.success else badgeColor
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                if (granted && !neutralBadge) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(RunsTheme.colors.success)
                    )
                }
            }
        }
        val btnModifier = Modifier
            .heightIn(min = 48.dp)
            .let { if (buttonTestTag != null) it.testTag(buttonTestTag) else it }
        TextButton(onClick = onClick, modifier = btnModifier) {
            Text(actionText)
        }
    }
}

@Composable
private fun SimpleNavRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon, badgeColor)
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Icon(RunsSymbols.ChevronRight, contentDescription = null, tint = RunsTheme.colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}
