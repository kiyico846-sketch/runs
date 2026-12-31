package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.guardian.AddictionDiagnosisCalculator
import com.example.guardian.AddictionDiagnosisInput
import com.example.guardian.AddictionDiagnosisResult
import com.example.guardian.AddictionLevel
import com.example.guardian.ProtectionPreset
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.components.Ios27AmbientOrbBackdrop
import com.example.ui.components.Ios27FrostedMetricTile
import com.example.ui.components.Ios27GlassCard
import com.example.ui.components.Ios27IridescentProgressBar
import com.example.ui.components.PrivacySummarySheet
import com.example.ui.components.rememberRunsHaptics
import com.example.ui.theme.RunsTheme
import kotlinx.coroutines.delay

private data class DiagnosisQuestion(
    val title: String,
    val subtitle: String,
    val options: List<Pair<String, String>>
)

private val DIAGNOSIS_QUESTIONS = listOf(
    DiagnosisQuestion(
        title = "Quanto tempo perdes por dia no ecrã sem querer?",
        subtitle = "Soma redes sociais, vídeos curtos, jogos ou navegação sem destino.",
        options = listOf(
            "Menos de 2 horas" to "Uso relativamente leve",
            "2 a 4 horas" to "Começa a pesar no dia",
            "4 a 6 horas" to "Quase um turno inteiro",
            "Mais de 6 horas" to "O telemóvel domina a rotina"
        )
    ),
    DiagnosisQuestion(
        title = "Pegas no telemóvel ao acordar ou de madrugada?",
        subtitle = "São os momentos em que o cérebro fica mais preso ao ciclo.",
        options = listOf(
            "Quase nunca" to "Durmo e acordo em paz",
            "Às vezes" to "Acontece alguns dias por semana",
            "Frequentemente" to "Quase sempre antes de dormir",
            "Todos os dias" to "É o primeiro e último gesto do dia"
        )
    ),
    DiagnosisQuestion(
        title = "Prometes parar mas continuas a deslizar?",
        subtitle = "Sem culpa — só para percebermos a força do hábito.",
        options = listOf(
            "Raramente" to "Paro quando decido parar",
            "De vez em quando" to "Às vezes perco 20 a 30 min",
            "Muitas vezes" to "Fecho a app e volto a abrir",
            "Quase sempre" to "Sinto que já não controlo bem"
        )
    ),
    DiagnosisQuestion(
        title = "Qual é o teu maior gatilho hoje?",
        subtitle = "Vamos direcionar o teu Coach IA e o escudo para aqui.",
        options = listOf(
            "Redes & vídeos curtos" to "Reels, TikTok, Shorts e scroll infinito",
            "Conteúdo adulto" to "Bloquear tentações logo na origem",
            "Jogos ou apostas" to "Quebrar o impulso de voltar sempre",
            "Tudo um pouco" to "Distrações misturadas ao longo do dia"
        )
    ),
    DiagnosisQuestion(
        title = "O que mais queres recuperar primeiro?",
        subtitle = "A tua bússola quando a vontade de ceder aparecer.",
        options = listOf(
            "Foco" to "Estudar, trabalhar e acabar o que começo",
            "Sono & energia" to "Acordar descansado e com mente limpa",
            "Paz mental" to "Menos ansiedade e comparação constante",
            "Tempo real" to "Estar presente com quem importa"
        )
    )
)

