package com.example.mascot

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Mascote Runs Metamórfico (Inspirado em Grok Bot, símbolos geométricos e "It's not a blocker"):
 * Muda de forma geométrica e estilo de olhos conforme a emoção, com transição física spring.
 */
@Composable
fun RunsMascot(
    emotion: MascotEmotion,
    modifier: Modifier = Modifier,
    size: Dp = 176.dp,
    showArmsAndLegs: Boolean = false,
    onTap: (() -> Unit)? = null
) {
    val clickableModifier = if (onTap != null) {
        modifier
            .size(size)
            .testTag("runs_mascot_canvas")
            .semantics {
                contentDescription = "Mascote Runs, estado ${emotion.labelPt}, forma ${emotion.shapeLabelPt}. Toque para interagir."
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap
            )
    } else {
        modifier
            .size(size)
            .semantics {
                contentDescription = "Mascote Runs, estado ${emotion.labelPt}, forma ${emotion.shapeLabelPt}"
            }
    }

    Box(modifier = clickableModifier, contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = emotion,
            transitionSpec = {
                (scaleIn(
                    initialScale = 0.72f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(tween(180))) togetherWith
                    (scaleOut(targetScale = 0.78f, animationSpec = tween(140)) + fadeOut(tween(120)))
            },
            label = "runs_morph_transition"
        ) { targetEmotion ->
            RunsMascotFrame(
                emotion = targetEmotion,
                showArmsAndLegs = showArmsAndLegs,
                modifier = Modifier.size(size)
            )
        }
    }
}

