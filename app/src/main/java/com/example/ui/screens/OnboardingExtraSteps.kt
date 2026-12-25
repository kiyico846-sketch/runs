package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.components.AppleSwitch
import com.example.ui.components.InsetDivider
import com.example.ui.components.InsetGroupedSection
import com.example.ui.components.OnboardingProgressBar
import com.example.ui.components.rememberPressScale
import com.example.ui.components.rememberRunsHaptics
import com.example.ui.theme.RunsTheme
import kotlin.math.roundToInt

private val FOCUS_PRESETS = listOf(30 to "30 min", 60 to "1h", 120 to "2h", 180 to "3h")

private val DISTRACTION_OPTIONS = listOf(
    "Redes sociais" to Icons.Outlined.Public,
    "Vídeos curtos" to Icons.Outlined.PlayCircleOutline,
    "Conteúdo adulto" to Icons.Outlined.Block,
    "Navegação sem rumo" to Icons.Outlined.ExploreOff
)

private val PLAYGROUND_EMOTIONS = listOf(
    MascotEmotion.FELIZ,
    MascotEmotion.CURIOSO,
    MascotEmotion.EMPOLGADO,
    MascotEmotion.CELEBRANDO,
    MascotEmotion.SUSPEITO,
    MascotEmotion.PENSANDO,
    MascotEmotion.DORMINDO
)

