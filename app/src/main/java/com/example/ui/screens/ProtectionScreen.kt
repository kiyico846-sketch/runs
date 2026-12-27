package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppLimitEntity
import com.example.data.local.BlockedDomainEntity
import com.example.data.local.BlockedKeywordEntity
import com.example.data.local.ScreenScheduleEntity
import com.example.guardian.InstalledAppInfo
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
    onRequestTempSettingsUnlock: () -> Unit = {}
) {
    val haptics = rememberRunsHaptics()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showLimitations by remember { mutableStateOf(false) }
    var domainInput by remember { mutableStateOf("") }
    var keywordInput by remember { mutableStateOf("") }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var selectedAppForLimit by remember { mutableStateOf<InstalledAppInfo?>(null) }

    val tabs = listOf("Domínios", "Palavras", "Apps", "Agendas")
    val activeDomains = state.domains.count { it.isEnabled }
    val activeKeywords = state.keywords.count { it.isEnabled }
    val totalFocusSec = (state.focusDurationMin * 60L).coerceAtLeast(1L)
    val focusProgress = if (state.focusRemainingSeconds > 0L) {
        1f - (state.focusRemainingSeconds.toFloat() / totalFocusSec.toFloat())
    } else 0f

    val statusTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp + statusTopInset, bottom = 112.dp + navBottomInset),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Proteção",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Escudo DNS local offline via Android VpnService",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = "${activeDomains + activeKeywords} regras",
                    dotColor = if (state.isVpnActive) RunsTheme.colors.success else RunsTheme.colors.textTertiary
                )
            }
        }

        // Card VPN DNS Local estilo Apple Glass
        item {
            RunsCard(
                modifier = Modifier.runsStaggeredEntrance(0),
                borderColor = if (state.isVpnActive) RunsTheme.colors.success.copy(alpha = 0.45f) else RunsTheme.colors.border
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (state.isVpnActive) RunsTheme.colors.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = RunsSymbols.DnsNode,
                                    contentDescription = null,
                                    tint = if (state.isVpnActive) RunsTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Column {
                            Text("VPN Local (Filtro DNS)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                            Text(
                                text = if (state.isVpnActive) "Proteção ativa mesmo em abas anônimas" else "Toque para ativar o filtro local",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    AppleSwitch(
                        checked = state.isVpnActive,
                        onCheckedChange = {
                            haptics.confirm()
                            onRequestToggleVpn()
                        },
                        modifier = Modifier.testTag("protection_vpn_switch")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ProtectionMiniStat("Domínios", "$activeDomains")
                        ProtectionMiniStat("Palavras", "$activeKeywords")
                        ProtectionMiniStat("Bloq. hoje", "${state.blockedTodayCount}")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = { showLimitations = !showLimitations },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(RunsSymbols.InfoDot, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (showLimitations) "Ocultar limitações técnicas" else "Limitações honestas do Android")
                }
                AnimatedVisibility(visible = showLimitations) {
                    Surface(
                        color = RunsTheme.colors.warningContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "A filtragem DNS local bloqueia tráfego que passa pela VPN. Porém, DNS criptografado (DoH/DoT), VPNs externas, proxies ou acesso direto por IP podem contornar esse filtro.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Card Escudo de Navegador (Keywords, Buscas, Links & Abas abertas)
        item {
            val shieldOn = state.permissions.isBrowserShieldEnabled
            RunsCard(
                modifier = Modifier.runsStaggeredEntrance(1),
                borderColor = if (shieldOn) RunsTheme.colors.success.copy(alpha = 0.45f) else RunsTheme.colors.warning.copy(alpha = 0.40f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (shieldOn) RunsTheme.colors.successContainer else RunsTheme.colors.warningContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = RunsSymbols.ShieldHexBold,
                                    contentDescription = null,
                                    tint = if (shieldOn) RunsTheme.colors.success else RunsTheme.colors.warning,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Escudo de Navegador & Buscas",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (shieldOn) {
                                    "Bloqueia na hora buscas por palavras-chave, links e abas abertas."
                                } else {
                                    "Ative a acessibilidade do Winners para barrar buscas e abas já abertas na hora."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = if (shieldOn) "Ativo" else "Pendente",
                        dotColor = if (shieldOn) RunsTheme.colors.success else RunsTheme.colors.warning
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = {
                        haptics.confirm()
                        onOpenBrowserShieldSettings()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("protection_browser_shield_button")
                ) {
                    Text(if (shieldOn) "Gerenciar Escudo de Navegador" else "Ativar Escudo Imediato")
                }
            }
        }

        // Card Escudo Visual IA (Nudez, Adulto & Sugestivo em qualquer app)
        item {
            val vs = state.visualShieldStatus
            val isRunning = vs.isRunning
            val isPaused = vs.isPaused
            val statusLabel = when {
                isRunning && isPaused -> "Pausado"
                isRunning -> "Ativo"
                else -> "Inativo"
            }
            val statusColor = when {
                isRunning && isPaused -> RunsTheme.colors.warning
                isRunning -> RunsTheme.colors.success
                else -> RunsTheme.colors.textTertiary
            }
            RunsCard(
                borderColor = when {
                    isRunning && !isPaused -> RunsTheme.colors.success.copy(alpha = 0.45f)
                    isRunning && isPaused -> RunsTheme.colors.warning.copy(alpha = 0.40f)
                    else -> RunsTheme.colors.border
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isRunning && !isPaused) RunsTheme.colors.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = if (isRunning && !isPaused) RunsTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Escudo Visual IA",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Deteta nudez, conteúdo adulto e sugestivo em qualquer app com o ecrã ligado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(label = statusLabel, dotColor = statusColor)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Privacidade: os frames são analisados apenas em memória via IA integrada e nunca são guardados no telemóvel. Podes pausar ou parar a qualquer momento na notificação.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!vs.lastError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = vs.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = RunsTheme.colors.danger
                    )
                } else if (vs.lastMessage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Último aviso: ${vs.lastMessage} · Bloqueios hoje: ${vs.blocksToday}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Intervalo de análise: ${state.visualScanIntervalSeconds}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 7, 10, 15).forEach { sec ->
                        val selected = state.visualScanIntervalSeconds == sec
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptics.tick()
                                onSetVisualScanInterval(sec)
                            },
                            label = { Text("${sec}s") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("visual_interval_${sec}s")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                if (!isRunning) {
                    Button(
                        onClick = {
                            haptics.confirm()
                            onStartVisualShield()
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_visual_shield_button")
                    ) {
                        Text("Ativar Escudo Visual IA")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                haptics.tick()
                                onTogglePauseVisualShield()
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pause_visual_shield_button")
                        ) {
                            Text(if (isPaused) "Retomar" else "Pausar")
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.confirm()
                                onStopVisualShield()
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("stop_visual_shield_button")
                        ) {
                            Text("Parar", color = RunsTheme.colors.danger)
                        }
                    }
                }
            }
        }

        // Card Bloqueio de Links Externos no Pinterest
        item {
            RunsCard(
                borderColor = if (state.pinterestLinkBlockEnabled) RunsTheme.colors.success.copy(alpha = 0.40f) else RunsTheme.colors.border
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (state.pinterestLinkBlockEnabled) RunsTheme.colors.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.LinkOff,
                                    contentDescription = null,
                                    tint = if (state.pinterestLinkBlockEnabled) RunsTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Bloquear links no Pinterest",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Bloqueia todos os links e sites externos abertos dentro do Pinterest (requer Acessibilidade ativa).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    AppleSwitch(
                        checked = state.pinterestLinkBlockEnabled,
                        onCheckedChange = {
                            haptics.confirm()
                            onTogglePinterestLinkBlock(it)
                        },
                        modifier = Modifier.testTag("pinterest_link_block_switch")
                    )
                }
            }
        }

        // Card Proteção contra Desativação nos Ajustes (Shizuku / App Ops watchdog)
        item {
            val unlockActive = state.tempSettingsUnlockUntilMs > System.currentTimeMillis()
            val unlockMinLeft = if (unlockActive) {
                ((state.tempSettingsUnlockUntilMs - System.currentTimeMillis()) / 60_000L + 1L).coerceAtLeast(1L)
            } else 0L
            RunsCard(
                borderColor = if (state.settingsSelfProtectEnabled) RunsTheme.colors.coach.copy(alpha = 0.45f) else RunsTheme.colors.border
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RunsTheme.colors.coachContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = RunsTheme.colors.coach,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Proteger página do Winners",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Bloqueia apenas a página do Winners nos Ajustes do Android e alerta se permissões forem revogadas fora da app (inclusive via Shizuku + App Ops).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    AppleSwitch(
                        checked = state.settingsSelfProtectEnabled,
                        onCheckedChange = {
                            haptics.confirm()
                            onToggleSettingsSelfProtect(it)
                        },
                        modifier = Modifier.testTag("settings_self_protect_switch")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        haptics.confirm()
                        onRequestTempSettingsUnlock()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("temp_unlock_settings_button")
                ) {
                    Text(
                        if (unlockActive) "Ajustes liberados (${unlockMinLeft} min restantes)"
                        else "Desbloquear Ajustes por 5 min"
                    )
                }
            }
        }

        // Card compacto de Persistência & Anti-Desinstalação
        item {
            val readinessItems = listOf(
                "Auto-início" to state.autoStartOnBoot,
                "Bateria" to state.permissions.isIgnoringBatteryOptimizations,
                "Admin" to state.permissions.isDeviceAdminActive,
                "PIN" to state.hasPin
            )
            val readyCount = readinessItems.count { it.second }
            RunsCard(
                modifier = Modifier
                    .runsStaggeredEntrance(1)
                    .clickable {
                        haptics.tick()
                        onOpenPersistenceSettings()
                    }
                    .testTag("protection_persistence_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (readyCount == readinessItems.size) {
                                RunsTheme.colors.successContainer
                            } else {
                                RunsTheme.colors.warningContainer
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = RunsSymbols.ReturnKey,
                                    contentDescription = null,
                                    tint = if (readyCount == readinessItems.size) {
                                        RunsTheme.colors.success
                                    } else {
                                        RunsTheme.colors.warning
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Reinício & Anti-desinstalação",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (readyCount == readinessItems.size) {
                                    "Tudo pronto para sobreviver ao reinício"
                                } else {
                                    "Toque para configurar em Ajustes"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = "$readyCount/${readinessItems.size}",
                        dotColor = if (readyCount == readinessItems.size) {
                            RunsTheme.colors.success
                        } else {
                            RunsTheme.colors.warning
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    readinessItems.forEach { (label, ok) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (ok) {
                                RunsTheme.colors.successContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (ok) RunsTheme.colors.success else RunsTheme.colors.textTertiary.copy(alpha = 0.65f))
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Mostrador de Foco em Arco Semicircular (inspirado na referência do gauge)
        item {
            RunsCard(modifier = Modifier.runsStaggeredEntrance(2)) {
                Text("Modo Foco", style = MaterialTheme.typography.titleMedium)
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
                        text = "Escolha a duração para entrar em silêncio digital:",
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

        // Abas em pílula estilo iOS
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
                            placeholder = { Text("exemplo.com ou link completo") },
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
                        footer = "Lista imutável: nomes adicionados à restrição não podem ser apagados."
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
                                        text = "${item.category} · ${item.source}" + if (item.hitCount > 0) " · ${item.hitCount} bloq." else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(label = "Fixo", dotColor = RunsTheme.colors.textTertiary)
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
                    InsetGroupedSection(
                        title = "Palavras-chave (${state.keywords.size})",
                        footer = "Palavras adicionadas permanecem registradas na lista de restrição."
                    ) {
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
                                StatusPill(label = "Fixo", dotColor = RunsTheme.colors.textTertiary)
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
                            title = "Acesso ao Uso necessário",
                            description = "Para ler o tempo real por app e aplicar limites diários, autorize o Runs nas configurações do Android.",
                            actionLabel = "Abrir configurações",
                            onAction = onOpenUsageAccessSettings
                        )
                    }
                }
                if (state.appLimits.isNotEmpty()) {
                    item {
                        InsetGroupedSection(
                            title = "Limites ativos",
                            footer = "Limites configurados não podem ser removidos da lista; toque em um app abaixo para ajustar o tempo."
                        ) {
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
                                            text = "${realUsage}m usados hoje · limite ${limit.dailyLimitMinutes}m",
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
                        InsetGroupedSection(title = "Apps instalados") {
                            state.installedApps.take(20).forEachIndexed { idx, app ->
                                if (idx > 0) InsetDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedAppForLimit = app }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = if (state.permissions.hasUsageAccess) "${app.usedTodayMinutes} min hoje" else "Toque para definir limite",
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
                    RunsCard(
                        containerColor = RunsTheme.colors.coachContainer,
                        borderColor = RunsTheme.colors.coach.copy(alpha = 0.35f)
                    ) {
                        Text("Modo Sono automático", style = MaterialTheme.typography.titleSmall, color = RunsTheme.colors.coach)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Ao chegar o horário configurado no Modo Sono, o Runs bloqueia a tela e barra aplicativos noturnos/de alto risco, liberando apenas apps essenciais de emergência (ligação, contatos, alarme e mensagens).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                item {
                    Button(
                        onClick = { showScheduleDialog = true },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("add_schedule_button")
                    ) {
                        Icon(RunsSymbols.WindowClock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Novo agendamento")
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
                ) { Text("Salvar") }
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
            title = { Text("Novo agendamento") },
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
                        FilterChip(selected = mode == "sono", onClick = { mode = "sono" }, label = { Text("Modo Sono") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = mode == "foco", onClick = { mode = "foco" }, label = { Text("Modo Foco") }, modifier = Modifier.heightIn(min = 48.dp))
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
                ) { Text("Salvar") }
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
private fun ProtectionMiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

