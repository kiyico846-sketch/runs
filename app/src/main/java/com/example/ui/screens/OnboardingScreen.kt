package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.components.InsetDivider
import com.example.ui.components.InsetGroupedSection
import com.example.ui.components.PrivacySummarySheet
import com.example.ui.components.rememberRunsHaptics
import com.example.ui.theme.RunsTheme

private val ONBOARDING_PILLS = listOf(
    "Foco profundo" to MascotEmotion.OUVINDO,
    "Disciplina diária" to MascotEmotion.CELEBRANDO,
    "Dormir melhor" to MascotEmotion.DORMINDO,
    "Proteção digital" to MascotEmotion.SUSPEITO,
    "Reduzir distrações" to MascotEmotion.EMPOLGADO,
    "Coach IA integrado" to MascotEmotion.PENSANDO
)

/**
 * Fluxo aditivo de Boas-vindas em 7 etapas:
 * Mantém integralmente as 3 telas originais (0: Constelação, 2: Pílulas Tracejadas, 6: Plano & Privacidade)
 * e acrescenta nome, meta diária + gatilho, personalização háptica do mascote + sono e permissões opt-in.
 */
@Composable
fun OnboardingScreen(
    initialTags: Set<String>,
    initialUserName: String = "",
    initialMascotName: String = "Winners",
    initialDailyFocusMinutes: Int = 60,
    initialPrimaryDistraction: String = "",
    hasNotificationPermission: Boolean = true,
    hasVpnActive: Boolean = false,
    hasUsageAccess: Boolean = false,
    onRequestNotifications: () -> Unit = {},
    onRequestVpn: () -> Unit = {},
    onOpenUsageAccess: () -> Unit = {},
    onComplete: (
        selectedTags: Set<String>,
        userName: String,
        mascotName: String,
        dailyFocusGoalMinutes: Int,
        primaryDistraction: String,
        bedtimeStartHour: Int,
        bedtimeEndHour: Int,
        enableBedtime: Boolean
    ) -> Unit
) {
    val haptics = rememberRunsHaptics()
    var step by remember { mutableIntStateOf(0) }
    var userName by remember { mutableStateOf(initialUserName) }
    var selectedTags by remember { mutableStateOf(initialTags.ifEmpty { setOf("Foco profundo", "Proteção digital") }) }
    var dailyFocusMinutes by remember { mutableIntStateOf(initialDailyFocusMinutes.coerceIn(15, 240)) }
    var primaryDistraction by remember { mutableStateOf(initialPrimaryDistraction) }
    var mascotName by remember { mutableStateOf(initialMascotName.ifBlank { "Winners" }) }
    var bedtimeStartHour by remember { mutableIntStateOf(23) }
    var bedtimeEndHour by remember { mutableIntStateOf(7) }
    var enableBedtime by remember { mutableStateOf(true) }
    var showPrivacySheet by remember { mutableStateOf(false) }

    BackHandler(enabled = step > 0) {
        haptics.tick()
        step -= 1
    }

    val isDark = RunsTheme.colors.isDark
    val bgBrush = when (step) {
        2 -> Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color(0xFF0A2444), Color(0xFF0C1829), Color(0xFF06090F))
            } else {
                listOf(Color(0xFF7BC8FF), Color(0xFFAEDDFF), Color(0xFFEAF6FF), Color(0xFFF3F6FA))
            }
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.background
            )
        )
    }

    fun finishFlow() {
        haptics.success()
        onComplete(
            selectedTags,
            userName,
            mascotName.ifBlank { "Winners" },
            dailyFocusMinutes,
            primaryDistraction,
            bedtimeStartHour,
            bedtimeEndHour,
            enableBedtime
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (slideInHorizontally(tween(290)) { if (targetState > initialState) it / 3 else -it / 3 } + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(tween(220)) { if (targetState > initialState) -it / 3 else it / 3 } + fadeOut(tween(180)))
            },
            label = "onboarding_steps"
        ) { currentStep ->
            when (currentStep) {
                0 -> IntroConstellationStep(
                    onNext = {
                        haptics.confirm()
                        step = 1
                    },
                    onSkip = ::finishFlow
                )
                1 -> UserNameStep(
                    userName = userName,
                    mascotName = mascotName.ifBlank { "Winners" },
                    onUserNameChange = { userName = it },
                    onBack = { step = 0 },
                    onNext = { step = 2 }
                )
                2 -> DashedPillGoalsStep(
                    selectedTags = selectedTags,
                    onToggleTag = { tag ->
                        haptics.tick()
                        selectedTags = if (selectedTags.contains(tag)) selectedTags - tag else selectedTags + tag
                    },
                    onBack = { step = 1 },
                    onNext = {
                        haptics.confirm()
                        step = 3
                    }
                )
                3 -> DailyFocusGoalStep(
                    dailyFocusMinutes = dailyFocusMinutes,
                    primaryDistraction = primaryDistraction,
                    onMinutesChange = { dailyFocusMinutes = it },
                    onDistractionSelect = { primaryDistraction = it },
                    onBack = { step = 2 },
                    onNext = { step = 4 }
                )
                4 -> MascotAndBedtimeStep(
                    mascotName = mascotName,
                    bedtimeStartHour = bedtimeStartHour,
                    bedtimeEndHour = bedtimeEndHour,
                    enableBedtime = enableBedtime,
                    onMascotNameChange = { mascotName = it },
                    onBedtimeStartChange = { bedtimeStartHour = it },
                    onBedtimeEndChange = { bedtimeEndHour = it },
                    onEnableBedtimeChange = { enableBedtime = it },
                    onBack = { step = 3 },
                    onNext = { step = 5 }
                )
                5 -> PermissionsPrimingStep(
                    hasNotificationPermission = hasNotificationPermission,
                    hasVpnActive = hasVpnActive,
                    hasUsageAccess = hasUsageAccess,
                    onRequestNotifications = onRequestNotifications,
                    onRequestVpn = onRequestVpn,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onBack = { step = 4 },
                    onNext = { step = 6 }
                )
                else -> PrivacyWelcomeStep(
                    userName = userName,
                    mascotName = mascotName.ifBlank { "Winners" },
                    selectedTags = selectedTags,
                    dailyFocusMinutes = dailyFocusMinutes,
                    bedtimeStartHour = bedtimeStartHour,
                    bedtimeEndHour = bedtimeEndHour,
                    enableBedtime = enableBedtime,
                    onBack = { step = 5 },
                    onOpenPrivacy = { showPrivacySheet = true },
                    onFinish = ::finishFlow
                )
            }
        }
    }

    if (showPrivacySheet) {
        PrivacySummarySheet(onDismiss = { showPrivacySheet = false })
    }
}

