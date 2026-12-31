package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RunsTheme
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Arco semicircular semanal inspirado na estética iOS 27 ("A Mindful Week"):
 * exibe os dias da semana ao longo de uma curva translúcida com ponto luminoso no dia atual.
 */
@Composable
fun Ios27WeeklyRhythmArc(
    modifier: Modifier = Modifier,
    weeklyValues: List<Int> = List(7) { 0 },
    dailyGoal: Int = 60,
    onBlueHeader: Boolean = true
) {
    val labels = remember { listOf("SEG", "TER", "QUA", "QUI", "SEX", "SÁB", "DOM") }
    val todayIndex = remember {
        val cal = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        // Calendar: SUNDAY=1, MONDAY=2..SATURDAY=7 -> 0..6 (SEG..DOM)
        if (cal == Calendar.SUNDAY) 6 else (cal - Calendar.MONDAY).coerceIn(0, 6)
    }

    val strokeBaseColor = if (onBlueHeader) Color.White.copy(alpha = 0.28f) else RunsTheme.colors.borderStrong
    val activeColor = if (onBlueHeader) Color.White else MaterialTheme.colorScheme.primary
    val mutedText = if (onBlueHeader) Color.White.copy(alpha = 0.66f) else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val radius = w * 0.92f
                val centerX = w / 2f
                val centerY = h * 0.24f + radius

                val halfSpanRad = Math.toRadians(27.0)
                val startAngleDeg = -90f - 27f
                val sweepAngleDeg = 54f

                val arcTopLeft = Offset(centerX - radius, centerY - radius)
                val arcSize = Size(radius * 2f, radius * 2f)

                // Linha curva base
                drawArc(
                    color = strokeBaseColor,
                    startAngle = startAngleDeg,
                    sweepAngle = sweepAngleDeg,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                // Progresso até hoje ao longo do arco
                val progressSweep = if (todayIndex == 0) 1f else sweepAngleDeg * (todayIndex / 6f)
                drawArc(
                    color = activeColor.copy(alpha = 0.85f),
                    startAngle = startAngleDeg,
                    sweepAngle = progressSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )

                // Marcadores por dia da semana
                for (i in 0..6) {
                    val t = i / 6.0
                    val angleRad = -PI / 2.0 + (-halfSpanRad + 2.0 * halfSpanRad * t)
                    val x = centerX + (radius * cos(angleRad)).toFloat()
                    val y = centerY + (radius * sin(angleRad)).toFloat()

                    val isToday = i == todayIndex
                    val hitGoal = weeklyValues.getOrNull(i)?.let { it >= dailyGoal && dailyGoal > 0 } == true

                    if (isToday) {
                        // Halo translúcido
                        drawCircle(
                            color = activeColor.copy(alpha = 0.26f),
                            radius = 12.dp.toPx(),
                            center = Offset(x, y)
                        )
                        drawCircle(
                            color = activeColor,
                            radius = 6.dp.toPx(),
                            center = Offset(x, y)
                        )
                    } else if (hitGoal) {
                        drawCircle(
                            color = activeColor.copy(alpha = 0.90f),
                            radius = 3.5.dp.toPx(),
                            center = Offset(x, y)
                        )
                    } else {
                        drawLine(
                            color = strokeBaseColor,
                            start = Offset(x, y + 3.dp.toPx()),
                            end = Offset(x, y + 8.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Rótulos dos dias abaixo do arco
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEachIndexed { idx, label ->
                    val isToday = idx == todayIndex
                    val verticalDrop = when (idx) {
                        0, 6 -> 0.dp
                        1, 5 -> 6.dp
                        2, 4 -> 10.dp
                        else -> 12.dp
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium,
                            letterSpacing = 0.4.sp
                        ),
                        color = if (isToday) activeColor else mutedText,
                        modifier = Modifier.padding(bottom = verticalDrop)
                    )
                }
            }
        }
    }
}

/**
 * Barra de progresso iridescente inspirada nas referências "Today's Progress" (iOS 27),
 * com gradiente luminoso, marcador triangular discreto e limites numéricos nas pontas.
 */
@Composable
fun Ios27IridescentProgressBar(
    progress: Float,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    gradientColors: List<Color> = listOf(
        RunsTheme.colors.warning,
        RunsTheme.colors.skyAccent,
        RunsTheme.colors.coach
    )
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "ios27_iridescent_progress"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(
        alpha = if (RunsTheme.colors.isDark) 0.72f else 0.90f
    )
    val pointerColor = MaterialTheme.colorScheme.primary

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(trackColor)
        ) {
            if (animatedProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress.coerceAtLeast(0.05f))
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(gradientColors))
                )
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        // Triângulo indicador sutil na posição atual + limites
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
            ) {
                val x = (size.width * animatedProgress).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
                val path = Path().apply {
                    moveTo(x, 0f)
                    lineTo(x - 4.5.dp.toPx(), 6.dp.toPx())
                    lineTo(x + 4.5.dp.toPx(), 6.dp.toPx())
                    close()
                }
                drawPath(path, color = pointerColor)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = startLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = endLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Cartão translúcido de métrica sobre o cabeçalho azul (estilo "Protein / Carbs / Fat" da referência 2).
 */
@Composable
fun Ios27HeroGlassChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = Color.White.copy(alpha = 0.22f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.34f)),
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.84f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

