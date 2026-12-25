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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CoachPermissionEntity
import com.example.data.local.ThemeMode
import com.example.mascot.MascotEmotion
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
    onToggleArmsAndLegs: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onOverlaySizeChange: (Int) -> Unit,
    onToggleAutoStartBoot: (Boolean) -> Unit,
    onToggleRestoreOverlayBoot: (Boolean) -> Unit,
    onToggleBootNotify: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onRequestSetPin: () -> Unit,
    onRequestRemovePin: () -> Unit,
    onConnectMcp: (String, String, String) -> Unit,
    onDisconnectMcp: () -> Unit,
    onSyncMcpContext: () -> Unit,
    onToggleMcpPermission: (CoachPermissionEntity) -> Unit,
    onToggleMcpConfirmation: (CoachPermissionEntity) -> Unit,
    onClearAuditLogs: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenVpnSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onSaveUpdateSource: (String) -> Unit,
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
    var mcpUrl by remember(state.coachConnection.endpointUrl) { mutableStateOf(state.coachConnection.endpointUrl) }
    var mcpAgent by remember(state.coachConnection.agentName) { mutableStateOf(state.coachConnection.agentName) }
    var mcpToken by remember { mutableStateOf("") }
    var editUserName by remember(state.userName) { mutableStateOf(state.userName) }
    var editMascotName by remember(state.mascotName) { mutableStateOf(state.mascotName) }
    var editUpdateSource by remember(state.updateSourceUrl) { mutableStateOf(state.updateSourceUrl) }

    // Seções recolhíveis para manter Ajustes minimalista e arejado estilo iOS
    var showProfileEditor by remember { mutableStateOf(false) }
    var showMascotPicker by remember { mutableStateOf(false) }
    var showMcpConfig by remember { mutableStateOf(false) }
    var showMcpPermissions by remember { mutableStateOf(false) }
    var showAuditLogs by remember { mutableStateOf(false) }
    var showUpdateConfig by remember { mutableStateOf(false) }

    LaunchedEffect(expandPersistenceTrigger) {
        if (expandPersistenceTrigger > 0) {
            listState.animateScrollToItem(4)
        }
    }

    LaunchedEffect(state.openUpdateConfigTrigger) {
        if (state.openUpdateConfigTrigger > 0) {
            showUpdateConfig = true
            listState.animateScrollToItem(5)
        }
    }

    val displayUser = state.userName.trim().ifEmpty { "Você" }
    val displayMascot = state.mascotName.trim().ifEmpty { "Runs" }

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
        item {
            Text(
                text = "Ajustes",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Cartão minimalista de perfil estilo Apple Account com a nova logo azul
        item {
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
                        contentDescription = "Logo do Runs",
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
                            text = "$displayMascot · Meta ${formatMinutesCompact(state.dailyFocusGoalMinutes)}/dia",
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
                    }
                }
            }
        }

        // Aparência & Mascote (limpo com badges coloridos estilo iOS)
        item {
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
                CollapsibleHeaderRow(
                    icon = RunsSymbols.SmileArc,
                    badgeColor = Color(0xFF0FB5B0),
                    title = "Explorar 11 emoções e formas",
                    subtitle = "${state.mascotEmotion.labelPt} · ${state.mascotEmotion.shapeLabelPt}",
                    expanded = showMascotPicker,
                    onClick = { showMascotPicker = !showMascotPicker }
                )
                AnimatedVisibility(visible = showMascotPicker) {
                    Column(modifier = Modifier.padding(bottom = 12.dp, start = 8.dp, end = 8.dp)) {
                        MascotGlassCardCarousel(
                            selectedEmotion = state.mascotEmotion,
                            showArmsAndLegs = state.showArmsAndLegs,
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
                        "Acompanha você sobre outros apps."
                    } else {
                        "Requer permissão 'Sobrepor a outros apps'."
                    },
                    checked = state.overlayEnabled,
                    onCheckedChange = onToggleOverlay
                )
                AnimatedVisibility(visible = state.overlayEnabled) {
                    Column(modifier = Modifier.padding(start = 58.dp, end = 16.dp, bottom = 10.dp)) {
                        Text(
                            text = "Tamanho flutuante: ${state.overlaySizeDp} dp",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = state.overlaySizeDp.toFloat(),
                            onValueChange = { onOverlaySizeChange(it.toInt()) },
                            valueRange = 52f..96f
                        )
                    }
                }
            }
        }

        // Coach MCP (Recolhível para reduzir poluição visual)
        item {
            InsetGroupedSection(
                title = "Inteligência MCP",
                modifier = Modifier.runsStaggeredEntrance(2)
            ) {
                val mcpConnected = state.coachConnection.status == "CONECTADO"
                CollapsibleHeaderRow(
                    icon = RunsSymbols.LinkRings,
                    badgeColor = if (mcpConnected) RunsTheme.colors.success else RunsTheme.colors.coach,
                    title = "Servidor Coach MCP",
                    subtitle = if (mcpConnected) state.coachConnection.agentName.ifBlank { "Conectado" } else "Desconectado — toque para configurar",
                    expanded = showMcpConfig,
                    onClick = { showMcpConfig = !showMcpConfig },
                    trailingBadge = if (mcpConnected) "Online" else "Offline",
                    trailingBadgeColor = if (mcpConnected) RunsTheme.colors.success else RunsTheme.colors.textTertiary
                )
                AnimatedVisibility(visible = showMcpConfig) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Conecte ChatGPT, Claude, Manus ou seu servidor MCP remoto (JSON-RPC 2.0 HTTPS).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!state.coachConnection.lastError.isNullOrBlank()) {
                            Text(state.coachConnection.lastError, style = MaterialTheme.typography.bodySmall, color = RunsTheme.colors.danger)
                        }
                        OutlinedTextField(
                            value = mcpAgent,
                            onValueChange = { mcpAgent = it },
                            label = { Text("Nome do agente") },
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = mcpUrl,
                            onValueChange = { mcpUrl = it },
                            label = { Text("URL HTTPS do servidor MCP") },
                            placeholder = { Text("https://seu-servidor-mcp.com/mcp") },
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("mcp_url_input")
                        )
                        OutlinedTextField(
                            value = mcpToken,
                            onValueChange = { mcpToken = it },
                            label = {
                                Text(if (state.mcpTokenConfigured) "Token Bearer (salvo — digite para trocar)" else "Token / OAuth Bearer (opcional)")
                            },
                            shape = RoundedCornerShape(16.dp),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("mcp_token_input")
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onConnectMcp(mcpUrl, mcpToken, mcpAgent)
                                    mcpToken = ""
                                },
                                enabled = !state.isMcpBusy && mcpUrl.isNotBlank(),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("mcp_connect_button")
                            ) {
                                if (state.isMcpBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else Text("Conectar")
                            }
                            OutlinedButton(
                                onClick = onSyncMcpContext,
                                enabled = !state.isMcpBusy && mcpConnected,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Sincronizar") }
                        }
                        if (mcpConnected || state.mcpTokenConfigured) {
                            TextButton(onClick = onDisconnectMcp, modifier = Modifier.heightIn(min = 48.dp)) {
                                Icon(RunsSymbols.UnlinkRings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Revogar token e desconectar", color = RunsTheme.colors.danger)
                            }
                        }
                    }
                }
                InsetDivider()
                CollapsibleHeaderRow(
                    icon = RunsSymbols.MixerLines,
                    badgeColor = Color(0xFF0A84FF),
                    title = "Permissões granulares",
                    subtitle = "${state.coachPermissions.count { it.isEnabled }} de ${state.coachPermissions.size} ferramentas ativas",
                    expanded = showMcpPermissions,
                    onClick = { showMcpPermissions = !showMcpPermissions }
                )
                AnimatedVisibility(visible = showMcpPermissions) {
                    Column {
                        state.coachPermissions.forEachIndexed { idx, perm ->
                            if (idx > 0) InsetDivider()
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(perm.displayTitle, style = MaterialTheme.typography.titleSmall)
                                        Text(perm.toolName, style = MaterialTheme.typography.labelSmall, color = RunsTheme.colors.coach)
                                        Text(perm.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    AppleSwitch(checked = perm.isEnabled, onCheckedChange = { onToggleMcpPermission(perm) })
                                }
                                if (perm.toolName in setOf("manage_protection", "manage_goals", "manage_habits")) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Exigir confirmação manual", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Checkbox(checked = perm.requiresConfirmation, onCheckedChange = { onToggleMcpConfirmation(perm) })
                                    }
                                }
                            }
                        }
                    }
                }
                InsetDivider()
                CollapsibleHeaderRow(
                    icon = RunsSymbols.ClockLog,
                    badgeColor = Color(0xFF64748B),
                    title = "Audit Log MCP",
                    subtitle = if (state.auditLogs.isEmpty()) "Sem chamadas registradas" else "${state.auditLogs.size} registro(s)",
                    expanded = showAuditLogs,
                    onClick = { showAuditLogs = !showAuditLogs }
                )
                AnimatedVisibility(visible = showAuditLogs) {
                    Column {
                        if (state.auditLogs.isEmpty()) {
                            Text(
                                text = "Nenhuma chamada MCP registrada ainda.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        } else {
                            state.auditLogs.take(12).forEachIndexed { idx, log ->
                                if (idx > 0) InsetDivider()
                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Text(
                                        text = "[${log.statusCode}] ${log.direction} · ${log.method}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (log.statusCode) {
                                            "OK" -> RunsTheme.colors.success
                                            "CONFIRM" -> RunsTheme.colors.warning
                                            else -> RunsTheme.colors.danger
                                        }
                                    )
                                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            InsetDivider()
                            TextButton(
                                onClick = onClearAuditLogs,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("Limpar logs de auditoria") }
                        }
                    }
                }
            }
        }

        // Persistência após reinício & Anti-desinstalação
        item {
            InsetGroupedSection(
                title = "Reinício & Anti-desinstalação",
                footer = "O Admin do Android impede a desinstalação direta até ser desativado manualmente. Em celulares comuns, nenhum app consegue impedir 100% a remoção sem modo corporativo Device Owner.",
                modifier = Modifier.runsStaggeredEntrance(3)
            ) {
                SettingToggleRow(
                    icon = RunsSymbols.BootArc,
                    badgeColor = RunsTheme.colors.success,
                    title = "Reativar ao ligar o celular",
                    subtitle = "Retoma a VPN DNS após reinício ou atualização.",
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
            }
        }

        // Atualizações do aplicativo
        item {
            InsetGroupedSection(
                title = "Atualizações do app",
                footer = "Novas versões em APK são baixadas dentro do app via GitHub Releases e abrem o instalador oficial do Android.",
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
                                    text = "Runs v${state.currentVersionName}",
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
                InsetDivider()
                CollapsibleHeaderRow(
                    icon = RunsSymbols.CloudArrowDown,
                    badgeColor = RunsTheme.colors.coach,
                    title = "Origem das atualizações",
                    subtitle = when {
                        state.updateSourceUrl.isNotBlank() -> state.updateSourceUrl
                        state.defaultUpdateRepo.isNotBlank() -> "Padrão do projeto: ${state.defaultUpdateRepo}"
                        else -> "Não configurada — toque para informar GitHub"
                    },
                    expanded = showUpdateConfig,
                    onClick = { showUpdateConfig = !showUpdateConfig }
                )
                AnimatedVisibility(visible = showUpdateConfig) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Informe usuario/repositorio do GitHub Releases ou uma URL HTTPS JSON com {versionName, versionCode?, notes, downloadUrl}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = editUpdateSource,
                            onValueChange = { if (it.length <= 240) editUpdateSource = it },
                            label = { Text("GitHub ou URL JSON HTTPS") },
                            placeholder = { Text("usuario/runs-app ou https://.../update.json") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_source_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onSaveUpdateSource(editUpdateSource)
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_save_update_source_button")
                            ) { Text("Salvar fonte") }
                            if (state.updateSourceUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        editUpdateSource = ""
                                        onSaveUpdateSource("")
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.height(48.dp)
                                ) { Text("Limpar") }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Verificar ao abrir o app",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            AppleSwitch(
                                checked = state.autoCheckUpdates,
                                onCheckedChange = onToggleAutoCheckUpdates
                            )
                        }
                    }
                }
            }
        }

        // Permissões Android + Privacidade & Onboarding
        item {
            InsetGroupedSection(
                title = "Sistema & Privacidade",
                footer = "O Runs segue princípios de transparência total: nunca oculta monitoramento nem usa acessibilidade para bloquear ajustes do Android.",
                modifier = Modifier.runsStaggeredEntrance(5)
            ) {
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
