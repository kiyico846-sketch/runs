package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.theme.RunsTheme
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class NavCapsuleItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * Barra inferior flutuante em cápsula Liquid Glass + botão circular separado à direita
 * (Inspirado diretamente na navegação do iOS 26 / Apple Games).
 */
@Composable
fun LiquidGlassCapsuleBar(
    items: List<NavCapsuleItem>,
    currentRoute: String,
    onSelect: (String) -> Unit,
    actionIcon: ImageVector,
    actionContentDescription: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = RunsTheme.colors.isDark
    val haptics = rememberRunsHaptics()
    val capsuleColor = if (isDark) Color(0xE8161922) else Color(0xF0FFFFFF)
    val capsuleBorderBrush = Brush.verticalGradient(
        if (isDark) {
            listOf(Color(0x52FFFFFF), Color(0x16FFFFFF))
        } else {
            listOf(Color(0xFFFFFFFF), Color(0x200B0D12))
        }
    )
    val specularHighlight = Brush.verticalGradient(
        if (isDark) {
            listOf(Color.White.copy(alpha = 0.14f), Color.Transparent)
        } else {
            listOf(Color.White.copy(alpha = 0.65f), Color.Transparent)
        }
    )
    val activePillColor = if (isDark) Color(0x28FFFFFF) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val activeTint = MaterialTheme.colorScheme.primary
    val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant

    val actionInteraction = remember { MutableInteractionSource() }
    val actionScale = rememberPressScale(actionInteraction, pressedScale = 0.90f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(66.dp)
                .shadow(
                    elevation = if (isDark) 16.dp else 20.dp,
                    shape = RoundedCornerShape(33.dp),
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.58f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.48f else 0.10f)
                ),
            shape = RoundedCornerShape(33.dp),
            color = capsuleColor,
            border = BorderStroke(0.75.dp, capsuleBorderBrush)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Camada sutil de refração especular superior
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .background(specularHighlight)
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val selected = currentRoute == item.route
                        val itemInteraction = remember { MutableInteractionSource() }
                        val itemScale = rememberPressScale(itemInteraction, pressedScale = 0.91f)

                        val pillBg by animateColorAsState(
                            targetValue = if (selected) activePillColor else Color.Transparent,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                            label = "capsule_pill_${item.route}"
                        )
                        val iconTint by animateColorAsState(
                            targetValue = if (selected) activeTint else inactiveTint,
                            animationSpec = tween(180),
                            label = "capsule_tint_${item.route}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .minimumInteractiveComponentSize()
                                .scale(itemScale)
                                .clip(RoundedCornerShape(27.dp))
                                .background(pillBg)
                                .clickable(
                                    interactionSource = itemInteraction,
                                    indication = null,
                                    onClick = {
                                        if (!selected) haptics.tick()
                                        onSelect(item.route)
                                    }
                                )
                                .testTag("nav_${item.route}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = iconTint,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .runsSelectionPop(selected)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = iconTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Botão circular separado à direita (ação primária contextual)
        Surface(
            modifier = Modifier
                .size(62.dp)
                .scale(actionScale)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                )
                .clip(CircleShape)
                .clickable(
                    interactionSource = actionInteraction,
                    indication = null,
                    onClick = {
                        haptics.confirm()
                        onActionClick()
                    }
                )
                .testTag("capsule_primary_action"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.48f), Color.White.copy(alpha = 0.12f))
                )
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.24f), Color.Transparent)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = actionIcon,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = 0.7f)) + fadeIn(tween(150))) togetherWith
                            (scaleOut(targetScale = 0.6f, animationSpec = tween(100)) + fadeOut(tween(100)))
                    },
                    label = "capsule_action_icon"
                ) { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription = actionContentDescription,
                        tint = Color.White,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }
        }
    }
}

/**
 * Container estilo Apple Inset Grouped List (cantos contínuos de 24dp + hairline translúcido).
 */
@Composable
fun InsetGroupedSection(
    title: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 14.dp, bottom = 6.dp)
            )
        }
        val isDark = RunsTheme.colors.isDark
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!isDark) {
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = RoundedCornerShape(26.dp),
                            ambientColor = Color.Black.copy(alpha = 0.045f),
                            spotColor = Color.Black.copy(alpha = 0.03f)
                        )
                    } else Modifier
                ),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(if (isDark) 0.8.dp else 0.6.dp, RunsTheme.colors.border)
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = RunsTheme.colors.textTertiary,
                modifier = Modifier.padding(start = 14.dp, top = 6.dp, end = 14.dp)
            )
        }
    }
}

@Composable
fun InsetDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        thickness = 0.6.dp,
        color = RunsTheme.colors.divider
    )
}

/**
 * Faixa semanal de 7 dias inspirada no cabeçalho atmosférico Apple.
 */
