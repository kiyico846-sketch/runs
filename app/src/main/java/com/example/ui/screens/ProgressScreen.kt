package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.RunsUiState
import com.example.ui.components.*
import com.example.ui.theme.RunsTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun ProgressScreen(
    state: RunsUiState,
    onOpenUsageAccessSettings: () -> Unit
) {
    val isDark = RunsTheme.colors.isDark
    val haptics = rememberRunsHaptics()
    var showComparison by remember { mutableStateOf(true) }

    val labels = remember { buildLast7DayLabels() }
    val curFocus = if (state.weeklyFocusMin.size == 7) state.weeklyFocusMin else List(7) { 0 }
    val prevFocus = if (state.prevWeeklyFocusMin.size == 7) state.prevWeeklyFocusMin else List(7) { 0 }
    val curBlocks = if (state.weeklyBlocks.size == 7) state.weeklyBlocks else List(7) { 0 }
    val prevBlocks = if (state.prevWeeklyBlocks.size == 7) state.prevWeeklyBlocks else List(7) { 0 }

    val totalFocusWeek = curFocus.sum()
    val totalFocusPrev = state.totalFocusPrevWeek
    val focusDelta = totalFocusWeek - totalFocusPrev
    val focusDeltaPct = if (totalFocusPrev > 0) ((focusDelta.toFloat() / totalFocusPrev.toFloat()) * 100f).toInt() else null

    val totalBlocksWeek = curBlocks.sum()
    val blocksDelta = totalBlocksWeek - state.totalBlocksPrevWeek

    val dailyGoal = state.dailyFocusGoalMinutes.coerceAtLeast(15)
    val weeklyGoal = dailyGoal * 7
    val weeklyGoalProgress by animateFloatAsState(
        targetValue = (totalFocusWeek.toFloat() / weeklyGoal.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "weekly_goal_progress"
    )

    val avgDailyMin = totalFocusWeek / 7
    val daysHitGoal = curFocus.count { it >= dailyGoal }
    val bestIdx = remember(curFocus) {
        val m = curFocus.maxOrNull() ?: 0
        if (m > 0) curFocus.indexOfFirst { it == m } else -1
    }
    val bestDayLabel = if (bestIdx >= 0) "${labels[bestIdx].short} · ${formatMinutesCompact(curFocus[bestIdx])}" else "—"

    val unlockedCount = state.achievements.count { it.unlockedAt != null }
    val topUsedApps = state.installedApps.filter { it.usedTodayMinutes > 0 }.take(5)

    val heroBrush = Brush.verticalGradient(
        colors = listOf(
            RunsTheme.colors.heroTop,
            RunsTheme.colors.heroMid,
            if (isDark) Color(0xFF000000) else Color(0xFF7BC8FF)
        )
    )

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 112.dp + navBottomInset)
    ) {
        // Cabeçalho Atmosférico em destaque (Progresso como vitrine de produtividade)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(heroBrush)
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp, bottom = 32.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ÚLTIMOS 7 DIAS",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = "Progresso",
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.24f))
                    ) {
                        val deltaText = when {
                            totalFocusPrev == 0 && totalFocusWeek == 0 -> "Primeira semana"
                            totalFocusPrev == 0 -> "Sem base anterior"
                            focusDeltaPct != null && focusDeltaPct > 0 -> "+$focusDeltaPct% vs sem. ant."
                            focusDeltaPct != null && focusDeltaPct < 0 -> "$focusDeltaPct% vs sem. ant."
                            else -> "Estável"
                        }
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    totalFocusPrev > 0 && focusDelta > 0 -> RunsSymbols.ArrowUpRight
                                    totalFocusPrev > 0 && focusDelta < 0 -> RunsSymbols.ArrowDownRight
                                    else -> RunsSymbols.TrendFlat
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = deltaText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = formatMinutesCompact(totalFocusWeek),
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 44.sp,
                                lineHeight = 46.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White
                        )
                        Text(
                            text = "de foco concluído na semana",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.84f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (daysHitGoal > 0) Color(0xFFD9F9E3) else Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "$daysHitGoal/7 metas",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = if (daysHitGoal > 0) Color(0xFF106B38) else Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Barra translúcida de progresso da meta semanal
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.20f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Meta semanal",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(weeklyGoalProgress.coerceAtLeast(if (totalFocusWeek > 0) 0.04f else 0f))
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White)
                            )
                        }
                        Text(
                            text = "${formatMinutesCompact(totalFocusWeek)}/${formatMinutesCompact(weeklyGoal)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Folha arredondada subindo sobre o gradiente
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-18).dp)
                    .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp)
                    .padding(top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Gráfico Detalhado e Interativo de Foco Semanal
                RunsCard(
                    modifier = Modifier.runsStaggeredEntrance(0),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tempo de foco semanal", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Toque em um dia para inspecionar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (showComparison) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                0.8.dp,
                                if (showComparison) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else RunsTheme.colors.border
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    haptics.tick()
                                    showComparison = !showComparison
                                }
                                .testTag("progress_compare_toggle")
                        ) {
                            Text(
                                text = "Comparar",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                color = if (showComparison) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    InteractiveFocusWeeklyChart(
                        currentWeek = curFocus,
                        previousWeek = prevFocus,
                        sessionsPerDay = state.weeklyFocusSessions,
                        dailyGoalMinutes = dailyGoal,
                        showComparison = showComparison
                    )
                }

                // Grade 2x2 de Estatísticas de Produtividade
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .runsStaggeredEntrance(1),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProductivityKpiCard(
                        icon = RunsSymbols.ClockRing,
                        accent = MaterialTheme.colorScheme.primary,
                        label = "Média diária",
                        value = formatMinutesCompact(avgDailyMin),
                        subtitle = "meta ${formatMinutesCompact(dailyGoal)}/dia",
                        modifier = Modifier.weight(1f)
                    )
                    ProductivityKpiCard(
                        icon = RunsSymbols.CrownPeak,
                        accent = RunsTheme.colors.warning,
                        label = "Melhor dia",
                        value = bestDayLabel,
                        subtitle = "pico da semana",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .runsStaggeredEntrance(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProductivityKpiCard(
                        icon = RunsSymbols.CalendarDot,
                        accent = RunsTheme.colors.success,
                        label = "Dias na meta",
                        value = "$daysHitGoal/7",
                        subtitle = "${((daysHitGoal / 7f) * 100f).toInt()}% de consistência",
                        modifier = Modifier.weight(1f)
                    )
                    ProductivityKpiCard(
                        icon = RunsSymbols.CompareBars,
                        accent = RunsTheme.colors.coach,
                        label = "Vs sem. anterior",
                        value = when {
                            totalFocusPrev == 0 -> "—"
                            focusDelta > 0 -> "+${formatMinutesCompact(focusDelta)}"
                            focusDelta < 0 -> "-${formatMinutesCompact(abs(focusDelta))}"
                            else -> "0m"
                        },
                        subtitle = if (totalFocusPrev == 0) "aguardando base" else "${formatMinutesCompact(totalFocusPrev)} na ant.",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Bloqueios DNS (7 dias) com comparativo
                RunsCard(
                    modifier = Modifier.runsStaggeredEntrance(3),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Bloqueios DNS", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = when {
                                    state.totalBlocksPrevWeek == 0 -> "$totalBlocksWeek bloqueios nos últimos 7 dias"
                                    blocksDelta > 0 -> "$totalBlocksWeek (+$blocksDelta vs sem. anterior)"
                                    blocksDelta < 0 -> "$totalBlocksWeek (${blocksDelta} vs sem. anterior)"
                                    else -> "$totalBlocksWeek (igual à semana anterior)"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(label = "VPN local", dotColor = RunsTheme.colors.success)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    EnhancedBlocksBarChart(
                        values = curBlocks,
                        previousValues = prevBlocks
                    )
                }

                // Tempo de tela real do aparelho
                if (!state.permissions.hasUsageAccess) {
                    Box(modifier = Modifier.runsStaggeredEntrance(4)) {
                        EmptyStatePanel(
                            icon = RunsSymbols.DeviceOutline,
                            title = "Ative o Acesso ao Uso",
                            description = "O Runs exibe apenas dados reais do seu aparelho. Conceda permissão para ver os apps mais usados hoje.",
                            actionLabel = "Autorizar acesso",
                            onAction = onOpenUsageAccessSettings
                        )
                    }
                } else if (topUsedApps.isNotEmpty()) {
                    val maxMin = topUsedApps.maxOf { it.usedTodayMinutes }.coerceAtLeast(1)
                    InsetGroupedSection(
                        title = "Tempo de tela hoje",
                        modifier = Modifier.runsStaggeredEntrance(4)
                    ) {
                        topUsedApps.forEachIndexed { idx, app ->
                            if (idx > 0) InsetDivider()
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(app.label, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = formatMinutesCompact(app.usedTodayMinutes),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { app.usedTodayMinutes.toFloat() / maxMin.toFloat() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                }

                // Conquistas
                InsetGroupedSection(
                    title = "Conquistas ($unlockedCount/${state.achievements.size})",
                    modifier = Modifier.runsStaggeredEntrance(5)
                ) {
                    state.achievements.forEachIndexed { idx, ach ->
                        if (idx > 0) InsetDivider()
                        val unlocked = ach.unlockedAt != null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (unlocked) RunsTheme.colors.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = when (ach.iconKey) {
                                            "flag" -> RunsSymbols.FlagSlanted
                                            "timer" -> RunsSymbols.Chronograph
                                            "flame" -> RunsSymbols.StreakSpark
                                            "trophy" -> RunsSymbols.MedalHex
                                            "shield" -> RunsSymbols.GuardHex
                                            "hub" -> RunsSymbols.HubNodes
                                            else -> RunsSymbols.PadlockPin
                                        },
                                        contentDescription = null,
                                        tint = if (unlocked) RunsTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ach.title, style = MaterialTheme.typography.titleMedium)
                                Text(ach.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (unlocked) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(RunsTheme.colors.successContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(RunsTheme.colors.success)
                                    )
                                }
                            }
                        }
                    }
                }

                // Histórico recente
                val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                InsetGroupedSection(title = "Histórico recente") {
                    if (state.recentEvents.isEmpty()) {
                        Text(
                            text = "Os eventos registrados pelo Runs aparecerão aqui em ordem cronológica.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        state.recentEvents.take(15).forEachIndexed { idx, ev ->
                            if (idx > 0) InsetDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(ev.target, style = MaterialTheme.typography.titleSmall)
                                    Text(ev.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = fmt.format(Date(ev.timestamp)),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = RunsTheme.colors.textTertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductivityKpiCard(
    icon: ImageVector,
    accent: Color,
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    RunsCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = RunsTheme.colors.textTertiary,
            maxLines = 1
        )
    }
}
