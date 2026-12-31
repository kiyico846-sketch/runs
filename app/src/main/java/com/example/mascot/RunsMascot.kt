package com.example.mascot

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Mascote único e permanente do Winners — corpo squircle azul plano e os dois olhos brancos
 * em cápsula inclinados inspirados diretamente na logo oficial.
 *
 * Máquina de animação nativa a 60fps (estilo Rive) com física de mola, squash-and-stretch,
 * piscar cossenoidal natural, olhar vivo, partículas planas em celebração e `z` no sono.
 */
@Composable
fun RunsMascot(
    emotion: MascotEmotion,
    modifier: Modifier = Modifier,
    size: Dp = 176.dp,
    @Suppress("UNUSED_PARAMETER") showArmsAndLegs: Boolean = false,
    @Suppress("UNUSED_PARAMETER") visualStyle: MascotVisualStyle = MascotVisualStyle.AIMO_FLAT,
    expression: MascotExpression = MascotExpression.NONE,
    expressionSeq: Int = 0,
    onTap: (() -> Unit)? = null
) {
    var localSmileUntilMs by remember { mutableLongStateOf(0L) }
    var tapCount by remember { mutableIntStateOf(0) }
    var activeExpression by remember { mutableStateOf(expression) }

    LaunchedEffect(expression, expressionSeq) {
        if (expression != MascotExpression.NONE) {
            activeExpression = expression
            val holdMs = when (expression) {
                MascotExpression.ALERT_PULSE -> 2200L
                MascotExpression.SUSPICIOUS_SQUINT -> 2400L
                MascotExpression.SLEEP_DRIFT -> 3000L
                else -> 1650L
            }
            delay(holdMs)
            activeExpression = MascotExpression.NONE
        }
    }

    LaunchedEffect(tapCount) {
        if (tapCount > 0) {
            localSmileUntilMs = System.currentTimeMillis() + 1450L
            activeExpression = MascotExpression.SMILE
            delay(1500L)
            if (System.currentTimeMillis() >= localSmileUntilMs) {
                activeExpression = MascotExpression.NONE
            }
        }
    }

    val clickableModifier = if (onTap != null) {
        modifier
            .size(size)
            .testTag("runs_mascot_canvas")
            .semantics {
                contentDescription = "Mascote Winners, estado ${emotion.labelPt}. Toque para interagir."
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    tapCount += 1
                    onTap()
                }
            )
    } else {
        modifier
            .size(size)
            .semantics {
                contentDescription = "Mascote Winners, estado ${emotion.labelPt}"
            }
    }

    Box(modifier = clickableModifier, contentAlignment = Alignment.Center) {
        WinnersLogoMascotCanvas(
            emotion = emotion,
            expression = activeExpression,
            tapPulse = tapCount,
            modifier = Modifier.size(size)
        )
    }
}