/**
 * Cartão de vidro fosco iOS 27 (28dp squircle + borda especular sutil no topo).
 */
@Composable
fun Ios27GlassCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    cornerRadius: Dp = 28.dp,
    tintAccent: Color? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = RunsTheme.colors.isDark
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.05f))
        } else {
            listOf(Color.White.copy(alpha = 0.95f), RunsTheme.colors.border.copy(alpha = 0.7f))
        }
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (!isDark) {
                    Modifier.shadow(
                        elevation = 14.dp,
                        shape = shape,
                        ambientColor = Color(0xFF1A3A6E).copy(alpha = 0.055f),
                        spotColor = Color(0xFF1A3A6E).copy(alpha = 0.045f)
                    )
                } else Modifier
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(0.9.dp, borderBrush)
    ) {
        Box {
            if (tintAccent != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    tintAccent.copy(alpha = if (isDark) 0.18f else 0.16f),
                                    Color.Transparent
                                ),
                                center = Offset(0f, 0f),
                                radius = 520f
                            )
                        )
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * Tile KPI com estética "Your Analytics" (Ref 4):
 * ícone em mini-chip arredondado, título sutil e número protagonista em destaque.
 */
@Composable
fun Ios27FrostedMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    featuredWash: Boolean = false
) {
    Ios27GlassCard(
        modifier = modifier,
        cornerRadius = 24.dp,
        tintAccent = if (featuredWash) accent else null,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Fundo atmosférico com orbes luminosos suaves (estilo Refs 4, 9 e 14) para telas hero e Onboarding.
 */
@Composable
fun Ios27AmbientOrbBackdrop(
    modifier: Modifier = Modifier,
    primaryOrb: Color = MaterialTheme.colorScheme.primary,
    secondaryOrb: Color = RunsTheme.colors.coach,
    tertiaryOrb: Color = RunsTheme.colors.skyAccent
) {
    val isDark = RunsTheme.colors.isDark
    val bgColor = MaterialTheme.colorScheme.background
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        val alphaTop = if (isDark) 0.28f else 0.18f
        val alphaMid = if (isDark) 0.22f else 0.14f
        val alphaBottom = if (isDark) 0.16f else 0.12f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryOrb.copy(alpha = alphaTop), Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.12f),
                radius = size.width * 0.78f
            ),
            radius = size.width * 0.78f,
            center = Offset(size.width * 0.18f, size.height * 0.12f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondaryOrb.copy(alpha = alphaMid), Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.30f),
                radius = size.width * 0.70f
            ),
            radius = size.width * 0.70f,
            center = Offset(size.width * 0.88f, size.height * 0.30f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tertiaryOrb.copy(alpha = alphaBottom), Color.Transparent),
                center = Offset(size.width * 0.45f, size.height * 0.88f),
                radius = size.width * 0.65f
            ),
            radius = size.width * 0.65f,
            center = Offset(size.width * 0.45f, size.height * 0.88f)
        )
    }
}
