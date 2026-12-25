package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Coreografia de micro animações calibrada no estilo Apple (mola suave, sem rebote exagerado).
 * Opera exclusivamente via graphicsLayer (GPU) para manter fluidez sem recompor layouts.
 */
object RunsMotion {
    val entranceSpring = spring<Float>(
        dampingRatio = 0.86f,
        stiffness = 360f
    )
    val softPopSpring = spring<Float>(
        dampingRatio = 0.68f,
        stiffness = 460f
    )
    val tabTransitionSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 380f
    )
}

/**
 * Entrada escalonada discreta (fade + leve subida + micro escala).
 * O atraso é limitado para nunca retardar a leitura de itens mais abaixo na lista.
 */
fun Modifier.runsStaggeredEntrance(
    index: Int,
    stepDelayMs: Long = 38L,
    maxIndexForDelay: Int = 6
): Modifier = composed {
    val progress = remember { Animatable(0f) }
    val clampedDelay = index.coerceIn(0, maxIndexForDelay) * stepDelayMs

    LaunchedEffect(Unit) {
        if (clampedDelay > 0L) delay(clampedDelay)
        progress.animateTo(1f, RunsMotion.entranceSpring)
    }

    graphicsLayer {
        val p = progress.value
        val offsetPx = 14.dp.toPx()
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * offsetPx
        val s = 0.985f + (0.015f * p)
        scaleX = s
        scaleY = s
    }
}

/**
 * Leve destaque óptico quando um item (como ícone de aba) é selecionado.
 */
fun Modifier.runsSelectionPop(selected: Boolean): Modifier = composed {
    val target = if (selected) 1.07f else 1f
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = RunsMotion.softPopSpring,
        label = "runs_selection_pop"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