@Composable
private fun WinnersLogoMascotCanvas(
    emotion: MascotEmotion,
    expression: MascotExpression,
    tapPulse: Int,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "winners_mascot_clock")

    // Relógio contínuo em radianos/ciclo normalizado para todas as ondas orgânicas
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "winners_phase"
    )

    // Pulso rápido para celebração, fala e alerta
    val fastPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "winners_fast_phase"
    )

    // Ciclo de piscar natural (a cada ~3.6s)
    val blinkClock by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "winners_blink_clock"
    )

    // Interpolações físicas por mola (estilo Rive State Machine)
    val targetTiltDeg = when {
        expression == MascotExpression.WINK -> 10f
        expression == MascotExpression.SUSPICIOUS_SQUINT -> -7f
        emotion == MascotEmotion.SUSPEITO -> -7f
        emotion == MascotEmotion.CURIOSO -> 10f
        emotion == MascotEmotion.DORMINDO -> 4f
        emotion == MascotEmotion.TRISTE -> -5f
        else -> 0f
    }
    val targetEyeHeight = when {
        emotion == MascotEmotion.DORMINDO || expression == MascotExpression.SLEEP_DRIFT -> 0.14f
        emotion == MascotEmotion.SUSPEITO || expression == MascotExpression.SUSPICIOUS_SQUINT -> 0.42f
        emotion == MascotEmotion.ALERTA || expression == MascotExpression.ALERT_PULSE -> 1.12f
        emotion == MascotEmotion.TRISTE -> 0.68f
        else -> 1.0f
    }
    val targetEyeAngle = when {
        emotion == MascotEmotion.SUSPEITO || expression == MascotExpression.SUSPICIOUS_SQUINT -> 6f
        emotion == MascotEmotion.ALERTA || expression == MascotExpression.ALERT_PULSE -> 26f
        emotion == MascotEmotion.TRISTE -> -14f
        else -> 22f // Ângulo icónico da logo da Winners
    }
    val targetVerticalRest = when (emotion) {
        MascotEmotion.DORMINDO -> 0.05f
        MascotEmotion.TRISTE -> 0.04f
        else -> 0f
    }

    val bodyTilt by animateFloatAsState(
        targetValue = targetTiltDeg,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "mascot_tilt"
    )
    val eyeOpenFactor by animateFloatAsState(
        targetValue = targetEyeHeight,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "mascot_eye_open"
    )
    val eyeAngleDeg by animateFloatAsState(
        targetValue = targetEyeAngle,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = Spring.StiffnessMediumLow),
        label = "mascot_eye_angle"
    )
    val verticalRest by animateFloatAsState(
        targetValue = targetVerticalRest,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "mascot_y_rest"
    )

    // Pop suave quando o utilizador toca no mascote
    var tapActive by remember { mutableStateOf(false) }
    LaunchedEffect(tapPulse) {
        if (tapPulse > 0) {
            tapActive = true
            delay(200L)
            tapActive = false
        }
    }
    val tapScale by animateFloatAsState(
        targetValue = if (tapActive) 1.09f else 1.0f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium),
        label = "mascot_tap_scale"
    )

    // Cores planas capturadas fora do lambda DrawScope
    val bodyBlue = emotion.bodyColor
    val eyeWhite = emotion.eyeColor
    val ringAccent = emotion.ringColor
    val bodyLipBlue = Color(0xFF0656C4)

    Canvas(modifier = modifier) {
        val minDim = size.minDimension
        val cx = size.width / 2f
        val cy = size.height / 2f

        // Piscar cossenoidal limpo nos últimos 8% do ciclo de 3.6s
        val rawBlink = if (blinkClock in 0.88f..0.96f) {
            val t = (blinkClock - 0.88f) / 0.08f
            abs(cos(t * PI)).toFloat().coerceIn(0.08f, 1f)
        } else 1f
        val manualBlink = if (expression == MascotExpression.BLINK) {
            abs(cos(fastPhase * PI * 2f)).toFloat().coerceIn(0.10f, 1f)
        } else 1f
        val effectiveBlink = if (emotion == MascotEmotion.DORMINDO) 1f else rawBlink * manualBlink

        // Cinemática específica por estado (squash & stretch, bob, shake)
        var scaleX = tapScale
        var scaleY = tapScale
        var offsetX = 0f
        var offsetY = minDim * verticalRest
        var dynamicTilt = bodyTilt

        when {
            emotion == MascotEmotion.CELEBRANDO || emotion == MascotEmotion.EMPOLGADO -> {
                val hop = abs(sin(fastPhase * PI)).toFloat()
                val squash = cos(fastPhase * PI * 2f).toFloat()
                offsetY -= minDim * 0.075f * hop
                scaleX *= 1f - 0.07f * hop + 0.05f * squash
                scaleY *= 1f + 0.09f * hop - 0.05f * squash
                dynamicTilt += sin(fastPhase * PI * 2f).toFloat() * 7.5f
            }
            emotion == MascotEmotion.ALERTA || expression == MascotExpression.ALERT_PULSE -> {
                val shake = sin(fastPhase * PI * 10f).toFloat()
                offsetX += minDim * 0.028f * shake
                dynamicTilt += shake * 5f
                val pulse = 1f + 0.03f * sin(fastPhase * PI * 2f).toFloat()
                scaleX *= pulse
                scaleY *= pulse
            }
            emotion == MascotEmotion.SUSPEITO || expression == MascotExpression.SUSPICIOUS_SQUINT -> {
                val sway = sin(phase).toFloat()
                offsetX += minDim * 0.012f * sway
                offsetY += minDim * 0.012f * abs(sway)
                dynamicTilt += sway * 2.5f
            }
            emotion == MascotEmotion.DORMINDO || expression == MascotExpression.SLEEP_DRIFT -> {
                val slowBreath = sin(phase * 0.5f).toFloat()
                offsetY += minDim * 0.015f * slowBreath
                scaleX *= 1f + 0.024f * slowBreath
                scaleY *= 1f - 0.022f * slowBreath
            }
            emotion == MascotEmotion.FALANDO || expression == MascotExpression.WAVE -> {
                val talk = sin(fastPhase * PI * 4f).toFloat()
                scaleX *= 1f - 0.028f * talk
                scaleY *= 1f + 0.032f * talk
                dynamicTilt += sin(fastPhase * PI * 2f).toFloat() * 5.5f
            }
            emotion == MascotEmotion.PENSANDO -> {
                val rock = sin(phase).toFloat()
                dynamicTilt += rock * 4.5f
                offsetY -= minDim * 0.018f * abs(rock)
            }
            emotion == MascotEmotion.OUVINDO -> {
                val poise = sin(phase).toFloat()
                scaleX *= 1f + 0.018f * poise
                scaleY *= 1f + 0.018f * poise
                offsetY -= minDim * 0.014f * poise
            }
            emotion == MascotEmotion.TRISTE -> {
                val sigh = sin(phase).toFloat()
                offsetY += minDim * 0.016f * (sigh + 1f) * 0.5f
                scaleY *= 0.96f - 0.02f * sigh
                scaleX *= 1.03f
            }
            else -> {
                // Happy / Idle: flutuação e respiração serenas
                val wave = sin(phase).toFloat()
                offsetY -= minDim * 0.022f * wave
                scaleX *= 1f - 0.016f * wave
                scaleY *= 1f + 0.022f * wave
                dynamicTilt += sin(phase * 0.5f).toFloat() * 2.2f
            }
        }

        // Anel plano de alerta sutil em estados críticos
        if (emotion == MascotEmotion.ALERTA || expression == MascotExpression.ALERT_PULSE) {
            val p = fastPhase
            val ringR = minDim * (0.42f + p * 0.08f)
            drawRoundRect(
                color = ringAccent.copy(alpha = (1f - p) * 0.55f),
                topLeft = Offset(cx - ringR, cy - ringR),
                size = Size(ringR * 2f, ringR * 2f),
                cornerRadius = CornerRadius(ringR * 0.52f, ringR * 0.52f),
                style = Stroke(width = minDim * 0.028f * (1f - p * 0.45f))
            )
        }

        // Confetes planos minimalistas em Celebrating / Excited
        if (emotion == MascotEmotion.CELEBRANDO || emotion == MascotEmotion.EMPOLGADO) {
            drawFlatCelebrationDots(
                cx = cx,
                cy = cy + offsetY,
                minDim = minDim,
                progress = fastPhase,
                accent = ringAccent
            )
        }

        // Corpo squircle azul plano (silhueta permanente da logo da Winners)
        val bodySize = minDim * 0.72f
        val corner = bodySize * 0.27f

        withTransform({
            translate(left = offsetX, top = offsetY)
            rotate(degrees = dynamicTilt, pivot = Offset(cx, cy))
            scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset(cx, cy))
        }) {
            val left = cx - bodySize / 2f
            val top = cy - bodySize / 2f

            // Base plana com pequena sombra estrutural inferior (estilo flat geométrico limpo)
            drawRoundRect(
                color = bodyLipBlue,
                topLeft = Offset(left, top + bodySize * 0.032f),
                size = Size(bodySize, bodySize),
                cornerRadius = CornerRadius(corner, corner)
            )
            drawRoundRect(
                color = bodyBlue,
                topLeft = Offset(left, top),
                size = Size(bodySize, bodySize),
                cornerRadius = CornerRadius(corner, corner)
            )

            // Olhos em cápsula brancos inclinados (fidelidade direta à logo Winners)
            val gazeX = when {
                emotion == MascotEmotion.SUSPEITO || expression == MascotExpression.SUSPICIOUS_SQUINT ->
                    sin(phase * 1.5f).toFloat() * bodySize * 0.068f
                emotion == MascotEmotion.PENSANDO ->
                    sin(phase).toFloat() * bodySize * 0.032f
                emotion == MascotEmotion.DORMINDO -> 0f
                else -> sin(phase * 0.85f).toFloat() * bodySize * 0.028f
            }
            val gazeY = when {
                emotion == MascotEmotion.PENSANDO -> -bodySize * 0.045f
                emotion == MascotEmotion.DORMINDO -> bodySize * 0.038f
                emotion == MascotEmotion.TRISTE -> bodySize * 0.035f
                else -> cos(phase * 0.75f).toFloat() * bodySize * 0.015f
            }

            val spacing = bodySize * 0.205f
            val leftEyeX = cx - spacing + gazeX
            val rightEyeX = cx + spacing + gazeX
            val eyeY = cy + gazeY

            // Cápsula base dos olhos da logo
            val pillW = bodySize * 0.175f
            val pillH = bodySize * 0.365f

            val useHappyArches =
                expression == MascotExpression.SMILE ||
                    emotion == MascotEmotion.CELEBRANDO ||
                    emotion == MascotEmotion.EMPOLGADO
            val useSleepCurves =
                emotion == MascotEmotion.DORMINDO ||
                    expression == MascotExpression.SLEEP_DRIFT

            when {
                useHappyArches -> {
                    drawHappyArchEye(leftEyeX, eyeY + bodySize * 0.02f, pillW * 0.92f, eyeWhite, minDim)
                    drawHappyArchEye(rightEyeX, eyeY - bodySize * 0.015f, pillW * 0.92f, eyeWhite, minDim)
                }
                useSleepCurves -> {
                    drawSleepArcEye(leftEyeX, eyeY + bodySize * 0.02f, pillW * 0.86f, eyeWhite, minDim)
                    drawSleepArcEye(rightEyeX, eyeY - bodySize * 0.01f, pillW * 0.86f, eyeWhite, minDim)
                }
                expression == MascotExpression.WINK -> {
                    drawHappyArchEye(leftEyeX, eyeY + bodySize * 0.02f, pillW * 0.88f, eyeWhite, minDim)
                    drawLogoPillEye(
                        center = Offset(rightEyeX, eyeY - bodySize * 0.02f),
                        width = pillW,
                        height = pillH * effectiveBlink,
                        angleDeg = eyeAngleDeg,
                        color = eyeWhite
                    )
                }
                else -> {
                    val leftScaleMod = when (emotion) {
                        MascotEmotion.SUSPEITO -> 0.88f
                        MascotEmotion.CURIOSO -> 1.08f
                        MascotEmotion.PENSANDO -> 0.92f + 0.10f * sin(phase * 2f).toFloat()
                        else -> 1f
                    }
                    val rightScaleMod = when (emotion) {
                        MascotEmotion.SUSPEITO -> 1.12f
                        MascotEmotion.CURIOSO -> 0.84f
                        MascotEmotion.PENSANDO -> 0.92f - 0.10f * sin(phase * 2f).toFloat()
                        else -> 1f
                    }
                    val leftAngleMod = if (emotion == MascotEmotion.SUSPEITO) 12f else eyeAngleDeg
                    val rightAngleMod = if (emotion == MascotEmotion.SUSPEITO) -12f else eyeAngleDeg
                    val leftYOffset = bodySize * 0.028f // Escalonamento icónico dos olhos da logo
                    val rightYOffset = -bodySize * 0.028f

                    drawLogoPillEye(
                        center = Offset(leftEyeX, eyeY + leftYOffset),
                        width = pillW,
                        height = (pillH * eyeOpenFactor * leftScaleMod * effectiveBlink).coerceAtLeast(pillW * 0.34f),
                        angleDeg = leftAngleMod,
                        color = eyeWhite
                    )
                    drawLogoPillEye(
                        center = Offset(rightEyeX, eyeY + rightYOffset),
                        width = pillW,
                        height = (pillH * eyeOpenFactor * rightScaleMod * effectiveBlink).coerceAtLeast(pillW * 0.34f),
                        angleDeg = rightAngleMod,
                        color = eyeWhite
                    )
                }
            }
        }

        // Pequenos "z" planos minimalistas a flutuar quando está a dormir
        if (emotion == MascotEmotion.DORMINDO || expression == MascotExpression.SLEEP_DRIFT) {
            drawFlatSleepZzz(
                cx = cx,
                cy = cy + offsetY,
                minDim = minDim,
                progress = fastPhase,
                color = ringAccent
            )
        }
    }
}

