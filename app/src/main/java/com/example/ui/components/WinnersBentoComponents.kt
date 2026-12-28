package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RunsTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Fundo atmosférico estilo Gradient Wave para cabeçalhos do Winners.
 */
@Composable
fun WinnersGradientWaveBackground(
    modifier: Modifier = Modifier,
    primaryWaveColor: Color = RunsTheme.colors.skyAccent,
    secondaryWaveColor: Color = RunsTheme.colors.coach
) {
    val transition = rememberInfiniteTransition(label = "gradient_wave_phase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        fun drawWave(
            baseY: Float,
            amp: Float,
            freq: Float,
            shift: Float,
            brush: Brush
        ) {
            val path = Path().apply {
                moveTo(0f, h)
                lineTo(0f, baseY)
                val steps = 28
                for (i in 0..steps) {
                    val x = (i.toFloat() / steps) * w
                    val y = baseY + sin((x / w) * freq * 2f * PI.toFloat() + shift) * amp
                    lineTo(x, y)
                }
                lineTo(w, h)
                close()
            }
            drawPath(path = path, brush = brush)
        }

        drawWave(
            baseY = h * 0.42f,
            amp = h * 0.085f,
            freq = 1.25f,
            shift = phase,
            brush = Brush.verticalGradient(
                colors = listOf(
                    primaryWaveColor.copy(alpha = 0.22f),
                    Color.Transparent
                )
            )
        )
        drawWave(
            baseY = h * 0.62f,
            amp = h * 0.07f,
            freq = 1.65f,
            shift = -phase * 0.85f + 1.2f,
            brush = Brush.verticalGradient(
                colors = listOf(
                    secondaryWaveColor.copy(alpha = 0.18f),
                    Color.Transparent
                )
            )
        )
    }
}

/**
 * Tile base estilo Bento (`26.dp`, borda especular fina e cabeçalho compacto).
 */
@Composable
fun WinnersBentoTile(
    modifier: Modifier = Modifier,
    title: String? = null,
    action: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = RunsTheme.colors.border,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    RunsCard(
        modifier = modifier,
        containerColor = containerColor,
        borderColor = borderColor,
        contentPadding = contentPadding
    ) {
        if (title != null || action != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (action != null) {
                    action()
                }
            }
        }
        content()
    }
}

/**
 * Seletor em pílulas compacto com alvo tátil mínimo de 48.dp em cada opção.
 */
