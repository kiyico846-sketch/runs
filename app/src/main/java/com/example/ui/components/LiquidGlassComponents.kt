package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.theme.RunsTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

data class NavCapsuleItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private class LiquidGlassPhysicsState {
    var x by mutableFloatStateOf(0f)
    var vx by mutableFloatStateOf(0f)
    var targetX by mutableFloatStateOf(0f)
    var lift by mutableFloatStateOf(0f)
    var vLift by mutableFloatStateOf(0f)
    var targetLift by mutableFloatStateOf(0f)
    var dragging by mutableStateOf(false)
    var initialized by mutableStateOf(false)
    var barWidth by mutableFloatStateOf(0f)
    var barHeight by mutableFloatStateOf(0f)
    var paddingPx by mutableFloatStateOf(0f)
    var slotWidth by mutableFloatStateOf(0f)
    var animLoopActive by mutableStateOf(false)
}

private fun rubberBandClamp(
    value: Float,
    min: Float,
    max: Float,
    overscrollPx: Float,
    decayPx: Float
): Float {
    if (value < min) {
        val excess = min - value
        return min - overscrollPx * (1f - exp(-excess / decayPx))
    }
    if (value > max) {
        val excess = value - max
        return max + overscrollPx * (1f - exp(-excess / decayPx))
    }
    return value
}