private fun DrawScope.drawLogoPillEye(
    center: Offset,
    width: Float,
    height: Float,
    angleDeg: Float,
    color: Color
) {
    val radius = (minOf(width, height) / 2f).coerceAtLeast(1f)
    rotate(degrees = angleDeg, pivot = center) {
        drawRoundRect(
            color = color,
            topLeft = Offset(center.x - width / 2f, center.y - height / 2f),
            size = Size(width, height),
            cornerRadius = CornerRadius(radius, radius)
        )
    }
}

private fun DrawScope.drawHappyArchEye(
    cx: Float,
    cy: Float,
    halfW: Float,
    color: Color,
    minDim: Float
) {
    val path = Path().apply {
        moveTo(cx - halfW, cy + halfW * 0.32f)
        quadraticTo(cx, cy - halfW * 0.85f, cx + halfW, cy + halfW * 0.32f)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = minDim * 0.068f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawSleepArcEye(
    cx: Float,
    cy: Float,
    halfW: Float,
    color: Color,
    minDim: Float
) {
    val path = Path().apply {
        moveTo(cx - halfW, cy - halfW * 0.14f)
        quadraticTo(cx, cy + halfW * 0.56f, cx + halfW, cy - halfW * 0.14f)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = minDim * 0.062f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawFlatCelebrationDots(
    cx: Float,
    cy: Float,
    minDim: Float,
    progress: Float,
    accent: Color
) {
    val colors = listOf(accent, Color(0xFFFFD60A), Color(0xFF38BDF8), Color(0xFF4ADE80))
    val baseAngles = listOf(-140f, -45f, 150f, 35f)
    baseAngles.forEachIndexed { i, deg ->
        val rad = deg * (PI / 180.0)
        val localP = (progress + i * 0.18f) % 1f
        val dist = minDim * (0.37f + localP * 0.14f)
        val dotR = minDim * (0.028f * (1f - localP * 0.55f))
        val alpha = (1f - localP).coerceIn(0f, 1f) * 0.92f
        drawCircle(
            color = colors[i % colors.size].copy(alpha = alpha),
            radius = dotR,
            center = Offset(
                x = cx + (cos(rad) * dist).toFloat(),
                y = cy + (sin(rad) * dist).toFloat()
            )
        )
    }
}

private fun DrawScope.drawFlatSleepZzz(
    cx: Float,
    cy: Float,
    minDim: Float,
    progress: Float,
    color: Color
) {
    val stroke = Stroke(width = minDim * 0.022f, cap = StrokeCap.Round)
    for (i in 0..1) {
        val localP = (progress + i * 0.5f) % 1f
        val zSize = minDim * (0.055f + localP * 0.04f)
        val zx = cx + minDim * (0.26f + localP * 0.12f)
        val zy = cy - minDim * (0.24f + localP * 0.18f)
        val alpha = sin(localP * PI).toFloat().coerceIn(0f, 1f) * 0.88f
        val path = Path().apply {
            moveTo(zx - zSize / 2f, zy - zSize / 2f)
            lineTo(zx + zSize / 2f, zy - zSize / 2f)
            lineTo(zx - zSize / 2f, zy + zSize / 2f)
            lineTo(zx + zSize / 2f, zy + zSize / 2f)
        }
        drawPath(path = path, color = color.copy(alpha = alpha), style = stroke)
    }
}