@Composable
fun <T> WinnersPillSelector(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberRunsHaptics()
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(0.75.dp, RunsTheme.colors.border),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent)
                        .clickable(role = Role.RadioButton) {
                            haptics.tick()
                            onSelect(value)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Cartão empilhável para o leque interativo de escudos/modos no estilo Web3Bento.
 */
data class BentoShieldCardItem(
    val id: String,
    val title: String,
    val badge: String,
    val subtitle: String,
    val isActive: Boolean,
    val accentStart: Color,
    val accentEnd: Color,
    val inkColor: Color,
    val icon: ImageVector,
    val onAction: () -> Unit
)

/**
 * Pilha interativa de cartões holográficos de proteção do Winners (tocar num cartão de trás traz para a frente).
 */
@Composable
fun WinnersProtectionCardsStack(
    cards: List<BentoShieldCardItem>,
    modifier: Modifier = Modifier
) {
    if (cards.isEmpty()) return
    val haptics = rememberRunsHaptics()
    var order by remember(cards.map { it.id }) { mutableStateOf(cards.map { it.id }) }
    val frontCard = cards.firstOrNull { it.id == order.lastOrNull() } ?: cards.last()

    val shimmerTransition = rememberInfiniteTransition(label = "card_holo_shimmer")
    val glarePos by shimmerTransition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glare_pos"
    )

    WinnersBentoTile(
        title = "Escudos (${cards.count { it.isActive }}/${cards.size})",
        action = {
            StatusPill(
                label = if (frontCard.isActive) "Ativo" else "Em espera",
                dotColor = if (frontCard.isActive) RunsTheme.colors.success else RunsTheme.colors.warning
            )
        },
        modifier = modifier,
        contentPadding = PaddingValues(0.dp)
    ) {
        val peekDp = 42.dp
        val depth = (order.size - 1).coerceAtLeast(0)
        val stackHeight = 148.dp + (peekDp * depth)

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(stackHeight)
                    .padding(horizontal = 16.dp)
            ) {
                order.forEachIndexed { pos, id ->
                    val item = cards.firstOrNull { it.id == id } ?: return@forEachIndexed
                    val fromFront = order.size - 1 - pos
                    val isFront = fromFront == 0
                    val targetTop by animateFloatAsState(
                        targetValue = (depth - fromFront) * 42f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                        label = "card_top_$id"
                    )
                    val targetScale by animateFloatAsState(
                        targetValue = 1f - fromFront * 0.05f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow),
                        label = "card_scale_$id"
                    )

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        shadowElevation = if (isFront) 10.dp else 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp)
                            .offset(y = targetTop.dp)
                            .zIndex((pos + 1).toFloat())
                            .graphicsLayer {
                                scaleX = targetScale
                                scaleY = targetScale
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                haptics.tap()
                                if (isFront) {
                                    item.onAction()
                                } else {
                                    order = order.filter { it != id } + id
                                }
                            }
                            .testTag("bento_shield_card_${item.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(item.accentStart, item.accentEnd)
                                    )
                                )
                        ) {
                            // Película holográfica sutil
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val startX = size.width * glarePos
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.22f),
                                            Color.Transparent
                                        ),
                                        start = Offset(startX - size.width * 0.35f, 0f),
                                        end = Offset(startX + size.width * 0.35f, size.height)
                                    )
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = item.inkColor.copy(alpha = 0.14f),
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = item.icon,
                                                    contentDescription = null,
                                                    tint = item.inkColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = item.inkColor,
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = item.badge,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = item.inkColor.copy(alpha = 0.85f)
                                    )
                                }

                                Text(
                                    text = if (isFront) item.subtitle else "Toca para trazer para a frente",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = item.inkColor.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Painel inferior fosco estilo Web3Bento
            Surface(
                color = RunsTheme.colors.glassSurface,
                border = BorderStroke(0.6.dp, RunsTheme.colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        haptics.confirm()
                        frontCard.onAction()
                    }
                    .testTag("bento_shield_stack_action")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        AnimatedContent(
                            targetState = frontCard.title,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "front_card_title"
                        ) { title ->
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = frontCard.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (frontCard.isActive) "Configurar ›" else "Ativar ›",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/**
 * Velocímetro semicircular estilo Web3Bento GasTile adaptado para Índice de Disciplina do Winners.
 */
@Composable
fun WinnersDisciplineGaugeTile(
    focusScore: Int,
    shieldsScore: Int,
    consistencyScore: Int,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf("GERAL") }
    val rawScore = when (mode) {
        "FOCO" -> focusScore
        "ESCUDOS" -> shieldsScore
        else -> ((focusScore + shieldsScore + consistencyScore) / 3f).roundToInt()
    }.coerceIn(0, 100)

    val animatedFraction by animateFloatAsState(
        targetValue = rawScore / 100f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "discipline_gauge_fraction"
    )
    val accent = when {
        rawScore >= 75 -> RunsTheme.colors.success
        rawScore >= 40 -> MaterialTheme.colorScheme.primary
        else -> RunsTheme.colors.warning
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val needleColor = MaterialTheme.colorScheme.onSurface

    WinnersBentoTile(
        title = "Índice de disciplina",
        action = {
            WinnersPillSelector(
                options = listOf("GERAL" to "Geral", "FOCO" to "Foco", "ESCUDOS" to "Escudos"),
                selected = mode,
                onSelect = { mode = it }
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .semantics { contentDescription = "Índice de disciplina: $rawScore por cento" },
                contentAlignment = Alignment.BottomCenter
            ) {
                Canvas(modifier = Modifier.size(width = 180.dp, height = 96.dp)) {
                    val strokeW = 11.dp.toPx()
                    val r = (minOf(size.width * 0.44f, size.height - strokeW)).coerceAtLeast(24f)
                    val cx = size.width / 2f
                    val cy = size.height - 8.dp.toPx()
                    val arcTopLeft = Offset(cx - r, cy - r)
                    val arcSize = Size(r * 2f, r * 2f)

                    drawArc(
                        color = trackColor,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accent,
                        startAngle = 180f,
                        sweepAngle = 180f * animatedFraction.coerceAtLeast(0.02f),
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )

                    // Agulha animada
                    val thetaRad = ((-180f + 180f * animatedFraction) * (PI / 180.0))
                    val needleLen = r * 0.74f
                    val nx = cx + (needleLen * cos(thetaRad)).toFloat()
                    val ny = cy + (needleLen * sin(thetaRad)).toFloat()
                    drawLine(
                        color = needleColor,
                        start = Offset(cx, cy),
                        end = Offset(nx, ny),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = needleColor,
                        radius = 5.5.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "$rawScore",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Text(
                text = when (mode) {
                    "FOCO" -> "Progresso da meta diária de foco"
                    "ESCUDOS" -> "Cobertura das proteções ativas"
                    else -> if (rawScore >= 75) "Ritmo forte hoje" else "Espaço para subir hoje"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Tile sólido de destaque estilo Web3Bento StakingTile para Sequência & Consistência.
 */
@Composable
fun WinnersStreakHighlightTile(
    streakDays: Int,
    focusMinutesToday: Int,
    dailyGoalMinutes: Int,
    weeklyFocusMinutes: List<Int>,
    isFocusActive: Boolean,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberRunsHaptics()
    val cardBg = if (RunsTheme.colors.isDark) Color(0xFF9DF26E) else Color(0xFF28C76F)
    val ink = Color(0xFF0A2414)
    val safeWeek = if (weeklyFocusMinutes.size == 7) weeklyFocusMinutes else List(7) { 0 }
    val maxDay = (safeWeek.maxOrNull() ?: 1).coerceAtLeast(dailyGoalMinutes.coerceAtLeast(15))
    val goalPct = ((focusMinutesToday.toFloat() / dailyGoalMinutes.coerceAtLeast(15)) * 100f)
        .roundToInt()
        .coerceIn(0, 100)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cardBg,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Consistência",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = ink.copy(alpha = 0.78f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ink.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(ink)
                        )
                        Text(
                            text = if (isFocusActive) "Em foco" else "Ativo",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ink
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "$streakDays",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 44.sp,
                        lineHeight = 46.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = ink
                )
                Text(
                    text = if (streakDays == 1) "dia seguido" else "dias seguidos",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = ink.copy(alpha = 0.78f),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Progresso da meta diária dentro do cartão vibrante
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ink.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Meta de hoje",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ink.copy(alpha = 0.75f)
                        )
                        Text(
                            text = "${focusMinutesToday}/${dailyGoalMinutes}m ($goalPct%)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = ink
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(ink.copy(alpha = 0.15f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((goalPct / 100f).coerceAtLeast(if (focusMinutesToday > 0) 0.04f else 0f))
                                .clip(RoundedCornerShape(999.dp))
                                .background(ink)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Micro-barras dos últimos 7 dias (epochs)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                safeWeek.forEachIndexed { idx, mins ->
                    val frac = (mins.toFloat() / maxDay.toFloat()).coerceIn(0.14f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(frac)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ink.copy(alpha = 0.18f + (idx / 7f) * 0.52f))
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    haptics.confirm()
                    onPrimaryAction()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ink,
                    contentColor = cardBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("bento_streak_cta_button")
            ) {
                Text(
                    text = if (isFocusActive) "Ver sessão em curso" else "Iniciar foco agora",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

/**
 * Gráfico suave de curvas Bezier duplas (Esta semana vs Semana anterior) estilo Web3Bento ChartTile.
 */
@Composable
fun WinnersSmoothTrendChart(
    currentFocus: List<Int>,
    previousFocus: List<Int>,
    currentBlocks: List<Int>,
    previousBlocks: List<Int>,
    modifier: Modifier = Modifier
) {
    var metric by remember { mutableStateOf("FOCO") }
    val cur = if (metric == "FOCO") currentFocus else currentBlocks
    val prev = if (metric == "FOCO") previousFocus else previousBlocks
    val safeCur = if (cur.size == 7) cur else List(7) { 0 }
    val safePrev = if (prev.size == 7) prev else List(7) { 0 }
    val labels = remember { buildLast7DayLabels() }
    var inspectedIndex by remember { mutableStateOf<Int?>(null) }

    val activeIdx = inspectedIndex ?: 6
    val primaryColor = if (metric == "FOCO") MaterialTheme.colorScheme.primary else RunsTheme.colors.success
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = RunsTheme.colors.borderStrong.copy(alpha = 0.45f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    val curTotal = safeCur.sum()
    val prevTotal = safePrev.sum()
    val unitSuffix = if (metric == "FOCO") "m" else " bloq."

    WinnersBentoTile(
        title = "Curva de tendência (7 dias)",
        action = {
            WinnersPillSelector(
                options = listOf("FOCO" to "Foco", "BLOQ" to "Bloqueios"),
                selected = metric,
                onSelect = {
                    metric = it
                    inspectedIndex = null
                }
            )
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 14.dp, height = 3.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(primaryColor)
                    )
                    Text(
                        text = "${labels[activeIdx].full} · Atual",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (metric == "FOCO") formatMinutesCompact(safeCur[activeIdx]) else "${safeCur[activeIdx]}$unitSuffix",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Sem. anterior (${labels[activeIdx].short})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (metric == "FOCO") formatMinutesCompact(safePrev[activeIdx]) else "${safePrev[activeIdx]}$unitSuffix",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .pointerInput(safeCur, safePrev) {
                    detectTapGestures { offset ->
                        val stepW = (size.width / 6f).coerceAtLeast(1f)
                        inspectedIndex = (offset.x / stepW).roundToInt().coerceIn(0, 6)
                    }
                }
                .pointerInput(safeCur, safePrev) {
                    detectDragGestures(
                        onDrag = { change, _ ->
                            val stepW = (size.width / 6f).coerceAtLeast(1f)
                            inspectedIndex = (change.position.x / stepW).roundToInt().coerceIn(0, 6)
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val maxVal = maxOf(safeCur.maxOrNull() ?: 0, safePrev.maxOrNull() ?: 0, 1).toFloat()
                val padTop = 10.dp.toPx()
                val padBottom = 10.dp.toPx()
                val usableH = (h - padTop - padBottom).coerceAtLeast(10f)

                listOf(0.25f, 0.5f, 0.75f).forEach { f ->
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, h * f),
                        end = Offset(w, h * f),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f))
                    )
                }

                fun pointsFor(vals: List<Int>): List<Offset> = vals.mapIndexed { i, v ->
                    val x = (i / 6f) * w
                    val y = padTop + usableH * (1f - (v / maxVal).coerceIn(0f, 1f))
                    Offset(x, y)
                }

                fun buildSmoothPath(pts: List<Offset>): Path = Path().apply {
                    pts.forEachIndexed { i, pt ->
                        if (i == 0) {
                            moveTo(pt.x, pt.y)
                        } else {
                            val prevPt = pts[i - 1]
                            val midX = (prevPt.x + pt.x) / 2f
                            cubicTo(midX, prevPt.y, midX, pt.y, pt.x, pt.y)
                        }
                    }
                }

                val curPts = pointsFor(safeCur)
                val prevPts = pointsFor(safePrev)
                val curPath = buildSmoothPath(curPts)
                val prevPath = buildSmoothPath(prevPts)

                // Preenchimento gradiente sob a curva principal
                val fillPath = Path().apply {
                    addPath(curPath)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(primaryColor.copy(alpha = 0.28f), Color.Transparent)
                    )
                )

                // Curva semana anterior tracejada
                drawPath(
                    path = prevPath,
                    color = mutedColor.copy(alpha = 0.55f),
                    style = Stroke(
                        width = 1.7.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                        cap = StrokeCap.Round
                    )
                )

                // Curva semana atual
                drawPath(
                    path = curPath,
                    color = primaryColor,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )

                // Marcador ativo
                val marker = curPts[activeIdx]
                drawLine(
                    color = gridColor,
                    start = Offset(marker.x, 0f),
                    end = Offset(marker.x, h),
                    strokeWidth = 1.dp.toPx()
                )
                drawCircle(
                    color = surfaceColor,
                    radius = 6.dp.toPx(),
                    center = marker
                )
                drawCircle(
                    color = primaryColor,
                    radius = 4.dp.toPx(),
                    center = marker
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labels.forEachIndexed { idx, day ->
                Text(
                    text = day.short,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = if (idx == activeIdx) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (idx == activeIdx) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        val delta = curTotal - prevTotal
        Text(
            text = when {
                prevTotal == 0 -> "Total 7d: ${if (metric == "FOCO") formatMinutesCompact(curTotal) else "$curTotal bloq."}"
                delta >= 0 -> "Total 7d: ${if (metric == "FOCO") formatMinutesCompact(curTotal) else "$curTotal bloq."} (+${if (metric == "FOCO") formatMinutesCompact(delta) else delta} vs sem. ant.)"
                else -> "Total 7d: ${if (metric == "FOCO") formatMinutesCompact(curTotal) else "$curTotal bloq."} (-${if (metric == "FOCO") formatMinutesCompact(abs(delta)) else abs(delta)} vs sem. ant.)"
            },
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

data class BentoSegmentSlice(
    val label: String,
    val value: Int,
    val valueLabel: String
)

/**
 * Barra de distribuição segmentada estilo Web3Bento AllocationTile.
 */
@Composable
fun WinnersSegmentedAllocationTile(
    title: String,
    totalLabel: String,
    slices: List<BentoSegmentSlice>,
    modifier: Modifier = Modifier
) {
    if (slices.isEmpty()) return
    val total = slices.sumOf { it.value }.coerceAtLeast(1)
    var selectedIdx by remember { mutableStateOf<Int?>(null) }
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        RunsTheme.colors.coach,
        RunsTheme.colors.success,
        RunsTheme.colors.warning,
        MaterialTheme.colorScheme.onSurfaceVariant
    )

    WinnersBentoTile(
        title = title,
        action = {
            Text(
                text = totalLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            slices.forEachIndexed { idx, slice ->
                val weight = (slice.value.toFloat() / total.toFloat()).coerceAtLeast(0.06f)
                val isDimmed = selectedIdx != null && selectedIdx != idx
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette[idx % palette.size].copy(alpha = if (isDimmed) 0.3f else 1f))
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            slices.forEachIndexed { idx, slice ->
                val pct = ((slice.value.toFloat() / total.toFloat()) * 100f).roundToInt()
                val color = palette[idx % palette.size]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedIdx = if (selectedIdx == idx) null else idx }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Text(
                            text = slice.label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (selectedIdx == idx) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${slice.valueLabel} · $pct%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