@Composable
private fun RunsMascotFrame(
    emotion: MascotEmotion,
    showArmsAndLegs: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "runs_idle_${emotion.name}")

    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (emotion) {
                    MascotEmotion.DORMINDO -> 3200
                    MascotEmotion.EMPOLGADO, MascotEmotion.CELEBRANDO -> 880
                    MascotEmotion.FALANDO -> 720
                    MascotEmotion.ALERTA -> 500
                    else -> 2400
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )

    val ringPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring"
    )

    var blinkScale by remember(emotion) { mutableFloatStateOf(1f) }
    LaunchedEffect(emotion) {
        if (emotion == MascotEmotion.DORMINDO) {
            blinkScale = 1f
            return@LaunchedEffect
        }
        while (true) {
            blinkScale = 1f
            delay((2800..4400).random().toLong())
            blinkScale = 0.14f
            delay(130L)
            blinkScale = 1f
        }
    }

    val animatedBlink by animateFloatAsState(
        targetValue = blinkScale,
        animationSpec = tween(durationMillis = 90),
        label = "blink"
    )

    val bodyColor by animateColorAsState(
        targetValue = emotion.bodyColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "body_color"
    )
    val ringColor by animateColorAsState(
        targetValue = emotion.ringColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ring_color"
    )

    Canvas(modifier = modifier) {
        val minDim = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minDim * 0.34f

        val bounceY = when (emotion) {
            MascotEmotion.CELEBRANDO -> -radius * 0.15f * breathPhase
            MascotEmotion.EMPOLGADO -> -radius * 0.20f * breathPhase
            MascotEmotion.TRISTE -> radius * 0.08f
            MascotEmotion.DORMINDO -> radius * 0.04f * breathPhase
            else -> -radius * 0.055f * breathPhase
        }
        val bodyCenter = Offset(center.x, center.y + bounceY - minDim * 0.015f)
        val tilt = when (emotion) {
            MascotEmotion.CURIOSO -> -7f + sin(wavePhase) * 2.5f
            MascotEmotion.SUSPEITO -> 5f
            MascotEmotion.FALANDO -> sin(wavePhase * 1.5f) * 3.2f
            MascotEmotion.OUVINDO -> 3.5f + sin(wavePhase * 0.7f) * 1.5f
            MascotEmotion.EMPOLGADO -> sin(wavePhase * 2f) * 5f
            MascotEmotion.CELEBRANDO -> (breathPhase - 0.5f) * 7f
            MascotEmotion.ALERTA -> sin(wavePhase * 4f) * 4f
            MascotEmotion.TRISTE -> -4f
            else -> 0f
        }

        // Glow atmosférico sutil atrás da forma
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ringColor.copy(alpha = if (emotion == MascotEmotion.DORMINDO) 0.18f else 0.28f),
                    Color.Transparent
                ),
                center = bodyCenter,
                radius = radius * 1.95f
            ),
            radius = radius * 1.95f,
            center = bodyCenter
        )

        // Ondas expansivas suaves em OUVINDO (sonar duplo defasado) e ALERTA
        if (emotion == MascotEmotion.OUVINDO) {
            val expand1 = radius * (1.10f + ringPulse * 0.44f)
            val expand2 = radius * (1.10f + ((ringPulse + 0.5f) % 1f) * 0.44f)
            val alpha2 = (1f - ((ringPulse + 0.5f) % 1f)) * 0.42f
            drawCircle(
                color = ringColor.copy(alpha = (1f - ringPulse) * 0.46f),
                radius = expand1,
                center = bodyCenter,
                style = Stroke(width = minDim * 0.013f)
            )
            drawCircle(
                color = ringColor.copy(alpha = alpha2),
                radius = expand2,
                center = bodyCenter,
                style = Stroke(width = minDim * 0.010f)
            )
        } else if (emotion == MascotEmotion.ALERTA) {
            val expand = radius * (1.12f + ringPulse * 0.42f)
            drawCircle(
                color = ringColor.copy(alpha = (1f - ringPulse) * 0.48f),
                radius = expand,
                center = bodyCenter,
                style = Stroke(width = minDim * 0.013f)
            )
        }

        // Sombra suave de contato
        val shadowScale = (1f - (if (bounceY < 0) -bounceY / (radius * 0.7f) else 0f)).coerceIn(0.45f, 1f)
        drawOval(
            color = Color.Black.copy(alpha = 0.22f * shadowScale),
            topLeft = Offset(center.x - radius * 0.58f * shadowScale, center.y + radius * 1.16f),
            size = Size(radius * 1.16f * shadowScale, radius * 0.16f * shadowScale)
        )

        // Braços e pernas minimalistas opcionais
        if (showArmsAndLegs) {
            drawMinimalLimbs(bodyCenter, radius, emotion, wavePhase, breathPhase, bodyColor, ringColor)
        }

        rotate(degrees = tilt, pivot = bodyCenter) {
            val bodyPath = buildShapePath(emotion.shape, bodyCenter, radius, emotion)

            // Corpo principal com aura interna luminosa e acabamento Liquid Glass (referências Apple + mascotes glowing)
            val isDarkBody = emotion.bodyColor == Color(0xFF050608) || emotion == MascotEmotion.DORMINDO
            drawPath(path = bodyPath, color = bodyColor)

            clipPath(path = bodyPath) {
                // Brilho suave de profundidade interna vindo do topo
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ringColor.copy(alpha = if (isDarkBody) 0.34f else 0.24f),
                            Color.Transparent,
                            Color.Black.copy(alpha = if (isDarkBody) 0.24f else 0.16f)
                        ),
                        startY = bodyCenter.y - radius * 1.15f,
                        endY = bodyCenter.y + radius * 1.15f
                    ),
                    topLeft = Offset(bodyCenter.x - radius * 1.4f, bodyCenter.y - radius * 1.4f),
                    size = Size(radius * 2.8f, radius * 2.8f)
                )

                // Inner rim glow largo e suave que dá sensação volumétrica (estilo The Anchor / Stargazer / Storyweaver)
                drawPath(
                    path = bodyPath,
                    color = ringColor.copy(alpha = if (isDarkBody) 0.56f else 0.42f),
                    style = Stroke(width = minDim * 0.088f, join = StrokeJoin.Round)
                )
                drawPath(
                    path = bodyPath,
                    color = Color.White.copy(alpha = if (isDarkBody) 0.22f else 0.28f),
                    style = Stroke(width = minDim * 0.032f, join = StrokeJoin.Round)
                )

                // Reflexo especular curvo estilo cúpula de vidro Apple no topo
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDarkBody) 0.26f else 0.34f),
                            Color.Transparent
                        ),
                        startY = bodyCenter.y - radius * 0.96f,
                        endY = bodyCenter.y - radius * 0.26f
                    ),
                    topLeft = Offset(bodyCenter.x - radius * 0.62f, bodyCenter.y - radius * 0.94f),
                    size = Size(radius * 1.24f, radius * 0.58f)
                )
            }

            // Contorno especular fino nítido (legibilidade máxima no Claro e no OLED)
            drawPath(
                path = bodyPath,
                color = if (isDarkBody) {
                    ringColor.copy(alpha = 0.86f)
                } else {
                    Color.White.copy(alpha = 0.42f)
                },
                style = Stroke(width = minDim * 0.015f, join = StrokeJoin.Round)
            )

            // Olhos simbólicos expressivos (Grok Bot + OpenAI geométricos)
            drawSymbolicEyes(
                bodyCenter = bodyCenter,
                radius = radius,
                emotion = emotion,
                blinkScale = animatedBlink,
                wavePhase = wavePhase,
                breathPhase = breathPhase
            )
        }

        // Partículas e detalhes de emoção
        drawMoodParticles(bodyCenter, radius, emotion, wavePhase, ringPulse, ringColor)
    }
}

