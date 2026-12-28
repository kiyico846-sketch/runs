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
import com.example.ui.theme.JetBrainsMonoFontFamily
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
    var showComparison by remember { mutableStateOf(false) }
    var showAchievements by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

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
            if (isDark) Color(0xFF080B11) else Color(0xFF7BC8FF)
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
                    .background(heroBrush)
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
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White
                        )
                    }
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
                // 3 KPIs humanos diretos
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .runsStaggeredEntrance(0),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProductivityKpiCard(
                        icon = RunsSymbols.ClockRing,
                        accent = MaterialTheme.colorScheme.primary,
                        label = "Foco",
                        value = formatMinutesCompact(totalFocusWeek),
                        subtitle = "últimos 7 dias",
                        modifier = Modifier.weight(1f)
                    )
                    ProductivityKpiCard(
                        icon = RunsSymbols.GuardHex,
                        accent = RunsTheme.colors.danger,
                        label = "Barradas",
                        value = "$totalBlocksWeek",
                        subtitle = "tentações",
                        modifier = Modifier.weight(1f)
                    )
                    ProductivityKpiCard(
                        icon = RunsSymbols.CalendarDot,
                        accent = RunsTheme.colors.success,
                        label = "No alvo",
                        value = "$daysHitGoal/7",
                        subtitle = "dias",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Gráfico único e limpo de Foco Semanal
                RunsCard(
                    modifier = Modifier.runsStaggeredEntrance(1),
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
                                text = "Toca num dia para ver detalhes",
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

                // Tempo de tela real do aparelho
                if (!state.permissions.hasUsageAccess) {
                    Box(modifier = Modifier.runsStaggeredEntrance(2)) {
                        EmptyStatePanel(
                            icon = RunsSymbols.DeviceOutline,
                            title = "Ativa o acesso ao uso",
                            description = "Para veres as apps em que passas mais tempo hoje.",
                            actionLabel = "Autorizar",
                            onAction = onOpenUsageAccessSettings
                        )
                    }
                } else if (topUsedApps.isNotEmpty()) {
                    val totalTodayAppMin = topUsedApps.sumOf { it.usedTodayMinutes }
                    WinnersSegmentedAllocationTile(
                        title = "Tempo de tela hoje",
                        totalLabel = formatMinutesCompact(totalTodayAppMin),
                        slices = topUsedApps.map { app ->
                            BentoSegmentSlice(
                                label = app.label,
                                value = app.usedTodayMinutes,
                                valueLabel = formatMinutesCompact(app.usedTodayMinutes)
                            )
                        },
                        modifier = Modifier.runsStaggeredEntrance(2)
                    )
                }

                // Conquistas (recolhível para encurtar a tela)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, RunsTheme.colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            haptics.tick()
                            showAchievements = !showAchievements
                        }
                        .testTag("progress_achievements_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Conquistas",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "$unlockedCount de ${state.achievements.size} desbloqueadas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (showAchievements) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (showAchievements) "Fechar conquistas" else "Ver conquistas",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (showAchievements) {
                    InsetGroupedSection {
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
                            }
                        }
                    }
                }

                // Histórico recente (recolhível para encurtar a tela)
                val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, RunsTheme.colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            haptics.tick()
                            showHistory = !showHistory
                        }
                        .testTag("progress_history_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Histórico recente",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "${state.recentEvents.size.coerceAtMost(15)} eventos registados",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (showHistory) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (showHistory) "Fechar histórico" else "Ver histórico",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (showHistory) {
                    InsetGroupedSection {
                        if (state.recentEvents.isEmpty()) {
                            Text(
                                text = "Os eventos registados aparecerão aqui.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            state.recentEvents.take(12).forEachIndexed { idx, ev ->
                                if (idx > 0) InsetDivider()
                                val isBlockEvent = ev.eventType.contains("BLOQ", ignoreCase = true) ||
                                    ev.target.contains("bloque", ignoreCase = true)
                                val isFocusEvent = ev.eventType.contains("FOCO", ignoreCase = true) ||
                                    ev.target.contains("foco", ignoreCase = true)
                                val badgeColor = when {
                                    isBlockEvent -> RunsTheme.colors.danger
                                    isFocusEvent -> RunsTheme.colors.success
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ev.target, style = MaterialTheme.typography.titleSmall)
                                        Text(ev.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = fmt.format(Date(ev.timestamp)),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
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
                fontFamily = JetBrainsMonoFontFamily,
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
