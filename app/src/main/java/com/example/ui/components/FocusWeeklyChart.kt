package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RunsTheme
import java.util.Calendar
import kotlin.math.abs

private val WEEKDAY_SHORT_PT = arrayOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")
private val WEEKDAY_FULL_PT = arrayOf(
    "Domingo", "Segunda-feira", "Terça-feira", "Quarta-feira",
    "Quinta-feira", "Sexta-feira", "Sábado"
)

data class DayLabelInfo(
    val short: String,
    val full: String,
    val isToday: Boolean
)

fun buildLast7DayLabels(): List<DayLabelInfo> {
    val cal = Calendar.getInstance()
    return (6 downTo 0).map { offset ->
        val dayCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
        val dow = dayCal.get(Calendar.DAY_OF_WEEK) - 1
        DayLabelInfo(
            short = if (offset == 0) "Hoje" else WEEKDAY_SHORT_PT[dow],
            full = when (offset) {
                0 -> "Hoje"
                1 -> "Ontem (${WEEKDAY_SHORT_PT[dow]})"
                else -> WEEKDAY_FULL_PT[dow]
            },
            isToday = offset == 0
        )
    }
}

fun formatMinutesCompact(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

/**
 * Gráfico semanal interativo de tempo de foco com linha tracejada de meta diária
 * e barras comparativas da semana anterior (dados reais de 14 dias do Room).
 */
@Composable
fun InteractiveFocusWeeklyChart(
    currentWeek: List<Int>,
    previousWeek: List<Int>,
    sessionsPerDay: List<Int>,
    dailyGoalMinutes: Int,
    showComparison: Boolean,
    modifier: Modifier = Modifier
) {
    val haptics = rememberRunsHaptics()
    val safeCur = if (currentWeek.size == 7) currentWeek else List(7) { 0 }
    val safePrev = if (previousWeek.size == 7) previousWeek else List(7) { 0 }
    val safeSessions = if (sessionsPerDay.size == 7) sessionsPerDay else List(7) { 0 }
    val labels = remember { buildLast7DayLabels() }
    val goal = dailyGoalMinutes.coerceAtLeast(15)

    var selectedDay by remember { mutableIntStateOf(6) } // Default: Hoje
    val isDark = RunsTheme.colors.isDark
    val primary = MaterialTheme.colorScheme.primary
    val success = RunsTheme.colors.success
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.78f)
    val prevColor = if (isDark) Color(0x55FFFFFF) else Color(0x380B1F38)
    val gridColor = RunsTheme.colors.borderStrong.copy(alpha = 0.5f)

    val maxScale = remember(safeCur, safePrev, goal, showComparison) {
        val curMax = safeCur.maxOrNull() ?: 0
        val prevMax = if (showComparison) safePrev.maxOrNull() ?: 0 else 0
        val raw = maxOf(curMax, prevMax, goal).coerceAtLeast(30)
        // Arredonda ligeiramente para cima para a linha de meta nunca colar no topo
        (raw * 1.15f).toInt().coerceAtLeast(goal + 10)
    }

    val selCur = safeCur[selectedDay]
    val selPrev = safePrev[selectedDay]
    val selSessions = safeSessions[selectedDay]
    val selGoalPct = ((selCur.toFloat() / goal.toFloat()) * 100f).toInt()
    val selHitGoal = selCur >= goal

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Cartão animado de detalhes do dia selecionado
        AnimatedContent(
            targetState = selectedDay,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "focus_day_detail"
        ) { idx ->
            val dCur = safeCur[idx]
            val dPrev = safePrev[idx]
            val dSess = safeSessions[idx]
            val diff = dCur - dPrev
            val pct = ((dCur.toFloat() / goal.toFloat()) * 100f).toInt()
            val hit = dCur >= goal

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.65f),
                border = BorderStroke(0.6.dp, RunsTheme.colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = labels[idx].full,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatMinutesCompact(dCur),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (hit) success else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (dSess == 1) "1 sessão" else "$dSess sessões",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = RunsTheme.colors.textTertiary,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (hit) RunsTheme.colors.successContainer else primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$pct% da meta",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (hit) success else primary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = when {
                                dPrev == 0 && dCur == 0 -> "Sem dados anteriores"
                                dPrev == 0 -> "Novo vs sem. ant."
                                diff > 0 -> "+${diff}m vs sem. ant."
                                diff < 0 -> "-${abs(diff)}m vs sem. ant."
                                else -> "Igual à sem. ant."
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = when {
                                dPrev > 0 && diff > 0 -> success
                                dPrev > 0 && diff < 0 -> RunsTheme.colors.warning
                                else -> RunsTheme.colors.textTertiary
                            }
                        )
                    }
                }
            }
        }

        // Área do gráfico Canvas com linha de meta tracejada e barras comparativas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
        ) {
            val animProgress by animateFloatAsState(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow),
                label = "focus_chart_bars"
            )

            val goalFraction = (goal.toFloat() / maxScale.toFloat()).coerceIn(0.05f, 0.95f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val topPad = 14.dp.toPx()
                val bottomPad = 4.dp.toPx()
                val chartH = size.height - topPad - bottomPad
                val count = 7
                val slotW = size.width / count

                // Grades horizontais suaves (50% e topo)
                val midY = topPad + chartH * 0.5f
                drawLine(
                    color = gridColor.copy(alpha = 0.35f),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = gridColor.copy(alpha = 0.55f),
                    start = Offset(0f, size.height - bottomPad),
                    end = Offset(size.width, size.height - bottomPad),
                    strokeWidth = 1.dp.toPx()
                )

                // Barras dos 7 dias (com barra comparativa da semana anterior ao lado quando ativa)
                safeCur.forEachIndexed { idx, value ->
                    val prevValue = safePrev[idx]
                    val isSelected = idx == selectedDay
                    val hitGoal = value >= goal

                    val centerSlot = idx * slotW + slotW / 2f
                    val curBarW = if (showComparison) slotW * 0.34f else slotW * 0.44f
                    val prevBarW = slotW * 0.22f
                    val gap = slotW * 0.05f

                    val curX = if (showComparison) {
                        centerSlot - (curBarW + prevBarW + gap) / 2f + prevBarW + gap
                    } else {
                        centerSlot - curBarW / 2f
                    }
                    val prevX = curX - prevBarW - gap

                    // Trilho discreto de fundo para a barra atual
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(curX, topPad),
                        size = Size(curBarW, chartH),
                        cornerRadius = CornerRadius(curBarW / 2f, curBarW / 2f)
                    )

                    // Barra comparativa da semana anterior
                    if (showComparison && prevValue > 0) {
                        val ph = (prevValue.toFloat() / maxScale.toFloat()).coerceIn(0f, 1f) * chartH * animProgress
                        drawRoundRect(
                            color = prevColor.copy(alpha = if (isSelected) 0.72f else 0.40f),
                            topLeft = Offset(prevX, topPad + chartH - ph),
                            size = Size(prevBarW, ph.coerceAtLeast(prevBarW * 0.7f)),
                            cornerRadius = CornerRadius(prevBarW / 2f, prevBarW / 2f)
                        )
                    }

                    // Barra principal da semana atual
                    if (value > 0) {
                        val h = (value.toFloat() / maxScale.toFloat()).coerceIn(0f, 1f) * chartH * animProgress
                        val topY = topPad + chartH - h
                        val barColorTop = when {
                            hitGoal -> success
                            else -> Color(0xFF38BDF8)
                        }
                        val barColorBot = when {
                            hitGoal -> Color(0xFF10B981)
                            else -> primary
                        }
                        val alpha = if (isSelected) 1f else 0.62f

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(barColorTop.copy(alpha = alpha), barColorBot.copy(alpha = alpha)),
                                startY = topY,
                                endY = topPad + chartH
                            ),
                            topLeft = Offset(curX, topY),
                            size = Size(curBarW, h.coerceAtLeast(curBarW * 0.7f)),
                            cornerRadius = CornerRadius(curBarW / 2f, curBarW / 2f)
                        )

                        // Destaque sutil no topo da barra selecionada
                        if (isSelected) {
                            drawCircle(
                                color = Color.White,
                                radius = 3.2.dp.toPx(),
                                center = Offset(curX + curBarW / 2f, topY + (curBarW * 0.35f).coerceAtMost(h / 2f))
                            )
                        }
                    } else if (isSelected) {
                        drawRoundRect(
                            color = primary.copy(alpha = 0.25f),
                            topLeft = Offset(curX, topPad + chartH - 4.dp.toPx()),
                            size = Size(curBarW, 4.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }
                }

                // Linha tracejada da meta diária
                val goalY = topPad + chartH * (1f - goalFraction)
                drawLine(
                    color = primary.copy(alpha = 0.85f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.6.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
                )
            }

            // Pill discreta da meta alinhada com a linha tracejada
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val topPadDp = 14.dp
                val bottomPadDp = 4.dp
                val usableH = maxHeight - topPadDp - bottomPadDp
                val goalOffsetY = (topPadDp + usableH * (1f - goalFraction) - 18.dp).coerceAtLeast(0.dp)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(0.7.dp, primary.copy(alpha = 0.40f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(y = goalOffsetY)
                ) {
                    Text(
                        text = "Meta ${formatMinutesCompact(goal)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            // Alvos de toque invisíveis (48dp+) sobre cada coluna do gráfico
            Row(modifier = Modifier.fillMaxSize()) {
                labels.forEachIndexed { idx, info ->
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                contentDescription = "${info.full}: ${safeCur[idx]} minutos de foco"
                            }
                            .clickable(
                                interactionSource = interaction,
                                indication = null
                            ) {
                                if (selectedDay != idx) {
                                    haptics.tick()
                                    selectedDay = idx
                                }
                            }
                            .testTag("progress_focus_day_$idx")
                    )
                }
            }
        }

        // Rótulos dos dias clicáveis com indicador ativo
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEachIndexed { idx, info ->
                val isSelected = idx == selectedDay
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (selectedDay != idx) {
                                haptics.tick()
                                selectedDay = idx
                            }
                        }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = info.short,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else RunsTheme.colors.textTertiary,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(width = if (isSelected) 16.dp else 4.dp, height = 3.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSelected && selHitGoal -> success
                                    isSelected -> primary
                                    safeCur[idx] >= goal -> success.copy(alpha = 0.45f)
                                    else -> Color.Transparent
                                }
                            )
                    )
                }
            }
        }

        // Legenda enxuta e clara
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = primary, label = "Esta semana")
            LegendDot(color = success, label = "Meta batida")
            if (showComparison) {
                LegendDot(color = prevColor.copy(alpha = 0.7f), label = "Sem. anterior")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = RunsTheme.colors.textTertiary
        )
    }
}

