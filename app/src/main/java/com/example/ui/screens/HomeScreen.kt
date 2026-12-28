package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RunsRepository
import com.example.data.local.GoalEntity
import com.example.data.local.PendingConfirmationEntity
import com.example.mascot.RunsMascot
import com.example.ui.RunsUiState
import com.example.ui.UpdateDownloadState
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RunsTheme
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: RunsUiState,
    onInteractMascot: () -> Unit,
    onOpenCoach: () -> Unit,
    onRequestToggleVpn: () -> Unit,
    onStartQuickFocus: () -> Unit,
    onCancelFocus: () -> Unit,
    onToggleGoal: (GoalEntity) -> Unit,
    onNavigateToHabits: () -> Unit,
    onNavigateToProtection: () -> Unit,
    onApproveConfirmation: (PendingConfirmationEntity) -> Unit,
    onRejectConfirmation: (PendingConfirmationEntity) -> Unit,
    onTriggerOneTapUpdate: () -> Unit,
    onCancelApkDownload: () -> Unit,
    onDismissUpdateBanner: () -> Unit
) {
    val pending = state.pendingConfirmations.filter { it.status == "PENDENTE" }
    val todayGoals = state.goals.filter { it.frequency == "diaria" }
    val completedToday = todayGoals.count { it.isCompleted }
    val activeFocus = state.focusRemainingSeconds > 0L
    val isDark = RunsTheme.colors.isDark
    val haptics = rememberRunsHaptics()

    val greeting = remember(state.userName) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val salutation = when {
            hour < 12 -> "Bom dia"
            hour < 18 -> "Boa tarde"
            else -> "Boa noite"
        }
        val cleanName = state.userName.trim()
        if (cleanName.isNotEmpty()) "$salutation, $cleanName" else salutation
    }

    val goalMinutes = state.dailyFocusGoalMinutes.coerceAtLeast(15)
    val goalProgress by animateFloatAsState(
        targetValue = (state.focusMinutesToday.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "home_daily_goal_progress"
    )

    val headerBrush = Brush.verticalGradient(
        colors = listOf(
            RunsTheme.colors.heroTop,
            RunsTheme.colors.heroMid,
            if (isDark) Color(0xFF080B11) else Color(0xFF4FB6FF)
        )
    )
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 112.dp + navBottomInset)
    ) {
        // Cabeçalho Atmosférico + Gradient Wave
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBrush)
            ) {
                WinnersGradientWaveBackground(
                    modifier = Modifier.matchParentSize(),
                    primaryWaveColor = RunsTheme.colors.skyAccent,
                    secondaryWaveColor = RunsTheme.colors.coach
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp)
                        .padding(top = 8.dp, bottom = 26.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = greeting.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.7.sp
                            ),
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.mascotName.ifBlank { "Winners" },
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp,
                                lineHeight = 32.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    GlassCircleIconButton(
                        icon = RunsSymbols.ChatCore,
                        contentDescription = "Abrir Coach IA",
                        onClick = onOpenCoach,
                        modifier = Modifier.testTag("home_top_coach_button")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                WeeklyDateStrip(onBlueHeader = true)

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Hoje",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = Color.White.copy(alpha = 0.84f)
                        )
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "$completedToday",
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 40.sp,
                                    lineHeight = 42.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White
                            )
                            Text(
                                text = if (todayGoals.size == 1) "meta concluída" else "metas concluídas",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.padding(bottom = 7.dp)
                            )
                        }
                    }

                    // Pill luminoso estilo referência "Active"
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (state.isVpnActive) Color(0xFFD9F9E3) else Color.White.copy(alpha = 0.20f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                haptics.confirm()
                                onRequestToggleVpn()
                            }
                            .testTag("home_vpn_status_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isVpnActive) Color(0xFF18A558) else Color.White.copy(alpha = 0.85f))
                            )
                            Text(
                                text = if (state.isVpnActive) "Ativo" else "Offline",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (state.isVpnActive) Color(0xFF106B38) else Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Indicador translúcido da meta diária de foco escolhida no onboarding
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Meta diária",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = Color.White.copy(alpha = 0.90f)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.24f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(goalProgress.coerceAtLeast(if (state.focusMinutesToday > 0) 0.04f else 0f))
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White)
                            )
                        }
                        Text(
                            text = "${state.focusMinutesToday}/${goalMinutes}m",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3 Mini Métricas horizontais estilo cabeçalho Apple
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HeaderStatItem(
                        value = "${state.blockedTodayCount}",
                        label = "Bloqueios",
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClick = onNavigateToProtection)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(30.dp),
                        color = Color.White.copy(alpha = 0.22f)
                    )
                    HeaderStatItem(
                        value = "${state.focusMinutesToday}m",
                        label = "Foco hoje",
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClick = if (activeFocus) onCancelFocus else onStartQuickFocus)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(30.dp),
                        color = Color.White.copy(alpha = 0.22f)
                    )
                    HeaderStatItem(
                        value = "${state.habits.maxOfOrNull { it.currentStreak } ?: 0}d",
                        label = "Sequência",
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClick = onNavigateToHabits)
                    )
                }
                }
            }
        }

        // Folha arredondada subindo sobre o gradiente atmosférico
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-18).dp)
                    .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp)
                    .padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val dlState = state.downloadState
                val availableUpdate = state.availableUpdate
                val showUpdateBanner = dlState is UpdateDownloadState.Downloading ||
                    dlState is UpdateDownloadState.ReadyToInstall ||
                    dlState is UpdateDownloadState.AwaitingInstallPermission ||
                    (availableUpdate != null && !availableUpdate.versionName.equals(state.updateBannerDismissedVersion, ignoreCase = true))

                AnimatedVisibility(
                    visible = showUpdateBanner,
                    enter = fadeIn() + expandVertically(animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f)),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val targetVersion = when (dlState) {
                        is UpdateDownloadState.Downloading -> dlState.versionName
                        is UpdateDownloadState.ReadyToInstall -> dlState.versionName
                        is UpdateDownloadState.AwaitingInstallPermission -> dlState.versionName
                        else -> availableUpdate?.versionName.orEmpty()
                    }
                    RunsCard(
                        modifier = Modifier.testTag("home_update_banner"),
                        containerColor = MaterialTheme.colorScheme.surface,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.36f else 0.24f),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = RunsSymbols.InstallPackage,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = when (dlState) {
                                            is UpdateDownloadState.Downloading -> "Baixando v$targetVersion"
                                            is UpdateDownloadState.ReadyToInstall -> "APK pronto (v$targetVersion)"
                                            is UpdateDownloadState.AwaitingInstallPermission -> "Autorizar instalação"
                                            else -> "Winners v$targetVersion disponível"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = when (dlState) {
                                        is UpdateDownloadState.Downloading -> {
                                            val dlText = String.format(Locale.US, "%.1f MB", dlState.downloadedMb)
                                            if (dlState.progressPercent != null) {
                                                "${dlState.progressPercent}% · $dlText"
                                            } else {
                                                "Baixando · $dlText"
                                            }
                                        }
                                        is UpdateDownloadState.ReadyToInstall -> "Toque em Instalar para concluir"
                                        is UpdateDownloadState.AwaitingInstallPermission -> "Permita fontes conhecidas e toque em Instalar"
                                        else -> "v${state.currentVersionName} → v$targetVersion em 1 toque"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            when (dlState) {
                                is UpdateDownloadState.Downloading -> {
                                    TextButton(
                                        onClick = {
                                            haptics.tick()
                                            onCancelApkDownload()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("home_update_cancel_button")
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
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("home_update_action_button")
                                    ) {
                                        Text("Instalar")
                                    }
                                }
                                else -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = {
                                                haptics.tick()
                                                onDismissUpdateBanner()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Depois", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Button(
                                            onClick = {
                                                haptics.confirm()
                                                onTriggerOneTapUpdate()
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("home_update_action_button")
                                        ) {
                                            Text("Atualizar")
                                        }
                                    }
                                }
                            }
                        }

                        if (dlState is UpdateDownloadState.Downloading) {
                            Spacer(modifier = Modifier.height(10.dp))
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

                // Card Protagonista do Mascote Runs Metamórfico com aura suave reativa à emoção
                RunsCard(
                    modifier = Modifier.runsStaggeredEntrance(0),
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = if (isDark) state.mascotEmotion.ringColor.copy(alpha = 0.30f) else RunsTheme.colors.border,
                    contentPadding = PaddingValues(15.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = "${state.mascotEmotion.labelPt} · ${state.mascotEmotion.shapeLabelPt}",
                            dotColor = state.mascotEmotion.ringColor
                        )
                        val visualOn = state.visualShieldStatus.isRunning && !state.visualShieldStatus.isPaused
                        StatusPill(
                            label = if (visualOn) "Escudo IA" else "Coach IA",
                            dotColor = if (visualOn) RunsTheme.colors.success else RunsTheme.colors.coach
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(188.dp)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            state.mascotEmotion.ringColor.copy(alpha = if (isDark) 0.22f else 0.14f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        RunsMascot(
                            emotion = state.mascotEmotion,
                            size = 162.dp,
                            showArmsAndLegs = state.showArmsAndLegs,
                            visualStyle = state.mascotVisualStyle,
                            expression = state.mascotExpression,
                            expressionSeq = state.mascotExpressionSeq,
                            onTap = {
                                haptics.tap()
                                onInteractMascot()
                            }
                        )
                    }

                    AnimatedContent(
                        targetState = state.mascotBubble,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "mascot_bubble"
                    ) { text ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(0.6.dp, RunsTheme.colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                if (activeFocus) onCancelFocus() else onStartQuickFocus()
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_focus_button")
                        ) {
                            Icon(
                                imageVector = if (activeFocus) RunsSymbols.StopSquare else RunsSymbols.Chronograph,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (activeFocus) formatSecondsMmSs(state.focusRemainingSeconds) else "Foco 25m",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenCoach,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = RunsTheme.colors.coachContainer,
                                contentColor = RunsTheme.colors.coach
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_open_coach_button")
                        ) {
                            Icon(
                                imageVector = RunsSymbols.DialogWaves,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Coach IA",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Confirmação pendente opcional
                if (pending.isNotEmpty()) {
                    val item = pending.first()
                    RunsCard(
                        containerColor = RunsTheme.colors.warningContainer,
                        borderColor = RunsTheme.colors.warning.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = "Aviso pendente (${pending.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = RunsTheme.colors.warning
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(item.actionTitle, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApproveConfirmation(item) },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("Aprovar") }
                            OutlinedButton(
                                onClick = { onRejectConfirmation(item) },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("Rejeitar") }
                        }
                    }
                }

                // Resumo compacto do Modo de Proteção (um toque abre a aba Proteção)
                val preset = state.protectionPreset
                val shieldDot = when {
                    preset == com.example.guardian.ProtectionPreset.LEVE -> RunsTheme.colors.coach
                    state.isVpnActive -> RunsTheme.colors.success
                    else -> RunsTheme.colors.warning
                }
                val shieldSubtitle = when {
                    preset == com.example.guardian.ProtectionPreset.LEVE -> "Avisos gentis ativos · toca para ajustar"
                    state.isVpnActive -> "${state.blockedTodayCount} tentações barradas hoje"
                    else -> "Toca para concluir a ativação do escudo"
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, RunsTheme.colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onNavigateToProtection)
                        .testTag("home_protection_mode_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = shieldDot.copy(alpha = 0.14f),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = RunsSymbols.LockArch,
                                    contentDescription = null,
                                    tint = shieldDot,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modo ${preset.labelPt}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = shieldSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = if (preset == com.example.guardian.ProtectionPreset.LEVE) "Suave" else if (state.isVpnActive) "Ativo" else "Pendente",
                            dotColor = shieldDot
                        )
                    }
                }

                // Metas de Hoje (máx. 3 itens para leitura rápida)
                RunsSectionHeader(
                    title = "Metas de hoje",
                    subtitle = if (todayGoals.isEmpty()) "Define o teu ritmo" else "$completedToday de ${todayGoals.size} concluídas",
                    trailing = {
                        TextButton(onClick = onNavigateToHabits, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Ver tudo")
                        }
                    }
                )

                if (todayGoals.isEmpty()) {
                    Box(modifier = Modifier.runsStaggeredEntrance(2)) {
                        EmptyStatePanel(
                            icon = RunsSymbols.FlagSlanted,
                            title = "Nenhuma meta diária ainda",
                            description = "Adiciona uma meta simples para celebrares o teu progresso hoje.",
                            actionLabel = "Criar meta",
                            onAction = onNavigateToHabits
                        )
                    }
                } else {
                    InsetGroupedSection(modifier = Modifier.runsStaggeredEntrance(2)) {
                        todayGoals.take(3).forEachIndexed { index, goal ->
                            if (index > 0) InsetDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (goal.isCompleted) haptics.tick() else haptics.success()
                                        onToggleGoal(goal)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("home_goal_${goal.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (goal.isCompleted) RunsSymbols.DotCircle else RunsSymbols.OpenRing,
                                    contentDescription = if (goal.isCompleted) "Meta concluída" else "Concluir meta",
                                    tint = if (goal.isCompleted) RunsTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = goal.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        textDecoration = if (goal.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (goal.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (goal.description.isNotBlank()) {
                                        Text(
                                            text = goal.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (goal.isCompleted) RunsTheme.colors.successContainer else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (goal.isCompleted) "Feito" else "Fazer",
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                        color = if (goal.isCompleted) RunsTheme.colors.success else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderStatItem(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = Color.White
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.78f)
        )
    }
}