/**
 * Onboarding iOS 27 Liquid Glass:
 * fundo orbital atmosférico, cartão central flutuante de pré-visualização em cada etapa,
 * tipografia editorial SpaceGrotesk à esquerda e CTA pílula de alto contraste.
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
        enableBedtime: Boolean,
        diagnosis: AddictionDiagnosisResult,
        chosenPreset: ProtectionPreset
    ) -> Unit
) {
    val haptics = rememberRunsHaptics()
    var step by remember { mutableIntStateOf(0) }
    var questionIndex by remember { mutableIntStateOf(0) }

    var dailyHoursChoice by remember { mutableIntStateOf(1) }
    var wakeOrNightChoice by remember { mutableIntStateOf(2) }
    var lossOfControlChoice by remember { mutableIntStateOf(2) }
    var triggerChoice by remember { mutableIntStateOf(0) }
    var rewardChoice by remember { mutableIntStateOf(0) }

    var userName by remember { mutableStateOf(initialUserName) }
    var chosenPreset by remember { mutableStateOf(ProtectionPreset.EQUILIBRADO) }
    var presetInitializedFromDiagnosis by remember { mutableStateOf(false) }
    var enableBedtime by remember { mutableStateOf(true) }
    var showPrivacySheet by remember { mutableStateOf(false) }

    val triggerOptions = DIAGNOSIS_QUESTIONS[3].options
    val rewardOptions = DIAGNOSIS_QUESTIONS[4].options

    val diagnosis = remember(dailyHoursChoice, wakeOrNightChoice, lossOfControlChoice, triggerChoice, rewardChoice) {
        AddictionDiagnosisCalculator.evaluate(
            AddictionDiagnosisInput(
                dailyHoursChoice = dailyHoursChoice,
                wakeOrNightChoice = wakeOrNightChoice,
                lossOfControlChoice = lossOfControlChoice,
                mainTrigger = triggerOptions[triggerChoice].first,
                desiredReward = rewardOptions[rewardChoice].first
            )
        )
    }

    LaunchedEffect(step, diagnosis.recommendedPreset) {
        if (step == 2 && !presetInitializedFromDiagnosis) {
            chosenPreset = diagnosis.recommendedPreset
            presetInitializedFromDiagnosis = true
        }
    }

    var testStarted by remember { mutableStateOf(false) }
    var testCompleted by remember { mutableStateOf(false) }
    var testSecondsLeft by remember { mutableIntStateOf(20) }

    LaunchedEffect(step, testStarted, testCompleted) {
        if (step == 4 && testStarted && !testCompleted) {
            while (testSecondsLeft > 0) {
                delay(1000L)
                testSecondsLeft -= 1
            }
            testCompleted = true
            haptics.success()
        }
    }

    fun finishOnboarding() {
        val tags = buildSet {
            addAll(initialTags)
            add(diagnosis.desiredReward)
            if (chosenPreset == ProtectionPreset.BLINDADO) add("Proteção digital")
            if (enableBedtime) add("Dormir melhor")
        }
        onComplete(
            tags,
            userName.trim(),
            initialMascotName.ifBlank { "Winners" },
            diagnosis.suggestedDailyFocusMin.coerceAtLeast(if (initialDailyFocusMinutes >= 15) 30 else 30),
            diagnosis.mainTrigger.ifBlank { initialPrimaryDistraction },
            23,
            7,
            enableBedtime,
            diagnosis,
            chosenPreset
        )
    }

    BackHandler(enabled = step > 0) {
        if (step == 1 && questionIndex > 0) questionIndex -= 1 else step -= 1
    }

    val orbPrimary = when (step) {
        2 -> when (diagnosis.level) {
            AddictionLevel.LEVE -> RunsTheme.colors.success
            AddictionLevel.MODERADO -> RunsTheme.colors.warning
            AddictionLevel.ELEVADO, AddictionLevel.CRITICO -> RunsTheme.colors.danger
        }
        4 -> if (testCompleted) RunsTheme.colors.success else RunsTheme.colors.coach
        5 -> RunsTheme.colors.success
        else -> MaterialTheme.colorScheme.primary
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Ios27AmbientOrbBackdrop(
            primaryOrb = orbPrimary,
            secondaryOrb = RunsTheme.colors.coach,
            tertiaryOrb = RunsTheme.colors.skyAccent
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 22.dp, vertical = 10.dp)
            ) {
                // Topo limpo com botão circular de vidro + "Saltar"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (step > 0) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            border = BorderStroke(0.8.dp, RunsTheme.colors.border),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.tick()
                                    if (step == 1 && questionIndex > 0) questionIndex -= 1 else step -= 1
                                }
                                .testTag("onboarding_back_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Voltar",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            border = BorderStroke(0.8.dp, RunsTheme.colors.border)
                        ) {
                            Text(
                                text = "WINNERS 2.0.1",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (step < 5) {
                        TextButton(
                            onClick = {
                                haptics.tick()
                                finishOnboarding()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_skip_all_button")
                        ) {
                            Text(
                                text = "Saltar ›",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(48.dp))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInHorizontally(tween(300)) { it / 4 } + fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(tween(220)) { -it / 5 } + fadeOut(tween(180)))
                        } else {
                            (slideInHorizontally(tween(300)) { -it / 4 } + fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(tween(220)) { it / 5 } + fadeOut(tween(180)))
                        }
                    },
                    modifier = Modifier.weight(1f),
                    label = "onboarding_ios27_step"
                ) { currentStep ->
                    when (currentStep) {
                        0 -> StepAwakenIos27(
                            stepIndex = 0,
                            onStartTest = {
                                haptics.confirm()
                                questionIndex = 0
                                step = 1
                            },
                            onShowPrivacy = { showPrivacySheet = true }
                        )

                        1 -> StepDiagnosisQuizIos27(
                            questionIndex = questionIndex,
                            selectedOption = when (questionIndex) {
                                0 -> dailyHoursChoice
                                1 -> wakeOrNightChoice
                                2 -> lossOfControlChoice
                                3 -> triggerChoice
                                else -> rewardChoice
                            },
                            onSelectOption = { idx ->
                                haptics.tick()
                                when (questionIndex) {
                                    0 -> dailyHoursChoice = idx
                                    1 -> wakeOrNightChoice = idx
                                    2 -> lossOfControlChoice = idx
                                    3 -> triggerChoice = idx
                                    else -> rewardChoice = idx
                                }
                                if (questionIndex < DIAGNOSIS_QUESTIONS.lastIndex) {
                                    questionIndex += 1
                                } else {
                                    step = 2
                                }
                            }
                        )

                        2 -> StepDiagnosisResultIos27(
                            diagnosis = diagnosis,
                            onContinue = {
                                haptics.confirm()
                                chosenPreset = diagnosis.recommendedPreset
                                presetInitializedFromDiagnosis = true
                                step = 3
                            }
                        )

                        3 -> StepStartingPointIos27(
                            userName = userName,
                            onUserNameChange = { userName = it.take(36) },
                            chosenPreset = chosenPreset,
                            recommendedPreset = diagnosis.recommendedPreset,
                            onSelectPreset = {
                                haptics.tick()
                                chosenPreset = it
                            },
                            enableBedtime = enableBedtime,
                            onToggleBedtime = {
                                haptics.tick()
                                enableBedtime = it
                            },
                            onContinue = {
                                haptics.confirm()
                                testStarted = false
                                testCompleted = false
                                testSecondsLeft = 20
                                step = 4
                            }
                        )

                        4 -> StepMicroTestIos27(
                            secondsLeft = testSecondsLeft,
                            started = testStarted,
                            completed = testCompleted,
                            onStart = {
                                haptics.confirm()
                                testStarted = true
                            },
                            onSkip = {
                                haptics.tick()
                                step = 5
                            },
                            onContinue = {
                                haptics.success()
                                step = 5
                            }
                        )

                        else -> StepCommitmentReadyIos27(
                            userName = userName.trim(),
                            diagnosis = diagnosis,
                            chosenPreset = chosenPreset,
                            enableBedtime = enableBedtime,
                            hasNotificationPermission = hasNotificationPermission,
                            hasVpnActive = hasVpnActive,
                            hasUsageAccess = hasUsageAccess,
                            onRequestNotifications = onRequestNotifications,
                            onRequestVpn = onRequestVpn,
                            onOpenUsageAccess = onOpenUsageAccess,
                            onFinish = {
                                haptics.success()
                                finishOnboarding()
                            }
                        )
                    }
                }
            }
        }
    }

    if (showPrivacySheet) {
        PrivacySummarySheet(onDismiss = { showPrivacySheet = false })
    }
}

@Composable
private fun Ios27OnboardingDots(currentStep: Int, totalSteps: Int = 6) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(totalSteps) { idx ->
            val active = idx == currentStep
            val past = idx < currentStep
            Box(
                modifier = Modifier
                    .height(5.dp)
                    .width(if (active) 22.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            active -> MaterialTheme.colorScheme.onBackground
                            past -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        }
                    )
            )
        }
    }
}

@Composable
private fun Ios27ContrastPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = RunsTheme.colors.isDark
    Button(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isDark) Color.White else Color(0xFF0A0F1A),
            contentColor = if (isDark) Color(0xFF090D16) else Color.White
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun StepAwakenIos27(
    stepIndex: Int,
    onStartTest: () -> Unit,
    onShowPrivacy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Palco flutuante Liquid Glass (estilo Ref 14)
        Ios27GlassCard(
            cornerRadius = 32.dp,
            tintAccent = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
            contentPadding = PaddingValues(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(152.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                        RunsTheme.colors.coach.copy(alpha = 0.14f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    RunsMascot(emotion = MascotEmotion.PENSANDO, size = 112.dp)
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = CircleShape,
                    color = RunsTheme.colors.warning.copy(alpha = 0.16f),
                    border = BorderStroke(0.8.dp, RunsTheme.colors.warning.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "45 dias/ano",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = RunsTheme.colors.warning
                        )
                        Text(
                            text = "perdidos a 3h/dia no ecrã",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Bloco editorial alinhado à esquerda (Ref 14)
        Column(modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)) {
            Text(
                text = "Recupera o controlo\ndo teu tempo real.",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 31.sp,
                    lineHeight = 36.sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "As apps são desenhadas para te prender. Em 1 minuto descobres o teu nível de vício e ativas um escudo simples.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(18.dp))

            Ios27OnboardingDots(currentStep = stepIndex)

            Spacer(modifier = Modifier.height(20.dp))

            Ios27ContrastPillButton(
                text = "Continuar",
                onClick = onStartTest,
                modifier = Modifier.testTag("onboarding_start_test_button")
            )

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TextButton(
                    onClick = onShowPrivacy,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("onboarding_privacy_link")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Privado no teu dispositivo",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun StepDiagnosisQuizIos27(
    questionIndex: Int,
    selectedOption: Int,
    onSelectOption: (Int) -> Unit
) {
    val progress = (questionIndex + 1).toFloat() / DIAGNOSIS_QUESTIONS.size.toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DIAGNÓSTICO RÁPIDO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${questionIndex + 1}/${DIAGNOSIS_QUESTIONS.size}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Ios27IridescentProgressBar(
                progress = progress,
                startLabel = "Início",
                endLabel = "Resultado"
            )

            Spacer(modifier = Modifier.height(22.dp))

            AnimatedContent(
                targetState = questionIndex,
                transitionSpec = {
                    (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(180)) { -it / 4 } + fadeOut(tween(150)))
                },
                label = "quiz_q_ios27"
            ) { idx ->
                val q = DIAGNOSIS_QUESTIONS[idx]
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = q.title,
                        style = MaterialTheme.typography.headlineLarge.copy(lineHeight = 32.sp),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = q.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(22.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        q.options.forEachIndexed { optionIdx, (label, detail) ->
                            val isSelected = selectedOption == optionIdx && idx == questionIndex
                            val borderColor by animateColorAsState(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else RunsTheme.colors.border,
                                label = "opt_b"
                            )
                            val containerColor by animateColorAsState(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                label = "opt_c"
                            )

                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = containerColor,
                                border = BorderStroke(if (isSelected) 1.8.dp else 0.9.dp, borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 70.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable { onSelectOption(optionIdx) }
                                    .testTag("onboarding_quiz_q${idx}_opt$optionIdx")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "Selecionado",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.padding(top = 18.dp, bottom = 14.dp)) {
            Ios27OnboardingDots(currentStep = 1)
        }
    }
}

@Composable
private fun StepDiagnosisResultIos27(
    diagnosis: AddictionDiagnosisResult,
    onContinue: () -> Unit
) {
    val accent = when (diagnosis.level) {
        AddictionLevel.LEVE -> RunsTheme.colors.success
        AddictionLevel.MODERADO -> RunsTheme.colors.warning
        AddictionLevel.ELEVADO -> RunsTheme.colors.danger
        AddictionLevel.CRITICO -> MaterialTheme.colorScheme.error
    }
    val mascotEmotion = when (diagnosis.level) {
        AddictionLevel.LEVE -> MascotEmotion.FELIZ
        AddictionLevel.MODERADO -> MascotEmotion.CURIOSO
        AddictionLevel.ELEVADO -> MascotEmotion.SUSPEITO
        AddictionLevel.CRITICO -> MascotEmotion.ALERTA
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
            // Cartão principal iridescente com nota grande (Refs 2 e 4)
            Ios27GlassCard(
                cornerRadius = 30.dp,
                tintAccent = accent,
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                contentPadding = PaddingValues(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Surface(
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "NÍVEL ${diagnosis.level.labelPt.uppercase()}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${diagnosis.score}",
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 52.sp,
                                    lineHeight = 52.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "/100",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                            )
                        }
                    }
                    RunsMascot(emotion = mascotEmotion, size = 78.dp)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Ios27IridescentProgressBar(
                    progress = diagnosis.score / 100f,
                    startLabel = "Leve",
                    endLabel = "Crítico",
                    gradientColors = listOf(
                        RunsTheme.colors.success,
                        RunsTheme.colors.warning,
                        accent
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Ios27FrostedMetricTile(
                    icon = Icons.Outlined.Timer,
                    label = "Perdidos/ano",
                    value = "${diagnosis.wastedDaysPerYear}d",
                    subtitle = "${AddictionDiagnosisCalculator.formatDailyHoursPt(diagnosis.estimatedDailyHours)}/dia no ecrã",
                    accent = accent,
                    featuredWash = true,
                    modifier = Modifier.weight(1f)
                )
                Ios27FrostedMetricTile(
                    icon = Icons.Outlined.Bolt,
                    label = "Recuperáveis",
                    value = "+${diagnosis.recoverableHoursPerMonth}h",
                    subtitle = "por mês de vida real",
                    accent = RunsTheme.colors.success,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Column(modifier = Modifier.padding(top = 20.dp, bottom = 12.dp)) {
            Text(
                text = diagnosis.level.headlinePt,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = diagnosis.level.advicePt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Ios27OnboardingDots(currentStep = 2)
            Spacer(modifier = Modifier.height(18.dp))
            Ios27ContrastPillButton(
                text = "Escolher o meu escudo",
                onClick = onContinue,
                modifier = Modifier.testTag("onboarding_result_continue_button")
            )
        }
    }
}

@Composable
private fun StepStartingPointIos27(
    userName: String,
    onUserNameChange: (String) -> Unit,
    chosenPreset: ProtectionPreset,
    recommendedPreset: ProtectionPreset,
    onSelectPreset: (ProtectionPreset) -> Unit,
    enableBedtime: Boolean,
    onToggleBedtime: (Boolean) -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.padding(top = 4.dp)) {
            Text(
                text = "O teu ponto\nde partida",
                style = MaterialTheme.typography.displaySmall.copy(lineHeight = 35.sp),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Um modo simples agora — ajustável sempre que quiseres.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = userName,
                onValueChange = onUserNameChange,
                label = { Text("Como te posso chamar? (opcional)") },
                placeholder = { Text("Ex.: Tiago") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_name_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProtectionPreset.entries.forEach { preset ->
                    val selected = chosenPreset == preset
                    val recommended = recommendedPreset == preset
                    val accent = when (preset) {
                        ProtectionPreset.LEVE -> RunsTheme.colors.coach
                        ProtectionPreset.EQUILIBRADO -> MaterialTheme.colorScheme.primary
                        ProtectionPreset.BLINDADO -> RunsTheme.colors.success
                    }

                    Ios27GlassCard(
                        cornerRadius = 24.dp,
                        tintAccent = if (selected) accent else null,
                        containerColor = if (selected) MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { onSelectPreset(preset) }
                            .testTag("onboarding_preset_${preset.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = accent.copy(alpha = 0.16f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = preset.labelPt,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (recommended) {
                                        Surface(
                                            shape = CircleShape,
                                            color = accent.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "Para ti",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = accent,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = preset.shortSubtitlePt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectPreset(preset) },
                                colors = RadioButtonDefaults.colors(selectedColor = accent)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Ios27GlassCard(
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.Bedtime, contentDescription = null, tint = RunsTheme.colors.coach)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Descanso noturno (23h–07h)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Ajuda a desligar o ecrã de madrugada",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enableBedtime,
                        onCheckedChange = onToggleBedtime,
                        modifier = Modifier.testTag("onboarding_bedtime_switch")
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(top = 18.dp, bottom = 12.dp)) {
            Ios27OnboardingDots(currentStep = 3)
            Spacer(modifier = Modifier.height(16.dp))
            Ios27ContrastPillButton(
                text = "Fazer micro-teste de 20s",
                onClick = onContinue,
                modifier = Modifier.testTag("onboarding_plan_continue_button")
            )
        }
    }
}

@Composable
private fun StepMicroTestIos27(
    secondsLeft: Int,
    started: Boolean,
    completed: Boolean,
    onStart: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = if (completed) 1f else (20 - secondsLeft) / 20f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "micro_test_arc_ios27"
    )
    val pulseTransition = rememberInfiniteTransition(label = "breath_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath_scale"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val accentColor = if (completed) RunsTheme.colors.success else MaterialTheme.colorScheme.primary
    val phaseText = when {
        completed -> "Conseguiste!"
        !started -> "Toca abaixo para iniciar"
        (20 - secondsLeft) % 8 < 4 -> "Inspira fundo..."
        else -> "Expira devagar..."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        Ios27GlassCard(
            cornerRadius = 32.dp,
            tintAccent = accentColor,
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
            contentPadding = PaddingValues(26.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.SelfImprovement,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = accentColor
                        )
                        Text(
                            text = "PRIMEIRA VITÓRIA · 20S",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accentColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                val skyAccent = RunsTheme.colors.skyAccent
                val coachColor = RunsTheme.colors.coach
                Box(
                    modifier = Modifier
                        .size(214.dp)
                        .scale(if (started && !completed) pulseScale else 1f),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 14.dp.toPx()
                        val diameter = size.minDimension - strokeWidth
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(accentColor, skyAccent, coachColor, accentColor)
                            ),
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (completed) {
                            RunsMascot(emotion = MascotEmotion.CELEBRANDO, size = 86.dp)
                        } else {
                            Text(
                                text = "${secondsLeft}s",
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 48.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = phaseText,
                            style = MaterialTheme.typography.titleSmall,
                            color = accentColor,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(top = 22.dp, bottom = 10.dp)) {
            Text(
                text = if (completed) "Acabaste de quebrar\no impulso." else "Solta o scroll\npor 20 segundos.",
                style = MaterialTheme.typography.displaySmall.copy(lineHeight = 35.sp),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (completed) "Pequenas pausas conscientes devolvem-te o leme sempre que precisares."
                else "Fica aqui sem abrir nenhuma app. É assim que o Coach te ajuda a travar recaídas.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Ios27OnboardingDots(currentStep = 4)
            Spacer(modifier = Modifier.height(18.dp))

            when {
                completed -> Ios27ContrastPillButton(
                    text = "Ver o meu plano",
                    onClick = onContinue,
                    modifier = Modifier.testTag("onboarding_microtest_done_button")
                )
                !started -> {
                    Ios27ContrastPillButton(
                        text = "Iniciar 20 segundos",
                        onClick = onStart,
                        modifier = Modifier.testTag("onboarding_microtest_start_button")
                    )
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("onboarding_microtest_skip_button")
                        ) {
                            Text("Fazer depois", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                else -> OutlinedButton(
                    onClick = onSkip,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_microtest_skip_running_button")
                ) {
                    Text("Saltar e concluir")
                }
            }
        }
    }
}

@Composable
private fun StepCommitmentReadyIos27(
    userName: String,
    diagnosis: AddictionDiagnosisResult,
    chosenPreset: ProtectionPreset,
    enableBedtime: Boolean,
    hasNotificationPermission: Boolean,
    hasVpnActive: Boolean,
    hasUsageAccess: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestVpn: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onFinish: () -> Unit
) {
    val greeting = if (userName.isNotBlank()) "Tudo pronto,\n$userName." else "O teu plano\nestá pronto."
    val needsVpn = chosenPreset.requiresVpn && !hasVpnActive
    val needsNotif = !hasNotificationPermission
    val needsUsage = !hasUsageAccess

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
            Ios27GlassCard(
                cornerRadius = 30.dp,
                tintAccent = RunsTheme.colors.success,
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                contentPadding = PaddingValues(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "COMPROMISSO ATIVO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp
                            ),
                            color = RunsTheme.colors.success
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "+${diagnosis.recoverableHoursPerMonth}h/mês",
                            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "para ${diagnosis.desiredReward.lowercase()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RunsMascot(emotion = MascotEmotion.CELEBRANDO, size = 80.dp)
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = RunsTheme.colors.divider)
                Spacer(modifier = Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryRowIos27("Nível detetado", "${diagnosis.level.labelPt} (${diagnosis.score}/100)")
                    SummaryRowIos27("Modo escolhido", chosenPreset.labelPt)
                    SummaryRowIos27("Meta diária", "${diagnosis.suggestedDailyFocusMin} min de foco")
                    SummaryRowIos27("Descanso noturno", if (enableBedtime) "23h00 – 07h00" else "Desligado")
                }
            }

            if (needsVpn || needsNotif || needsUsage) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (needsVpn) {
                        QuickPermissionRowIos27(Icons.Outlined.Shield, "Ativar filtro protetor", onRequestVpn, "onboarding_perm_vpn")
                    }
                    if (needsNotif) {
                        QuickPermissionRowIos27(Icons.Outlined.NotificationsActive, "Permitir avisos gentis", onRequestNotifications, "onboarding_perm_notif")
                    }
                    if (needsUsage) {
                        QuickPermissionRowIos27(Icons.Outlined.VerifiedUser, "Ver tempo por app", onOpenUsageAccess, "onboarding_perm_usage")
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(top = 18.dp, bottom = 12.dp)) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.displaySmall.copy(lineHeight = 35.sp),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Cada dia longe do scroll automático conta.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Ios27OnboardingDots(currentStep = 5)
            Spacer(modifier = Modifier.height(18.dp))
            Ios27ContrastPillButton(
                text = "Começar a minha mudança",
                onClick = onFinish,
                modifier = Modifier.testTag("onboarding_finish_button")
            )
        }
    }
}

@Composable
private fun SummaryRowIos27(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun QuickPermissionRowIos27(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = BorderStroke(0.8.dp, RunsTheme.colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Ativar",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