/**
 * Gráfico semanal refinado para bloqueios DNS com rótulos reais dos dias e destaque no pico.
 */
@Composable
fun EnhancedBlocksBarChart(
    values: List<Int>,
    previousValues: List<Int>,
    modifier: Modifier = Modifier
) {
    val safeValues = if (values.size == 7) values else List(7) { 0 }
    val safePrev = if (previousValues.size == 7) previousValues else List(7) { 0 }
    val labels = remember { buildLast7DayLabels() }
    val maxVal = (maxOf(safeValues.maxOrNull() ?: 0, safePrev.maxOrNull() ?: 0)).coerceAtLeast(1)
    val peakIdx = remember(safeValues) {
        val m = safeValues.maxOrNull() ?: 0
        if (m > 0) safeValues.indexOfFirst { it == m } else -1
    }
    val success = RunsTheme.colors.success
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
        ) {
            val slotW = size.width / 7f
            val barW = slotW * 0.42f
            val corner = CornerRadius(barW / 2f, barW / 2f)

            safeValues.forEachIndexed { idx, v ->
                val x = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = corner
                )
                if (v > 0) {
                    val h = (v.toFloat() / maxVal.toFloat()) * size.height
                    val topY = size.height - h
                    val topCol = if (idx == peakIdx) Color(0xFF4ADE80) else success.copy(alpha = 0.85f)
                    val botCol = if (idx == peakIdx) success else Color(0xFF15803D).copy(alpha = 0.82f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(topCol, botCol),
                            startY = topY,
                            endY = size.height
                        ),
                        topLeft = Offset(x, topY),
                        size = Size(barW, h.coerceAtLeast(barW * 0.6f)),
                        cornerRadius = corner
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEachIndexed { idx, info ->
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = info.short,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (idx == peakIdx) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (idx == peakIdx) success else RunsTheme.colors.textTertiary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