@Composable
fun WeeklyDateStrip(
    onBlueHeader: Boolean,
    modifier: Modifier = Modifier
) {
    val dayNames = listOf("DOM", "SEG", "TER", "QUA", "QUI", "SEX", "SÁB")
    val cal = Calendar.getInstance()
    val todayDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val startCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -3) }
    val days = (0..6).map { offset ->
        val c = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
        Triple(
            dayNames[c.get(Calendar.DAY_OF_WEEK) - 1],
            c.get(Calendar.DAY_OF_MONTH),
            c.get(Calendar.DAY_OF_YEAR) == todayDayOfYear
        )
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        days.forEach { (label, num, isToday) ->
            val textColor = when {
                isToday && onBlueHeader -> MaterialTheme.colorScheme.primary
                isToday -> Color.White
                onBlueHeader -> Color.White.copy(alpha = 0.85f)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp),
                    color = if (onBlueHeader) Color.White.copy(alpha = 0.72f) else RunsTheme.colors.textTertiary
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isToday && onBlueHeader -> Color.White
                                isToday -> MaterialTheme.colorScheme.primary
                                else -> Color.Transparent
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = num.toString(),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = textColor
                    )
                }
            }
        }
    }
}

/**
 * Mostrador semicircular de Modo Foco com marcadores radiais (inspirado no gauge minimalista).
 */
@Composable
fun FocusArcGauge(
    progress: Float,
    timeText: String,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "focus_arc_progress"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = RunsTheme.colors.textTertiary
    val skyAccent = RunsTheme.colors.skyAccent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp)
                .padding(horizontal = 24.dp)
        ) {
            val strokeW = 16.dp.toPx()
            val diameter = minOf(size.width, size.height * 1.9f) - strokeW
            val topLeft = Offset((size.width - diameter) / 2f, size.height - diameter / 2f - 10.dp.toPx())
            val arcSize = Size(diameter, diameter)

            // Ticks radiais discretos
            val center = Offset(topLeft.x + diameter / 2f, topLeft.y + diameter / 2f)
            val tickInner = diameter / 2f - 20.dp.toPx()
            val tickOuter = diameter / 2f - 14.dp.toPx()
            for (i in 0..12) {
                val angle = Math.toRadians(180.0 + i * 15.0)
                drawLine(
                    color = if (i == 6) accentColor else tickColor.copy(alpha = 0.45f),
                    start = Offset(center.x + (tickInner * cos(angle)).toFloat(), center.y + (tickInner * sin(angle)).toFloat()),
                    end = Offset(center.x + (tickOuter * cos(angle)).toFloat(), center.y + (tickOuter * sin(angle)).toFloat()),
                    strokeWidth = if (i % 3 == 0) 2.5.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Arco base
            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            // Arco ativo
            drawArc(
                brush = Brush.horizontalGradient(listOf(accentColor, skyAccent)),
                startAngle = 180f,
                sweepAngle = 180f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier.padding(top = 42.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 40.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Carrossel em cartões de vidro para selecionar/testar as 11 formas e emoções do Runs
 * (Inspirado no seletor de cartões em camadas e no card @ScalpX).
 */
@Composable
fun MascotGlassCardCarousel(
    selectedEmotion: MascotEmotion,
    showArmsAndLegs: Boolean,
    onSelectEmotion: (MascotEmotion) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberRunsHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MascotEmotion.entries.forEach { emotion ->
            val selected = emotion == selectedEmotion
            val interactionSource = remember { MutableInteractionSource() }
            val scale = rememberPressScale(interactionSource, pressedScale = 0.93f)
            Surface(
                modifier = Modifier
                    .width(106.dp)
                    .scale(scale)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            haptics.tick()
                            onSelectEmotion(emotion)
                        }
                    )
                    .testTag("mascot_card_${emotion.name.lowercase()}"),
                shape = RoundedCornerShape(22.dp),
                color = if (selected) emotion.ringColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 0.8.dp,
                    color = if (selected) emotion.ringColor else RunsTheme.colors.border
                )
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RunsMascot(
                        emotion = emotion,
                        size = 64.dp,
                        showArmsAndLegs = showArmsAndLegs
                    )
                    Text(
                        text = emotion.labelPt,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = emotion.shapeLabelPt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Resumo transparente de privacidade no padrão App Store (Guideline 5.1).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySummarySheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Privacidade & Transparência",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "O Runs foi desenhado seguindo princípios rígidos de controle do usuário, privacidade local e zero monitoramento oculto.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            PrivacyBullet(
                icon = Icons.Outlined.Lock,
                title = "Dados 100% locais (Offline-first)",
                body = "Suas metas, hábitos, regras de bloqueio e histórico ficam salvos exclusivamente no banco Room do seu aparelho."
            )
            PrivacyBullet(
                icon = Icons.Outlined.Shield,
                title = "Transparência da VPN DNS",
                body = "A VPN local não envia seu histórico de navegação para servidores externos. Apenas domínios permitidos são resolvidos via DNS padrão."
            )
            PrivacyBullet(
                icon = Icons.Outlined.VisibilityOff,
                title = "Coach MCP opcional e revogável",
                body = "Nenhuma informação sai do aparelho sem você configurar um servidor MCP. Alterações sensíveis sempre exigem confirmação manual."
            )

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Entendi")
            }
        }
    }
}

@Composable
private fun PrivacyBullet(icon: ImageVector, title: String, body: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