fun buildShapePath(
    shape: MascotShape,
    center: Offset,
    radius: Float,
    emotion: MascotEmotion? = null
): Path {
    val path = Path()
    when (shape) {
        MascotShape.CIRCLE -> {
            path.addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
        }
        MascotShape.SQUIRCLE -> {
            val w = if (emotion == MascotEmotion.FALANDO) radius * 2.08f else radius * 1.88f
            val h = if (emotion == MascotEmotion.FALANDO) radius * 1.72f else radius * 1.88f
            val corner = radius * 0.62f
            path.addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = center.x - w / 2f,
                    top = center.y - h / 2f,
                    right = center.x + w / 2f,
                    bottom = center.y + h / 2f,
                    cornerRadius = CornerRadius(corner, corner)
                )
            )
        }
        MascotShape.CLOUD -> {
            // Nuvem / flor macia inspirada no Grok Bot verde e no mascote "It's not a blocker"
            val lobes = 8
            val steps = 120
            for (i in 0..steps) {
                val theta = (i.toDouble() / steps.toDouble()) * 2.0 * PI
                val rMod = radius * (0.94 + 0.14 * cos(lobes * theta))
                val x = center.x + (rMod * cos(theta)).toFloat()
                val y = center.y + (rMod * sin(theta)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        MascotShape.HEXAGON -> {
            buildRoundedPolygon(path, center, radius * 1.04f, sides = 6, cornerSmooth = 0.24f, startAngleDeg = -90f)
        }
        MascotShape.TRIANGLE -> {
            buildRoundedPolygon(path, Offset(center.x, center.y + radius * 0.08f), radius * 1.12f, sides = 3, cornerSmooth = 0.32f, startAngleDeg = -90f)
        }
        MascotShape.BURST -> {
            val lobes = 10
            val steps = 140
            for (i in 0..steps) {
                val theta = (i.toDouble() / steps.toDouble()) * 2.0 * PI
                val rMod = radius * (0.92 + 0.18 * sin(lobes * theta))
                val x = center.x + (rMod * cos(theta)).toFloat()
                val y = center.y + (rMod * sin(theta)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        MascotShape.DROPLET -> {
            val w = radius * 2.02f
            val h = radius * 1.78f
            val rect = androidx.compose.ui.geometry.RoundRect(
                left = center.x - w / 2f,
                top = center.y - h / 2f,
                right = center.x + w / 2f,
                bottom = center.y + h / 2f,
                topLeftCornerRadius = CornerRadius(radius * 0.85f, radius * 0.85f),
                topRightCornerRadius = CornerRadius(radius * 0.85f, radius * 0.85f),
                bottomLeftCornerRadius = CornerRadius(radius * 1.05f, radius * 1.05f),
                bottomRightCornerRadius = CornerRadius(radius * 1.05f, radius * 1.05f)
            )
            path.addRoundRect(rect)
        }
    }
    return path
}

private fun buildRoundedPolygon(
    path: Path,
    center: Offset,
    radius: Float,
    sides: Int,
    cornerSmooth: Float,
    startAngleDeg: Float
) {
    val verts = List(sides) { i ->
        val angle = Math.toRadians((startAngleDeg + i * (360f / sides)).toDouble())
        Offset(center.x + (radius * cos(angle)).toFloat(), center.y + (radius * sin(angle)).toFloat())
    }
    for (i in 0 until sides) {
        val prev = verts[(i - 1 + sides) % sides]
        val curr = verts[i]
        val next = verts[(i + 1) % sides]
        val p1 = Offset(curr.x + (prev.x - curr.x) * cornerSmooth, curr.y + (prev.y - curr.y) * cornerSmooth)
        val p2 = Offset(curr.x + (next.x - curr.x) * cornerSmooth, curr.y + (next.y - curr.y) * cornerSmooth)
        if (i == 0) path.moveTo(p1.x, p1.y) else path.lineTo(p1.x, p1.y)
        path.quadraticTo(curr.x, curr.y, p2.x, p2.y)
    }
    path.close()
}

private fun DrawScope.drawMinimalLimbs(
    bodyCenter: Offset,
    radius: Float,
    emotion: MascotEmotion,
    wavePhase: Float,
    breathPhase: Float,
    bodyColor: Color,
    ringColor: Color
) {
    val strokeW = radius * 0.135f
    val outlineW = strokeW + radius * 0.05f
    val leftStart = Offset(bodyCenter.x - radius * 0.80f, bodyCenter.y + radius * 0.12f)
    val rightStart = Offset(bodyCenter.x + radius * 0.80f, bodyCenter.y + radius * 0.12f)
    val lift = if (emotion == MascotEmotion.CELEBRANDO || emotion == MascotEmotion.EMPOLGADO) {
        radius * (0.48f + 0.12f * sin(wavePhase * 2f))
    } else -radius * 0.14f + (breathPhase - 0.5f) * radius * 0.10f

    val leftEnd = Offset(leftStart.x - radius * 0.28f, leftStart.y - lift)
    val rightEnd = Offset(rightStart.x + radius * 0.28f, rightStart.y - lift)
    val leftLegStart = Offset(bodyCenter.x - radius * 0.30f, bodyCenter.y + radius * 0.80f)
    val leftLegEnd = Offset(bodyCenter.x - radius * 0.36f, bodyCenter.y + radius * 1.15f)
    val rightLegStart = Offset(bodyCenter.x + radius * 0.30f, bodyCenter.y + radius * 0.80f)
    val rightLegEnd = Offset(bodyCenter.x + radius * 0.36f, bodyCenter.y + radius * 1.15f)

    listOf(leftStart to leftEnd, rightStart to rightEnd, leftLegStart to leftLegEnd, rightLegStart to rightLegEnd).forEach { (s, e) ->
        drawLine(ringColor.copy(alpha = 0.45f), s, e, strokeWidth = outlineW, cap = StrokeCap.Round)
        drawLine(bodyColor, s, e, strokeWidth = strokeW, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawSymbolicEyes(
    bodyCenter: Offset,
    radius: Float,
    emotion: MascotEmotion,
    blinkScale: Float,
    wavePhase: Float,
    breathPhase: Float
) {
    val eyeColor = emotion.eyeColor
    val eyeSpacing = radius * 0.30f
    val baseW = radius * 0.175f
    val baseH = radius * 0.44f
    val strokeW = radius * 0.12f

    // Perspectiva 3/4 sutil inspirada no Grok Bot
    val lookX = when (emotion) {
        MascotEmotion.FELIZ -> radius * 0.08f
        MascotEmotion.CURIOSO -> radius * 0.10f + sin(wavePhase * 0.8f) * radius * 0.05f
        MascotEmotion.SUSPEITO -> sin(wavePhase) * radius * 0.12f
        MascotEmotion.PENSANDO -> radius * 0.11f
        else -> 0f
    }
    val lookY = when (emotion) {
        MascotEmotion.FELIZ -> -radius * 0.04f
        MascotEmotion.CURIOSO -> -radius * 0.08f
        MascotEmotion.FALANDO -> -radius * 0.14f
        MascotEmotion.OUVINDO -> -radius * 0.05f
        MascotEmotion.SUSPEITO -> radius * 0.10f
        MascotEmotion.PENSANDO -> -radius * 0.08f
        MascotEmotion.TRISTE -> radius * 0.10f
        else -> 0f
    }

    val leftCenter = Offset(bodyCenter.x - eyeSpacing + lookX, bodyCenter.y + lookY)
    val rightCenter = Offset(bodyCenter.x + eyeSpacing + lookX, bodyCenter.y + lookY)

    fun drawCapsule(center: Offset, w: Float, h: Float, tiltDeg: Float = 0f) {
        val fh = (h * blinkScale).coerceAtLeast(w * 0.32f)
        rotate(degrees = tiltDeg, pivot = center) {
            drawRoundRect(
                color = eyeColor,
                topLeft = Offset(center.x - w / 2f, center.y - fh / 2f),
                size = Size(w, fh),
                cornerRadius = CornerRadius(w / 2f, w / 2f)
            )
        }
    }

    when (emotion) {
        MascotEmotion.FELIZ -> {
            // Olhos cápsula brilhantes estilo ícone Apple + brilho especular sutil
            drawCapsule(leftCenter, baseW * 1.05f, baseH * 0.96f, tiltDeg = 8f)
            drawCapsule(rightCenter, baseW * 1.05f, baseH * 0.96f, tiltDeg = 8f)
            if (blinkScale > 0.45f) {
                val glintR = baseW * 0.24f
                drawCircle(
                    color = Color(0xFF0A1020).copy(alpha = 0.32f),
                    radius = glintR,
                    center = Offset(leftCenter.x + baseW * 0.12f, leftCenter.y - baseH * 0.20f)
                )
                drawCircle(
                    color = Color(0xFF0A1020).copy(alpha = 0.32f),
                    radius = glintR,
                    center = Offset(rightCenter.x + baseW * 0.12f, rightCenter.y - baseH * 0.20f)
                )
            }
        }
        MascotEmotion.CURIOSO -> {
            // Olhos cápsula sólidos com leve assimetria charmosa (estilo Grok Bot)
            drawCapsule(leftCenter, baseW * 1.12f, baseH * 0.96f, tiltDeg = -5f)
            drawCapsule(rightCenter, baseW * 1.06f, baseH * 0.72f, tiltDeg = -5f)
        }
        MascotEmotion.EMPOLGADO -> {
            // Olhos + + geométricos radiantes
            val arm = radius * 0.18f
            val scale = 0.92f + 0.14f * breathPhase
            listOf(leftCenter, rightCenter).forEach { c ->
                drawLine(eyeColor, Offset(c.x - arm * scale, c.y), Offset(c.x + arm * scale, c.y), strokeW, StrokeCap.Round)
                drawLine(eyeColor, Offset(c.x, c.y - arm * scale), Offset(c.x, c.y + arm * scale), strokeW, StrokeCap.Round)
            }
        }
        MascotEmotion.CELEBRANDO -> {
            // Olhos ^ ^ em arco alegre (estilo Storyweaver / Sunbeam)
            val halfW = radius * 0.17f
            val peakH = radius * 0.18f
            listOf(leftCenter, rightCenter).forEach { c ->
                val p = Path().apply {
                    moveTo(c.x - halfW, c.y + peakH * 0.4f)
                    quadraticTo(c.x, c.y - peakH, c.x + halfW, c.y + peakH * 0.4f)
                }
                drawPath(p, color = eyeColor, style = Stroke(width = strokeW, cap = StrokeCap.Round))
            }
        }
        MascotEmotion.ALERTA -> {
            // Olhos > < intensos + tracinho firme de foco/estresse
            val dx = radius * 0.14f
            val dy = radius * 0.14f
            val lp = Path().apply {
                moveTo(leftCenter.x - dx, leftCenter.y - dy)
                lineTo(leftCenter.x + dx * 0.7f, leftCenter.y)
                lineTo(leftCenter.x - dx, leftCenter.y + dy)
            }
            val rp = Path().apply {
                moveTo(rightCenter.x + dx, rightCenter.y - dy)
                lineTo(rightCenter.x - dx * 0.7f, rightCenter.y)
                lineTo(rightCenter.x + dx, rightCenter.y + dy)
            }
            drawPath(lp, color = eyeColor, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(rp, color = eyeColor, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(
                color = eyeColor.copy(alpha = 0.85f),
                start = Offset(bodyCenter.x - radius * 0.12f, bodyCenter.y + radius * 0.28f),
                end = Offset(bodyCenter.x + radius * 0.12f, bodyCenter.y + radius * 0.28f),
                strokeWidth = strokeW * 0.75f,
                cap = StrokeCap.Round
            )
        }
        MascotEmotion.SUSPEITO -> {
            // Olhar de lado estreito e travesso + linha firme (inspirado em Angry / Challenger)
            drawCapsule(leftCenter, baseW * 1.38f, radius * 0.14f, tiltDeg = -9f)
            drawCapsule(rightCenter, baseW * 1.38f, radius * 0.14f, tiltDeg = 9f)
            drawLine(
                color = eyeColor.copy(alpha = 0.85f),
                start = Offset(bodyCenter.x - radius * 0.18f, bodyCenter.y + radius * 0.34f),
                end = Offset(bodyCenter.x + radius * 0.18f, bodyCenter.y + radius * 0.34f),
                strokeWidth = strokeW * 0.70f,
                cap = StrokeCap.Round
            )
        }
        MascotEmotion.DORMINDO -> {
            // Arcos serenos fechados ∪ ∪ (estilo Stargazer)
            val halfW = radius * 0.16f
            val dipH = radius * 0.14f
            listOf(leftCenter, rightCenter).forEach { c ->
                val p = Path().apply {
                    moveTo(c.x - halfW, c.y - dipH * 0.35f)
                    quadraticTo(c.x, c.y + dipH, c.x + halfW, c.y - dipH * 0.35f)
                }
                drawPath(p, color = eyeColor, style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round))
            }
        }
        MascotEmotion.TRISTE -> {
            drawCapsule(leftCenter, baseW * 0.92f, baseH * 0.72f, tiltDeg = 22f)
            drawCapsule(rightCenter, baseW * 0.92f, baseH * 0.72f, tiltDeg = -22f)
        }
        MascotEmotion.PENSANDO -> {
            val shift = sin(wavePhase * 1.8f) * 0.16f
            drawCapsule(leftCenter, baseW, baseH * (0.76f + shift))
            drawCapsule(rightCenter, baseW, baseH * (0.76f - shift))
        }
        MascotEmotion.FALANDO -> {
            // Olhos cápsula sólidos alegres + onda vocal animada de 3 barras estilo Apple Voice
            val eyeSquint = 0.78f + 0.08f * sin(wavePhase * 2f)
            drawCapsule(leftCenter, baseW * 1.04f, baseH * eyeSquint)
            drawCapsule(rightCenter, baseW * 1.04f, baseH * eyeSquint)

            val barW = radius * 0.10f
            val barSpacing = radius * 0.18f
            val mouthY = bodyCenter.y + radius * 0.34f
            for (i in -1..1) {
                val amp = when (i) {
                    0 -> 0.55f + 0.45f * (0.5f + 0.5f * sin(wavePhase * 3.8f))
                    else -> 0.35f + 0.55f * (0.5f + 0.5f * sin(wavePhase * 3.8f + i * 1.4f))
                }
                val barH = radius * (0.11f + 0.20f * amp)
                val bx = bodyCenter.x + i * barSpacing
                drawRoundRect(
                    color = eyeColor.copy(alpha = 0.96f),
                    topLeft = Offset(bx - barW / 2f, mouthY - barH / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }
        MascotEmotion.OUVINDO -> {
            // Olhos cápsula sólidos azul-celeste bem atentos e respirando suavemente
            val att = 0.94f + 0.14f * breathPhase
            drawCapsule(leftCenter, baseW * 1.18f, baseH * 0.92f * att)
            drawCapsule(rightCenter, baseW * 1.18f, baseH * 0.92f * att)
        }
    }
}

private fun DrawScope.drawMoodParticles(
    bodyCenter: Offset,
    radius: Float,
    emotion: MascotEmotion,
    wavePhase: Float,
    ringPulse: Float,
    accent: Color
) {
    when (emotion) {
        MascotEmotion.PENSANDO -> {
            for (i in 0..2) {
                val angle = -0.85f + i * 0.38f
                val pulse = 0.65f + 0.35f * sin(wavePhase * 2f - i * 0.9f)
                val px = bodyCenter.x + cos(angle) * radius * 1.24f
                val py = bodyCenter.y + sin(angle) * radius * 1.24f
                drawCircle(accent.copy(alpha = 0.88f * pulse), radius * (0.055f + i * 0.014f), Offset(px, py))
            }
        }
        MascotEmotion.CELEBRANDO -> {
            // Orbes luminosos flutuando nas laterais (estilo Storyweaver)
            val bob = sin(wavePhase * 1.8f) * radius * 0.08f
            drawCircle(
                color = accent.copy(alpha = 0.90f),
                radius = radius * 0.095f,
                center = Offset(bodyCenter.x - radius * 1.24f, bodyCenter.y - radius * 0.42f + bob)
            )
            drawCircle(
                color = accent.copy(alpha = 0.92f),
                radius = radius * 0.115f,
                center = Offset(bodyCenter.x + radius * 1.26f, bodyCenter.y + radius * 0.14f - bob)
            )
            drawCircle(
                color = accent.copy(alpha = 0.65f),
                radius = radius * 0.055f,
                center = Offset(bodyCenter.x + radius * 1.02f, bodyCenter.y - radius * 0.90f + bob * 0.7f)
            )
        }
        MascotEmotion.EMPOLGADO -> {
            for (i in 0..3) {
                val angle = (PI * 0.25 + i * PI * 0.5).toFloat()
                val inner = radius * (1.20f + ringPulse * 0.14f)
                val outer = inner + radius * 0.17f
                drawLine(
                    color = accent.copy(alpha = 1f - ringPulse * 0.45f),
                    start = Offset(bodyCenter.x + cos(angle) * inner, bodyCenter.y + sin(angle) * inner),
                    end = Offset(bodyCenter.x + cos(angle) * outer, bodyCenter.y + sin(angle) * outer),
                    strokeWidth = radius * 0.065f,
                    cap = StrokeCap.Round
                )
            }
        }
        MascotEmotion.DORMINDO -> {
            for (i in 0..2) {
                val t = (ringPulse + i * 0.33f) % 1f
                val x = bodyCenter.x + radius * (0.76f + t * 0.36f)
                val y = bodyCenter.y - radius * (0.50f + t * 0.72f)
                drawCircle(accent.copy(alpha = (1f - t) * 0.72f), radius * (0.048f + i * 0.016f), Offset(x, y))
            }
        }
        MascotEmotion.CURIOSO -> {
            // Dois pontinhos sutis flutuando no canto superior indicando curiosidade
            val floatY = sin(wavePhase * 1.6f) * radius * 0.055f
            drawCircle(
                color = accent.copy(alpha = 0.85f),
                radius = radius * 0.07f,
                center = Offset(bodyCenter.x + radius * 1.08f, bodyCenter.y - radius * 0.84f + floatY)
            )
            drawCircle(
                color = accent.copy(alpha = 0.55f),
                radius = radius * 0.042f,
                center = Offset(bodyCenter.x + radius * 1.24f, bodyCenter.y - radius * 1.06f - floatY * 0.7f)
            )
        }
        MascotEmotion.FALANDO -> {
            // Arcos laterais de som pulsando para fora enquanto fala
            val arcStroke = radius * 0.068f
            val wave1 = radius * (1.18f + ringPulse * 0.18f)
            val alpha1 = (1f - ringPulse) * 0.72f
            drawArc(
                color = accent.copy(alpha = alpha1),
                startAngle = -30f,
                sweepAngle = 60f,
                useCenter = false,
                topLeft = Offset(bodyCenter.x - wave1, bodyCenter.y - wave1),
                size = Size(wave1 * 2f, wave1 * 2f),
                style = Stroke(width = arcStroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent.copy(alpha = alpha1),
                startAngle = 150f,
                sweepAngle = 60f,
                useCenter = false,
                topLeft = Offset(bodyCenter.x - wave1, bodyCenter.y - wave1),
                size = Size(wave1 * 2f, wave1 * 2f),
                style = Stroke(width = arcStroke, cap = StrokeCap.Round)
            )
        }
        MascotEmotion.OUVINDO -> {
            // Pequenos pontos laterais de escuta captando som nas extremidades
            val sideOffset = radius * 1.18f
            val pulseL = 0.65f + 0.35f * sin(wavePhase * 2.4f)
            val pulseR = 0.65f + 0.35f * sin(wavePhase * 2.4f + 1.2f)
            drawCircle(
                color = accent.copy(alpha = 0.85f * pulseL),
                radius = radius * 0.055f,
                center = Offset(bodyCenter.x - sideOffset, bodyCenter.y)
            )
            drawCircle(
                color = accent.copy(alpha = 0.85f * pulseR),
                radius = radius * 0.055f,
                center = Offset(bodyCenter.x + sideOffset, bodyCenter.y)
            )
        }
        else -> Unit
    }
}