/**
 * Barra inferior flutuante Liquid Glass (inspirada no iOS 26 / @pedro21062014):
 * gota única contínua com física de mola, deformação por velocidade, recorte óptico dual-layer,
 * ampliação da camada ativa, anel especular simétrico e dispersão cromática lateral,
 * acompanhada pelo botão circular contextual à direita.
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
    val context = LocalContext.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val activeIndex = remember(items, currentRoute) {
        items.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    }
    val latestRoute by rememberUpdatedState(currentRoute)
    val latestOnSelect by rememberUpdatedState(onSelect)

    val physics = remember { LiquidGlassPhysicsState() }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val paddingPx = with(density) { 5.dp.toPx() }
    val restVerticalInsetPx = with(density) { 8.dp.toPx() }
    val liftedExtraWPx = with(density) { 20.dp.toPx() }
    val liftedExtraHPx = with(density) { 16.dp.toPx() }
    val speedNormRefPx = with(density) { 1150.dp.toPx() }
    val overscrollPx = with(density) { 14.dp.toPx() }
    val decayPx = with(density) { 42.dp.toPx() }
    val touchSlopPx = with(density) { 4.dp.toPx() }

    fun tabCenterX(index: Int, slotW: Float, pad: Float): Float =
        pad + (index + 0.5f) * slotW

    fun findNearestIndex(centerX: Float, slotW: Float, pad: Float): Int {
        if (items.isEmpty() || slotW <= 0f) return 0
        val raw = ((centerX - pad) / slotW - 0.5f).roundToInt()
        return raw.coerceIn(0, items.lastIndex)
    }

    fun commitTab(index: Int, withFlight: Boolean) {
        val clamped = index.coerceIn(0, items.lastIndex.coerceAtLeast(0))
        val targetItem = items.getOrNull(clamped) ?: return
        if (physics.slotWidth > 0f) {
            physics.targetX = tabCenterX(clamped, physics.slotWidth, physics.paddingPx)
        }
        if (withFlight) {
            physics.targetLift = 1f
            settleJob?.cancel()
            settleJob = coroutineScope.launch {
                delay(210L)
                if (!physics.dragging) {
                    physics.targetLift = 0f
                    physics.animLoopActive = true
                }
            }
        }
        if (targetItem.route != latestRoute) {
            haptics.tick()
            latestOnSelect(targetItem.route)
        }
        physics.animLoopActive = true
    }

    // Sincroniza alterações externas de rota (ex.: navegação programática)
    LaunchedEffect(activeIndex, physics.slotWidth) {
        if (physics.slotWidth <= 0f) return@LaunchedEffect
        val target = tabCenterX(activeIndex, physics.slotWidth, physics.paddingPx)
        if (!physics.initialized) {
            physics.x = target
            physics.targetX = target
            physics.initialized = true
        } else if (!physics.dragging) {
            physics.targetX = target
            physics.animLoopActive = true
        }
    }

    // Loop de física 60/120fps que suspende automaticamente quando em repouso
    LaunchedEffect(physics.animLoopActive) {
        if (!physics.animLoopActive) return@LaunchedEffect
        var prevNs = 0L
        while (physics.animLoopActive) {
            withFrameNanos { nowNs ->
                if (prevNs == 0L) {
                    prevNs = nowNs
                    return@withFrameNanos
                }
                val dt = ((nowNs - prevNs) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
                prevNs = nowNs

                val posStiffness = if (physics.dragging) 540f else 280f
                val posDamping = if (physics.dragging) 31f else 20.5f
                val ax = (physics.targetX - physics.x) * posStiffness - physics.vx * posDamping
                physics.vx += ax * dt
                physics.x += physics.vx * dt

                val liftStiffness = if (physics.targetLift > physics.lift) 420f else 280f
                val liftDamping = if (physics.targetLift > physics.lift) 23f else 22f
                val aLift = (physics.targetLift - physics.lift) * liftStiffness - physics.vLift * liftDamping
                physics.vLift += aLift * dt
                physics.lift = (physics.lift + physics.vLift * dt).coerceAtLeast(0f)

                val settled = !physics.dragging &&
                    abs(physics.targetX - physics.x) < 0.1f &&
                    abs(physics.vx) < 0.5f &&
                    abs(physics.targetLift - physics.lift) < 0.002f &&
                    abs(physics.vLift) < 0.015f

                if (settled) {
                    physics.x = physics.targetX
                    physics.vx = 0f
                    physics.lift = physics.targetLift
                    physics.vLift = 0f
                    physics.animLoopActive = false
                }
            }
        }
    }

    // Cores calibradas para o vidro translúcido e os ícones dual-layer
    val baseGlassBrush = Brush.verticalGradient(
        if (isDark) {
            listOf(Color(0xEB222633), Color(0xDD151822), Color(0xE81C202C))
        } else {
            listOf(Color(0xEBFFFFFF), Color(0xDBFFFFFF), Color(0xE6FFFFFF))
        }
    )
    val baseSpecularRingBrush = Brush.verticalGradient(
        if (isDark) {
            listOf(Color(0x88FFFFFF), Color(0x26FFFFFF), Color(0x66FFFFFF))
        } else {
            listOf(Color(0xF5FFFFFF), Color(0x47FFFFFF), Color(0xDBFFFFFF))
        }
    )
    val baseTintColor = if (isDark) Color(0xFFF4F4F5) else Color(0xFF09090B)
    val activeBlueTint = if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    val restFillColor = if (isDark) Color(0x28FFFFFF) else Color(0x11000000)

    // Geometria calculada em tempo real da gota Liquid Glass
    val visualLift = physics.lift.coerceIn(0f, 1f)
    val clampedLift = physics.lift.coerceIn(0f, 1.18f)
    val barW = physics.barWidth
    val barH = physics.barHeight
    val slotW = physics.slotWidth

    val lensWidth: Float
    val lensHeight: Float
    val lensBx: Float
    val lensBy: Float
    val lensRadius: Float

    if (physics.initialized && slotW > 0f && barH > 0f) {
        val restW = slotW
        val restH = (barH - restVerticalInsetPx).coerceAtLeast(24f)
        val liftedW = slotW + liftedExtraWPx
        val liftedH = barH + liftedExtraHPx

        val speed = if (reducedMotion) 0f else abs(physics.vx)
        val velNorm = (speed / speedNormRefPx).coerceIn(0f, 1f)
        val velStretchX = 1f + velNorm * 0.28f * visualLift
        val velSquashY = 1f - velNorm * 0.14f * visualLift

        lensWidth = (restW + (liftedW - restW) * clampedLift) * velStretchX
        lensHeight = maxOf(restH, (restH + (liftedH - restH) * clampedLift) * velSquashY)
        lensBx = physics.x - lensWidth / 2f
        lensBy = barH / 2f - lensHeight / 2f
        lensRadius = minOf(lensWidth, lensHeight) / 2f
    } else {
        lensWidth = 0f
        lensHeight = 0f
        lensBx = 0f
        lensBy = 0f
        lensRadius = 0f
    }

    val restFillAlpha = (1f - visualLift * 1.9f).coerceIn(0f, 1f)
    val glassShellAlpha = (visualLift * 1.25f).coerceIn(0f, 1f)
    val magnification = if (reducedMotion) 1f else 1f + 0.16f * visualLift

    val actionInteraction = remember { MutableInteractionSource() }
    val actionScale = rememberPressScale(actionInteraction, pressedScale = 0.90f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Cápsula Liquid Glass com física contínua e camada óptica dual-layer
        Box(
            modifier = Modifier
                .weight(1f)
                .height(64.dp)
                .onSizeChanged { size ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val newSlotW = ((w - paddingPx * 2f).coerceAtLeast(0f)) / items.size.coerceAtLeast(1)
                    physics.barWidth = w
                    physics.barHeight = h
                    physics.paddingPx = paddingPx
                    physics.slotWidth = newSlotW
                    if (newSlotW > 0f) {
                        val center = tabCenterX(activeIndex, newSlotW, paddingPx)
                        if (!physics.initialized) {
                            physics.x = center
                            physics.targetX = center
                            physics.initialized = true
                        } else if (!physics.dragging) {
                            physics.targetX = center
                            physics.animLoopActive = true
                        }
                    }
                }
                .pointerInput(items) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (physics.slotWidth <= 0f) return@awaitEachGesture

                        settleJob?.cancel()
                        settleJob = null

                        val touchedIdx = findNearestIndex(down.position.x, physics.slotWidth, physics.paddingPx)
                        val exactCenter = tabCenterX(touchedIdx, physics.slotWidth, physics.paddingPx)

                        physics.dragging = true
                        physics.targetLift = 1f
                        physics.targetX = exactCenter
                        physics.animLoopActive = true

                        val downX = down.position.x
                        val downTime = System.currentTimeMillis()
                        var didDrag = false
                        var lastHovered = touchedIdx

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break

                            val deltaX = change.position.x - downX
                            if (!didDrag && abs(deltaX) > touchSlopPx) {
                                didDrag = true
                            }
                            if (didDrag) {
                                change.consume()
                                val minX = tabCenterX(0, physics.slotWidth, physics.paddingPx)
                                val maxX = tabCenterX(items.lastIndex, physics.slotWidth, physics.paddingPx)
                                val nextX = rubberBandClamp(
                                    exactCenter + deltaX,
                                    minX,
                                    maxX,
                                    overscrollPx,
                                    decayPx
                                )
                                physics.targetX = nextX
                                physics.animLoopActive = true

                                val hovered = findNearestIndex(nextX, physics.slotWidth, physics.paddingPx)
                                if (hovered != lastHovered) {
                                    lastHovered = hovered
                                    haptics.tick()
                                }
                            }
                        }

                        physics.dragging = false
                        val elapsed = System.currentTimeMillis() - downTime
                        val isQuickTap = !didDrag && elapsed < 240L
                        val projectedX = if (didDrag) physics.targetX + physics.vx * 0.03f else physics.targetX
                        val targetIdx = findNearestIndex(projectedX, physics.slotWidth, physics.paddingPx)

                        if (isQuickTap) {
                            commitTab(targetIdx, withFlight = true)
                        } else {
                            physics.targetLift = 0f
                            commitTab(targetIdx, withFlight = false)
                        }
                    }
                }
        ) {
            // Base de vidro translúcido da cápsula + reflexos simétricos
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = if (isDark) 18.dp else 16.dp,
                        shape = RoundedCornerShape(32.dp),
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.52f else 0.22f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.14f)
                    )
                    .clip(RoundedCornerShape(32.dp))
                    .background(baseGlassBrush)
                    .border(
                        width = 1.25.dp,
                        brush = baseSpecularRingBrush,
                        shape = RoundedCornerShape(32.dp)
                    )
                    .drawBehind {
                        // Brilho especular interno superior e inferior
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (isDark) 0.14f else 0.55f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (isDark) 0.07f else 0.28f)
                                )
                            ),
                            cornerRadius = CornerRadius(32.dp.toPx(), 32.dp.toPx())
                        )
                    }
            )

            // Camada 1: Ícones base em neutro/preto recortados exatamente pela silhueta da gota
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        if (physics.initialized && lensWidth > 0f && lensHeight > 0f) {
                            drawRoundRect(
                                color = Color.Black,
                                topLeft = Offset(lensBx, lensBy),
                                size = Size(lensWidth, lensHeight),
                                cornerRadius = CornerRadius(lensRadius, lensRadius),
                                blendMode = BlendMode.DstOut
                            )
                        }
                    }
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { idx, item ->
                    val selected = currentRoute == item.route
                    LiquidGlassTabSlot(
                        item = item,
                        selected = selected,
                        tint = baseTintColor,
                        onSemanticClick = { commitTab(idx, withFlight = true) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .minimumInteractiveComponentSize()
                            .testTag("nav_${item.route}")
                    )
                }
            }

            // Camada 2: Gota única Liquid Glass com camada azul ampliada + casca refrativa
            if (physics.initialized && lensWidth > 0f && lensHeight > 0f && barW > 0f && barH > 0f) {
                val dropletPath = remember(lensBx, lensBy, lensWidth, lensHeight, lensRadius) {
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(lensBx, lensBy, lensBx + lensWidth, lensBy + lensHeight),
                                cornerRadius = CornerRadius(lensRadius, lensRadius)
                            )
                        )
                    }
                }

                // Fundo de repouso discreto + conteúdo azul ampliado recortado na gota
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            if (restFillAlpha > 0.01f) {
                                drawRoundRect(
                                    color = restFillColor.copy(alpha = restFillColor.alpha * restFillAlpha),
                                    topLeft = Offset(lensBx, lensBy),
                                    size = Size(lensWidth, lensHeight),
                                    cornerRadius = CornerRadius(lensRadius, lensRadius)
                                )
                                drawRoundRect(
                                    color = Color.White.copy(alpha = (if (isDark) 0.14f else 0.52f) * restFillAlpha),
                                    topLeft = Offset(lensBx + 0.5f, lensBy + 0.5f),
                                    size = Size((lensWidth - 1f).coerceAtLeast(0f), (lensHeight - 1f).coerceAtLeast(0f)),
                                    cornerRadius = CornerRadius(lensRadius, lensRadius),
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                        }
                        .drawWithContent {
                            clipPath(dropletPath) {
                                if (glassShellAlpha > 0.01f) {
                                    // Leve refração luminosa radial na gota elevada
                                    drawRect(
                                        brush = Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.White.copy(alpha = 0.02f * glassShellAlpha),
                                                0.55f to Color.White.copy(alpha = 0.09f * glassShellAlpha),
                                                1.0f to Color.White.copy(alpha = 0.24f * glassShellAlpha)
                                            ),
                                            center = Offset(physics.x, barH / 2f),
                                            radius = maxOf(lensWidth, lensHeight) * 0.62f
                                        )
                                    )
                                }
                                this@drawWithContent.drawContent()
                            }
                        }
                ) {
                    // Camada azul ampliada centrada dinamicamente no eixo da gota
                    val pivotX = (physics.x / barW).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = magnification
                                scaleY = magnification
                                transformOrigin = TransformOrigin(pivotFractionX = pivotX, pivotFractionY = 0.5f)
                            }
                            .padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEach { item ->
                            LiquidGlassTabVisual(
                                item = item,
                                selected = true,
                                tint = activeBlueTint,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }

                // Casca óptica Liquid Glass (sombra da bolha + anel especular simétrico + dispersão cromática)
                if (glassShellAlpha > 0.01f) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val tl = Offset(lensBx, lensBy)
                        val sz = Size(lensWidth, lensHeight)
                        val cr = CornerRadius(lensRadius, lensRadius)

                        // Sombra difusa sutil sob a gota elevada
                        drawRoundRect(
                            color = Color.Black.copy(alpha = (if (isDark) 0.28f else 0.14f) * glassShellAlpha),
                            topLeft = Offset(lensBx, lensBy + 4.dp.toPx()),
                            size = sz,
                            cornerRadius = cr,
                            style = Stroke(width = 3.dp.toPx())
                        )

                        // Contorno sutil externo para separar a gota do fundo
                        drawRoundRect(
                            color = Color.Black.copy(alpha = (if (isDark) 0.22f else 0.08f) * glassShellAlpha),
                            topLeft = tl,
                            size = sz,
                            cornerRadius = cr,
                            style = Stroke(width = 0.75.dp.toPx())
                        )

                        // Anel especular simétrico topo/base
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.White.copy(alpha = 0.98f * glassShellAlpha),
                                    0.48f to Color.White.copy(alpha = 0.30f * glassShellAlpha),
                                    1.0f to Color.White.copy(alpha = 0.90f * glassShellAlpha)
                                ),
                                startY = lensBy,
                                endY = lensBy + lensHeight
                            ),
                            topLeft = Offset(lensBx + 0.75.dp.toPx(), lensBy + 0.75.dp.toPx()),
                            size = Size(
                                (lensWidth - 1.5.dp.toPx()).coerceAtLeast(0f),
                                (lensHeight - 1.5.dp.toPx()).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(
                                (lensRadius - 0.75.dp.toPx()).coerceAtLeast(0f),
                                (lensRadius - 0.75.dp.toPx()).coerceAtLeast(0f)
                            ),
                            style = Stroke(width = 1.5.dp.toPx())
                        )

                        // Dispersão cromática sutil nas curvas laterais (ciano à esquerda / âmbar à direita)
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0xFF38BDF8).copy(alpha = 0.52f * glassShellAlpha),
                                    0.20f to Color.Transparent,
                                    0.80f to Color.Transparent,
                                    1.0f to Color(0xFFFB923C).copy(alpha = 0.44f * glassShellAlpha)
                                ),
                                startX = lensBx,
                                endX = lensBx + lensWidth
                            ),
                            topLeft = Offset(lensBx + 1.dp.toPx(), lensBy + 1.dp.toPx()),
                            size = Size(
                                (lensWidth - 2.dp.toPx()).coerceAtLeast(0f),
                                (lensHeight - 2.dp.toPx()).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(
                                (lensRadius - 1.dp.toPx()).coerceAtLeast(0f),
                                (lensRadius - 1.dp.toPx()).coerceAtLeast(0f)
                            ),
                            style = Stroke(width = 1.75.dp.toPx())
                        )
                    }
                }
            }
        }

        // Botão circular separado à direita com estética Liquid Glass combinando com a cápsula
        Surface(
            modifier = Modifier
                .size(62.dp)
                .scale(actionScale)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = activeBlueTint.copy(alpha = 0.42f),
                    spotColor = activeBlueTint.copy(alpha = 0.34f)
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
            color = activeBlueTint,
            border = BorderStroke(
                width = 1.25.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.68f), Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.48f))
                )
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White.copy(alpha = 0.22f),
                                0.65f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.10f)
                            )
                        )
                    )
                    .drawBehind {
                        drawCircle(
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0xFF7DD3FC).copy(alpha = 0.35f),
                                    0.25f to Color.Transparent,
                                    0.75f to Color.Transparent,
                                    1.0f to Color(0xFFFDBA74).copy(alpha = 0.28f)
                                )
                            ),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    },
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
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassTabSlot(
    item: NavCapsuleItem,
    selected: Boolean,
    tint: Color,
    onSemanticClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassTabVisual(
        item = item,
        selected = selected,
        tint = tint,
        modifier = modifier.semantics(mergeDescendants = true) {
            role = Role.Tab
            this.selected = selected
            onClick(label = item.label) {
                onSemanticClick()
                true
            }
        }
    )
}

@Composable
private fun LiquidGlassTabVisual(
    item: NavCapsuleItem,
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
            contentDescription = item.label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 11.sp,
                letterSpacing = (-0.15).sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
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
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        days.forEach { (label, num, isToday) ->
            val pillBg = when {
                isToday && onBlueHeader -> Color.White
                isToday -> MaterialTheme.colorScheme.primary
                onBlueHeader -> Color.White.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
            }
            val dayLabelColor = when {
                isToday && onBlueHeader -> MaterialTheme.colorScheme.primary
                isToday -> Color.White.copy(alpha = 0.90f)
                onBlueHeader -> Color.White.copy(alpha = 0.80f)
                else -> RunsTheme.colors.textTertiary
            }
            val dayNumColor = when {
                isToday && onBlueHeader -> MaterialTheme.colorScheme.primary
                isToday -> Color.White
                onBlueHeader -> Color.White
                else -> MaterialTheme.colorScheme.onSurface
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(58.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(pillBg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.25.sp
                    ),
                    color = dayLabelColor,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = num.toString(),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = dayNumColor,
                    maxLines = 1
                )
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