@Composable
private fun IntroConstellationStep(
    onNext: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Pular", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(modifier = Modifier.weight(0.5f))

        // Badge editorial estilo Apple com a nova logo oficial do Runs
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (RunsTheme.colors.isDark) 0.16f else 0.10f),
            border = BorderStroke(0.8.dp, Color(0xFF00A2FF).copy(alpha = 0.40f))
        ) {
            Row(
                modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.runs_logo_blue),
                    contentDescription = "Logo oficial do Winners",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Text(
                    text = "Seu companheiro digital",
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.2.sp),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Constelação flutuante com halo luminoso atmosférico combinando com o novo ícone do Runs
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(286.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(250.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF38BDF8).copy(alpha = if (RunsTheme.colors.isDark) 0.24f else 0.20f),
                                Color(0xFF0A84FF).copy(alpha = if (RunsTheme.colors.isDark) 0.10f else 0.06f),
                                Color.Transparent
                            )
                        )
                    )
            )
            RunsMascot(
                emotion = MascotEmotion.CELEBRANDO,
                size = 84.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 20.dp, y = 12.dp)
            )
            RunsMascot(
                emotion = MascotEmotion.SUSPEITO,
                size = 76.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-18).dp, y = 16.dp)
            )
            RunsMascot(
                emotion = MascotEmotion.EMPOLGADO,
                size = 80.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 16.dp, y = (-16).dp)
            )
            RunsMascot(
                emotion = MascotEmotion.CURIOSO,
                size = 78.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-16).dp, y = (-12).dp)
            )
            // Runs protagonista no centro
            RunsMascot(
                emotion = MascotEmotion.FELIZ,
                size = 152.dp
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Winners",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 48.sp,
                letterSpacing = (-1.2).sp
            ),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Não é só um bloqueador.\nÉ seu companheiro digital que evolui com sua disciplina.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onNext,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (RunsTheme.colors.isDark) Color.White else Color(0xFF0B0D12),
                contentColor = if (RunsTheme.colors.isDark) Color(0xFF0B0D12) else Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("onboarding_continue_0")
        ) {
            Text(
                text = "Continuar",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun DashedPillGoalsStep(
    selectedTags: Set<String>,
    onToggleTag: (String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val isDark = RunsTheme.colors.isDark
    val onAtmosphere = if (isDark) Color.White else Color(0xFF0B1F38)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingStepTopBar(
            currentSegment = 2,
            totalSegments = 6,
            tint = onAtmosphere,
            activeColor = if (isDark) Color.White else Color(0xFF0B1F38),
            trackColor = onAtmosphere.copy(alpha = 0.18f),
            onBack = onBack
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Para que você",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = onAtmosphere,
            textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.Center) {
            Text(
                text = "quer usar",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = onAtmosphere,
                textDecoration = TextDecoration.Underline
            )
            Text(
                text = " o Winners?",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = onAtmosphere
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ONBOARDING_PILLS.forEach { (label, emotion) ->
                val selected = selectedTags.contains(label)
                DashedFocusPill(
                    label = label,
                    emotion = emotion,
                    selected = selected,
                    isDark = isDark,
                    onClick = { onToggleTag(label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onNext,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("onboarding_continue_2_pills")
        ) {
            Text(
                text = "Avançar",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun DashedFocusPill(
    label: String,
    emotion: MascotEmotion,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = when {
            selected && isDark -> Color(0x38FFFFFF)
            selected -> Color(0xEBFFFFFF)
            else -> Color.Transparent
        },
        label = "pill_bg"
    )
    val dashColor = if (isDark) Color(0x66FFFFFF) else Color(0x550B1F38)
    val textColor = when {
        selected && isDark -> Color.White
        selected -> Color(0xFF0B0D12)
        isDark -> Color(0xCCFFFFFF)
        else -> Color(0xFF1F3B5C)
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .drawBehind {
                if (!selected) {
                    drawRoundRect(
                        color = dashColor,
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        style = Stroke(
                            width = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f)
                        )
                    )
                }
            }
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag("onboarding_pill_$label"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RunsMascot(emotion = emotion, size = 34.dp)
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = textColor
            )
            Surface(
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else dashColor.copy(alpha = 0.25f),
                modifier = Modifier.size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (selected) Icons.Default.Remove else Icons.Default.Add,
                        contentDescription = if (selected) "Remover $label" else "Selecionar $label",
                        tint = if (selected) Color.White else textColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacyWelcomeStep(
    userName: String,
    mascotName: String,
    selectedTags: Set<String>,
    dailyFocusMinutes: Int,
    bedtimeStartHour: Int,
    bedtimeEndHour: Int,
    enableBedtime: Boolean,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onFinish: () -> Unit
) {
    val cleanUser = userName.trim()
    val mascotHandle = "@${mascotName.trim().lowercase().replace(" ", "")}"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingStepTopBar(
            currentSegment = 6,
            totalSegments = 6,
            onBack = onBack
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Bot Showcase Card estilo vidro (inspirado no card de companheiro Apple) com halo radial
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        MascotEmotion.CELEBRANDO.ringColor.copy(alpha = 0.48f),
                        RunsTheme.colors.border
                    )
                )
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MascotEmotion.CELEBRANDO.ringColor.copy(alpha = if (RunsTheme.colors.isDark) 0.22f else 0.14f),
                                Color.Transparent
                            ),
                            radius = 540f
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RunsMascot(emotion = MascotEmotion.CELEBRANDO, size = 110.dp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(mascotHandle, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = if (selectedTags.isEmpty()) "Companheiro local" else "${selectedTags.size} foco(s) selecionado(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(0.6.dp, RunsTheme.colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        PlanMiniStat("Foco/dia", "${dailyFocusMinutes}m")
                        PlanMiniStat(
                            "Sono",
                            if (enableBedtime) "%02dh–%02dh".format(bedtimeStartHour, bedtimeEndHour) else "Opcional"
                        )
                        PlanMiniStat("Modo", "Local")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = if (cleanUser.isNotBlank()) "Seu plano está pronto,\n$cleanUser" else "Privacidade em\nprimeiro lugar",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Tu manténs o controlo total sobre permissões, proteção e Escudo Visual IA.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(18.dp))

        InsetGroupedSection {
            PrivacyFeatureRow(
                icon = Icons.Outlined.Lock,
                title = "Offline-first com Room",
                subtitle = "Regras DNS, metas e hábitos ficam salvos localmente."
            )
            InsetDivider()
            PrivacyFeatureRow(
                icon = Icons.Outlined.Shield,
                title = "Proteção transparente",
                subtitle = "Permissões sob demanda. Sem monitoramento oculto."
            )
            InsetDivider()
            PrivacyFeatureRow(
                icon = Icons.Outlined.AutoAwesome,
                title = "Coach IA sob o teu comando",
                subtitle = "Mudanças sensíveis sempre pedem confirmação manual."
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Button(
            onClick = onFinish,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("onboarding_finish_button")
        ) {
            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Entrar no $mascotName",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }

        TextButton(onClick = onOpenPrivacy, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
                text = "Ler resumo de privacidade",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlanMiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PrivacyFeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