@Composable
internal fun OnboardingStepTopBar(
    currentSegment: Int,
    totalSegments: Int,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = tint.copy(alpha = 0.14f),
    onBack: () -> Unit,
    trailingLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    val haptics = rememberRunsHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = {
                haptics.tick()
                onBack()
            },
            modifier = Modifier.testTag("onboarding_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Voltar",
                tint = tint
            )
        }

        OnboardingProgressBar(
            currentSegment = currentSegment,
            totalSegments = totalSegments,
            activeColor = activeColor,
            trackColor = trackColor,
            modifier = Modifier.weight(1f)
        )

        if (trailingLabel != null && onTrailingClick != null) {
            TextButton(
                onClick = {
                    haptics.tap()
                    onTrailingClick()
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(trailingLabel, color = tint.copy(alpha = 0.78f))
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

/**
 * Etapa 2 (Nova): Saudação editorial limpa para descobrir o nome do usuário.
 */
@Composable
internal fun UserNameStep(
    userName: String,
    mascotName: String,
    onUserNameChange: (String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val haptics = rememberRunsHaptics()
    val hasName = userName.trim().isNotEmpty()
    val mood = if (hasName) MascotEmotion.FELIZ else MascotEmotion.CURIOSO

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingStepTopBar(
            currentSegment = 1,
            totalSegments = 6,
            onBack = onBack
        )

        Spacer(modifier = Modifier.height(22.dp))

        RunsMascot(
            emotion = mood,
            size = 132.dp,
            onTap = { haptics.tap() }
        )

        Spacer(modifier = Modifier.height(14.dp))

        AnimatedContent(
            targetState = if (hasName) "Prazer, ${userName.trim()}!" else "Como posso\nte chamar?",
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "username_title"
        ) { title ->
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Assim o $mascotName pode te acompanhar de um jeito mais pessoal no dia a dia.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        OutlinedTextField(
            value = userName,
            onValueChange = { if (it.length <= 30) onUserNameChange(it) },
            placeholder = { Text("Seu primeiro nome (opcional)") },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = {
                haptics.confirm()
                onNext()
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = RunsTheme.colors.borderStrong
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_username_input")
        )

        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                haptics.confirm()
                onNext()
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("onboarding_continue_1_name")
        ) {
            Text(
                text = if (hasName) "Continuar" else "Pular por enquanto",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

/**
 * Etapa 4 (Nova): Meta diária de foco com feedback háptico em ticks + principal gatilho de distração.
 */
@Composable
internal fun DailyFocusGoalStep(
    dailyFocusMinutes: Int,
    primaryDistraction: String,
    onMinutesChange: (Int) -> Unit,
    onDistractionSelect: (String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val haptics = rememberRunsHaptics()
    var lastHapticMin by remember { mutableIntStateOf(dailyFocusMinutes) }

    val formattedGoal = remember(dailyFocusMinutes) {
        val h = dailyFocusMinutes / 60
        val m = dailyFocusMinutes % 60
        when {
            h > 0 && m > 0 -> "${h}h ${m}min"
            h > 0 -> "${h}h"
            else -> "$m min"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingStepTopBar(
            currentSegment = 3,
            totalSegments = 6,
            onBack = onBack
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Qual sua meta\ndiária de foco?",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Ajuste no deslize e sinta os ticks táteis para definir um ritmo realista.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        // Cartão central Apple mostrando o tempo com tipografia tabular
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.8.dp, RunsTheme.colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = formattedGoal,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 46.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "de foco livre de distrações por dia",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                Slider(
                    value = dailyFocusMinutes.toFloat(),
                    onValueChange = { raw ->
                        val snapped = ((raw / 15f).roundToInt() * 15).coerceIn(15, 240)
                        if (snapped != lastHapticMin) {
                            lastHapticMin = snapped
                            haptics.tick()
                        }
                        onMinutesChange(snapped)
                    },
                    valueRange = 15f..240f,
                    steps = 14,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_focus_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FOCUS_PRESETS.forEach { (mins, label) ->
                        val selected = dailyFocusMinutes == mins
                        val bg by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            label = "focus_preset_$mins"
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = bg,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    haptics.tick()
                                    lastHapticMin = mins
                                    onMinutesChange(mins)
                                }
                                .testTag("onboarding_focus_preset_$mins")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "PRINCIPAL GATILHO DE DISTRAÇÃO",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, bottom = 8.dp)
        )

        InsetGroupedSection {
            DISTRACTION_OPTIONS.forEachIndexed { idx, (label, icon) ->
                if (idx > 0) InsetDivider()
                val selected = primaryDistraction == label
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable {
                            haptics.tick()
                            onDistractionSelect(if (selected) "" else label)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("onboarding_distraction_$idx"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (selected) "Selecionado" else "Selecionar $label",
                        tint = if (selected) MaterialTheme.colorScheme.primary else RunsTheme.colors.textTertiary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                haptics.confirm()
                onNext()
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("onboarding_continue_3_focus")
        ) {
            Text(
                text = "Avançar",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

/**
 * Etapa 5 (Nova): Nomear o mascote, testar emoções/formas com vibração háptica e definir horário de dormir.
 */
@Composable
internal fun MascotAndBedtimeStep(
    mascotName: String,
    bedtimeStartHour: Int,
    bedtimeEndHour: Int,
    enableBedtime: Boolean,
    onMascotNameChange: (String) -> Unit,
    onBedtimeStartChange: (Int) -> Unit,
    onBedtimeEndChange: (Int) -> Unit,
    onEnableBedtimeChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val haptics = rememberRunsHaptics()
    var previewEmotion by remember { mutableStateOf(MascotEmotion.FELIZ) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingStepTopBar(
            currentSegment = 4,
            totalSegments = 6,
            onBack = onBack
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Conheça seu\ncompanheiro",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Dê um nome, toque nas emoções e sinta a resposta háptica.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Palco interativo com halo luminoso suave reativo à emoção (estilo "Encontre seu dot")
        val stageHalo by animateColorAsState(
            targetValue = previewEmotion.ringColor,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "stage_halo"
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(180.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                stageHalo.copy(alpha = if (RunsTheme.colors.isDark) 0.28f else 0.18f),
                                Color.Transparent
                            )
                        )
                    )
            )
            RunsMascot(
                emotion = previewEmotion,
                size = 148.dp,
                onTap = {
                    val idx = (PLAYGROUND_EMOTIONS.indexOf(previewEmotion) + 1) % PLAYGROUND_EMOTIONS.size
                    previewEmotion = PLAYGROUND_EMOTIONS[idx]
                    haptics.confirm()
                }
            )
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = stageHalo.copy(alpha = 0.14f),
            border = BorderStroke(0.8.dp, stageHalo.copy(alpha = 0.40f))
        ) {
            Text(
                text = "${previewEmotion.labelPt} · ${previewEmotion.shapeLabelPt}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = stageHalo,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Seletor em miniaturas vivas inspirado no carrossel "Encontre seu dot"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PLAYGROUND_EMOTIONS.forEach { emo ->
                val selected = emo == previewEmotion
                val interaction = remember { MutableInteractionSource() }
                val scale = rememberPressScale(interaction, pressedScale = 0.90f)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (selected) {
                        emo.ringColor.copy(alpha = if (RunsTheme.colors.isDark) 0.20f else 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (selected) 1.8.dp else 0.8.dp,
                        color = if (selected) emo.ringColor else RunsTheme.colors.border
                    ),
                    modifier = Modifier
                        .widthIn(min = 74.dp)
                        .heightIn(min = 82.dp)
                        .scale(scale)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                previewEmotion = emo
                                when (emo) {
                                    MascotEmotion.CELEBRANDO, MascotEmotion.EMPOLGADO -> haptics.success()
                                    MascotEmotion.SUSPEITO -> haptics.reject()
                                    else -> haptics.tick()
                                }
                            }
                        )
                        .testTag("onboarding_emo_${emo.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RunsMascot(emotion = emo, size = 44.dp)
                        Text(
                            text = emo.labelPt,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = mascotName,
            onValueChange = { if (it.length <= 20) onMascotNameChange(it) },
            label = { Text("Nome do mascote") },
            placeholder = { Text("Runs") },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_mascot_name_input")
        )

        Spacer(modifier = Modifier.height(18.dp))

        InsetGroupedSection(title = "Horário de dormir") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Ativar modo sono", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "O mascote fica sonolento para lembrar você de descansar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AppleSwitch(
                    checked = enableBedtime,
                    onCheckedChange = {
                        onEnableBedtimeChange(it)
                        if (it) {
                            previewEmotion = MascotEmotion.DORMINDO
                        }
                    },
                    modifier = Modifier.testTag("onboarding_bedtime_switch")
                )
            }
            InsetDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HourStepper(
                    label = "Dormir",
                    hour = bedtimeStartHour,
                    onDecrement = {
                        haptics.tick()
                        onBedtimeStartChange((bedtimeStartHour + 23) % 24)
                    },
                    onIncrement = {
                        haptics.tick()
                        onBedtimeStartChange((bedtimeStartHour + 1) % 24)
                    },
                    testTagPrefix = "bedtime_start"
                )
                Icon(
                    imageVector = Icons.Outlined.Nightlight,
                    contentDescription = null,
                    tint = RunsTheme.colors.coach,
                    modifier = Modifier.size(20.dp)
                )
                HourStepper(
                    label = "Acordar",
                    hour = bedtimeEndHour,
                    onDecrement = {
                        haptics.tick()
                        onBedtimeEndChange((bedtimeEndHour + 23) % 24)
                    },
                    onIncrement = {
                        haptics.tick()
                        onBedtimeEndChange((bedtimeEndHour + 1) % 24)
                    },
                    testTagPrefix = "bedtime_end"
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Button(
            onClick = {
                haptics.confirm()
                onNext()
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("onboarding_continue_4_mascot")
        ) {
            Text(
                text = "Avançar",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun HourStepper(
    label: String,
    hour: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    testTagPrefix: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier.testTag("${testTagPrefix}_minus")
            ) {
                Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = "Diminuir $label")
            }
            Text(
                text = "%02d:00".format(hour),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(
                onClick = onIncrement,
                modifier = Modifier.testTag("${testTagPrefix}_plus")
            ) {
                Icon(Icons.Outlined.AddCircleOutline, contentDescription = "Aumentar $label")
            }
        }
    }
}

/**
 * Etapa 6 (Nova): Permissões opt-in transparentes com status real ao vivo.
 */
@Composable
internal fun PermissionsPrimingStep(
    hasNotificationPermission: Boolean,
    hasVpnActive: Boolean,
    hasUsageAccess: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestVpn: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val haptics = rememberRunsHaptics()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingStepTopBar(
            currentSegment = 5,
            totalSegments = 6,
            onBack = onBack,
            trailingLabel = "Pular",
            onTrailingClick = onNext
        )

        Spacer(modifier = Modifier.height(14.dp))

        RunsMascot(
            emotion = if (hasVpnActive) MascotEmotion.CELEBRANDO else MascotEmotion.OUVINDO,
            size = 96.dp
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Ative só o que\nfizer sentido",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Todas as permissões são opcionais e podem ser mudadas depois em Ajustes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        InsetGroupedSection(title = "Permissões do Android") {
            OnboardingPermissionRow(
                icon = Icons.Outlined.Notifications,
                title = "Notificações",
                subtitle = "Alertas de foco, sono e lembretes do mascote.",
                granted = hasNotificationPermission,
                onClick = {
                    haptics.tap()
                    onRequestNotifications()
                },
                tag = "onboarding_perm_notif"
            )
            InsetDivider()
            OnboardingPermissionRow(
                icon = Icons.Outlined.Shield,
                title = "VPN DNS local",
                subtitle = "Bloqueia domínios e conteúdo adulto direto no aparelho.",
                granted = hasVpnActive,
                onClick = {
                    haptics.confirm()
                    onRequestVpn()
                },
                tag = "onboarding_perm_vpn"
            )
            InsetDivider()
            OnboardingPermissionRow(
                icon = Icons.Outlined.QueryStats,
                title = "Acesso ao uso",
                subtitle = "Exibe tempo real por app para definir limites.",
                granted = hasUsageAccess,
                onClick = {
                    haptics.tap()
                    onOpenUsageAccess()
                },
                tag = "onboarding_perm_usage"
            )
        }

        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                haptics.confirm()
                onNext()
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("onboarding_continue_5_perms")
        ) {
            Text(
                text = "Ver meu plano",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun OnboardingPermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (granted) RunsTheme.colors.successContainer else MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (granted) Icons.Outlined.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) RunsTheme.colors.success else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (granted) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = RunsTheme.colors.successContainer
            ) {
                Text(
                    text = "Ativa",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                    color = RunsTheme.colors.success,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        } else {
            FilledTonalButton(
                onClick = onClick,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(tag)
            ) {
                Text("Ativar")
            }
        }
    }
}
