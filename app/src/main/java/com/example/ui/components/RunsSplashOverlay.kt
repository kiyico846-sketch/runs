package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.RunsTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animação de entrada fluida na abertura do Runs (duração ~900ms, GPU-only via Animatable).
 */
@Composable
fun RunsSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit
) {
    val logoScale = remember { Animatable(0.74f) }
    val logoAlpha = remember { Animatable(0f) }
    val haloScale = remember { Animatable(0.65f) }
    val textSlide = remember { Animatable(18f) }
    val isDark = RunsTheme.colors.isDark

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        launch {
            logoAlpha.animateTo(1f, tween(280))
        }
        launch {
            logoScale.animateTo(
                1f,
                spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        launch {
            haloScale.animateTo(
                1.28f,
                spring(dampingRatio = 0.72f, stiffness = 220f)
            )
        }
        launch {
            textSlide.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 360f))
        }
        delay(860L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(340)) + scaleOut(targetScale = 1.04f, animationSpec = tween(340))
    ) {
        val bgBrush = Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color(0xFF0B5CE5), Color(0xFF082256), Color(0xFF080B11))
            } else {
                listOf(Color(0xFF0072F5), Color(0xFF2896FF), Color(0xFFE8EEF6))
            }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(196.dp)
                    .scale(haloScale.value)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                Color.White.copy(alpha = if (isDark) 0.20f else 0.34f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.alpha(logoAlpha.value)
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .scale(logoScale.value)
                        .shadow(
                            elevation = 24.dp,
                            shape = RoundedCornerShape(30.dp),
                            ambientColor = Color(0xFF0057D9).copy(alpha = 0.45f),
                            spotColor = Color(0xFF0057D9).copy(alpha = 0.35f)
                        )
                        .clip(RoundedCornerShape(30.dp))
                        .border(
                            1.2.dp,
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.22f))
                            ),
                            RoundedCornerShape(30.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.runs_logo_blue),
                        contentDescription = "Runs",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.offset(y = textSlide.value.dp)
                ) {
                    Text(
                        text = "Runs",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 30.sp,
                            letterSpacing = (-0.5).sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "Foco · Proteção · Constância",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.84f)
                    )
                }
            }
        }
    }
}
