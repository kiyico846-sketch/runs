package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        subtitle = "Estes são os momentos em que o cérebro fica mais preso ao ciclo.",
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
        subtitle = "Vamos direcionar o teu Coach IA e a proteção para aqui.",
        options = listOf(
            "Redes & vídeos curtos" to "Reels, TikTok, Shorts e scroll infinito",
            "Conteúdo adulto" to "Bloquear tentações logo na origem",
            "Jogos ou apostas" to "Quebrar o impulso de voltar sempre",
            "Tudo um pouco" to "Distrações misturadas ao longo do dia"
        )
    ),
    DiagnosisQuestion(
        title = "O que mais queres recuperar primeiro?",
        subtitle = "É a tua bússola quando a vontade de ceder aparecer.",
        options = listOf(
            "Foco" to "Estudar, trabalhar e acabar o que começo",
            "Sono & energia" to "Acordar descansado e com mente limpa",
            "Paz mental" to "Menos ansiedade e comparação constante",
            "Tempo real" to "Estar presente com quem importa"
        )
    )
)

/**
 * Onboarding focado em consciência dos vícios digitais, diagnóstico real em 1 toque,
 * escolha de 1 entre 3 modos simples de proteção e micro-teste inicial de 20 segundos.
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

    // Respostas do diagnóstico rápido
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

    // Estado do micro-teste inicial de 20 segundos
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
        if (step == 1 && questionIndex > 0) {
            questionIndex -= 1
        } else {
            step -= 1
        }
    }

    val totalDots = 6
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
            MaterialTheme.colorScheme.background
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 540.dp)
                .padding(horizontal = 22.dp, vertical = 12.dp)
        ) {
            // Barra superior minimalista (Voltar + progresso)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            if (step == 1 && questionIndex > 0) questionIndex -= 1 else step -= 1
                        },
                        modifier = Modifier.testTag("onboarding_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }

                // Indicador compacto de passos
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(totalDots) { idx ->
                        val active = idx <= step
                        val width = if (idx == step) 22.dp else 7.dp
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(6.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                )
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
                            text = "Saltar",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Conteúdo animado por etapa
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(tween(280)) { it / 3 } + fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(220)) { -it / 4 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(tween(280)) { -it / 3 } + fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(180)))
                    }
                },
                modifier = Modifier.weight(1f),
                label = "onboarding_step"
            ) { currentStep ->
                when (currentStep) {
                    0 -> StepAwaken(
                        onStartTest = {
                            haptics.confirm()
                            questionIndex = 0
                            step = 1
                        },
                        onShowPrivacy = { showPrivacySheet = true }
                    )

                    1 -> StepDiagnosisQuiz(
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

                    2 -> StepDiagnosisResult(
                        diagnosis = diagnosis,
                        onContinue = {
                            haptics.confirm()
                            chosenPreset = diagnosis.recommendedPreset
                            presetInitializedFromDiagnosis = true
                            step = 3
                        }
                    )

                    3 -> StepStartingPoint(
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

                    4 -> StepMicroTest(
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

                    else -> StepCommitmentReady(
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

    if (showPrivacySheet) {
        PrivacySummarySheet(onDismiss = { showPrivacySheet = false })
    }
}

@Composable
private fun StepAwaken(
    onStartTest: () -> Unit,
    onShowPrivacy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 18.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            ) {
                Text(
                    text = "DESAFIO CONTRA O VÍCIO DIGITAL",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            RunsMascot(
                emotion = MascotEmotion.PENSANDO,
                size = 116.dp
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "O ecrã está a roubar o teu tempo real?",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 36.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Não é falta de força de vontade — as apps são desenhadas para te prender. Em 1 minuto descobres o teu nível de vício e montas o teu escudo.",
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = RunsTheme.colors.warning.copy(alpha = 0.16f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "45d",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = RunsTheme.colors.warning
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "3 horas por dia no telemóvel",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Somam mais de 45 dias inteiros por ano perdidos em scroll automático.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = onStartTest,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("onboarding_start_test_button")
            ) {
                Text(
                    text = "Descobrir o meu nível (1 min)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(
                onClick = onShowPrivacy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("onboarding_privacy_link")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "As tuas respostas ficam privadas no dispositivo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StepDiagnosisQuiz(
    questionIndex: Int,
    selectedOption: Int,
    onSelectOption: (Int) -> Unit
) {
    val question = DIAGNOSIS_QUESTIONS[questionIndex]
    val progress by animateFloatAsState(
        targetValue = (questionIndex + 1).toFloat() / DIAGNOSIS_QUESTIONS.size.toFloat(),
        animationSpec = tween(300),
        label = "quiz_progress"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DIAGNÓSTICO RÁPIDO",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${questionIndex + 1} de ${DIAGNOSIS_QUESTIONS.size}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )

        Spacer(modifier = Modifier.height(28.dp))

        AnimatedContent(
            targetState = questionIndex,
            transitionSpec = {
                (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(180)) { -it / 4 } + fadeOut(tween(150)))
            },
            label = "quiz_question"
        ) { idx ->
            val q = DIAGNOSIS_QUESTIONS[idx]
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = q.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 32.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = q.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(24.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    q.options.forEachIndexed { optionIdx, (label, detail) ->
                        val isSelected = selectedOption == optionIdx && idx == questionIndex
                        val borderColor by animateColorAsState(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            label = "opt_border"
                        )
                        val containerColor by animateColorAsState(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.surface,
                            label = "opt_bg"
                        )

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = containerColor,
                            border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .clip(RoundedCornerShape(20.dp))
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
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StepDiagnosisResult(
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
    val animatedScore by animateFloatAsState(
        targetValue = diagnosis.score / 100f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "score_anim"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            RunsMascot(emotion = mascotEmotion, size = 86.dp)

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "NÍVEL ${diagnosis.level.labelPt.uppercase()} • ${diagnosis.score}/100",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    ),
                    color = accent,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = diagnosis.level.headlinePt,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 32.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = diagnosis.level.advicePt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Barra de intensidade do hábito
            LinearProgressIndicator(
                progress = { animatedScore },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 2 cartões de impacto real
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ImpactStatCard(
                    value = "${diagnosis.wastedDaysPerYear} dias",
                    label = "perdidos por ano",
                    sublabel = "A cerca de ${AddictionDiagnosisCalculator.formatDailyHoursPt(diagnosis.estimatedDailyHours)}/dia",
                    accentColor = accent,
                    modifier = Modifier.weight(1f)
                )
                ImpactStatCard(
                    value = "+${diagnosis.recoverableHoursPerMonth}h",
                    label = "recuperáveis/mês",
                    sublabel = "Para ${diagnosis.desiredReward.lowercase()}",
                    accentColor = RunsTheme.colors.success,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Gatilho principal: ${diagnosis.mainTrigger} • Meta inicial sugerida: ${diagnosis.suggestedDailyFocusMin} min/dia",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, bottom = 10.dp)
        ) {
            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("onboarding_result_continue_button")
            ) {
                Text(
                    text = "Escolher o meu escudo",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun ImpactStatCard(
    value: String,
    label: String,
    sublabel: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = accentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = sublabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StepStartingPoint(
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
        Column(modifier = Modifier.padding(top = 6.dp)) {
            Text(
                text = "O teu ponto de partida",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Escolhe um modo simples — podes mudar ou afinar detalhes quando quiseres.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(18.dp))

            OutlinedTextField(
                value = userName,
                onValueChange = onUserNameChange,
                label = { Text("Como te posso chamar? (opcional)") },
                placeholder = { Text("Ex.: Tiago") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_name_input")
            )

            Spacer(modifier = Modifier.height(18.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProtectionPreset.entries.forEach { preset ->
                    val selected = chosenPreset == preset
                    val recommended = recommendedPreset == preset
                    val borderColor = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surface

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = bgColor,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onSelectPreset(preset) }
                            .testTag("onboarding_preset_${preset.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = preset.labelPt,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (recommended) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "Para ti",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = preset.shortSubtitlePt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectPreset(preset) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bedtime,
                        contentDescription = null,
                        tint = RunsTheme.colors.coach
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Descanso noturno (23h–07h)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Lembra-te de desligar o ecrã de madrugada",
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, bottom = 10.dp)
        ) {
            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("onboarding_plan_continue_button")
            ) {
                Text(
                    text = "Fazer micro-teste de foco (20s)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun StepMicroTest(
    secondsLeft: Int,
    started: Boolean,
    completed: Boolean,
    onStart: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = if (completed) 1f else (20 - secondsLeft) / 20f,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "micro_test_arc"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = if (completed) RunsTheme.colors.success else MaterialTheme.colorScheme.primary

    // Ciclo calmo de respiração (inspira 4s / expira 4s)
    val phaseText = when {
        completed -> "Conseguiste!"
        !started -> "Pronto?"
        (20 - secondsLeft) % 8 < 4 -> "Inspira fundo..."
        else -> "Expira devagar..."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SelfImprovement,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "PRIMEIRA VITÓRIA • 20 SEGUNDOS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = if (completed) "Acabaste de quebrar o impulso." else "Solta o scroll por 20 segundos.",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (completed) {
                    "É assim que se começa: pequenas pausas conscientes devolvem-te o controlo."
                } else {
                    "Fica aqui sem abrir nenhuma app. Sempre que sentires vontade de ceder, o teu Coach ajuda-te assim."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(34.dp))

            Box(
                modifier = Modifier.size(210.dp),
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
                        color = primaryColor,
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
                        RunsMascot(emotion = MascotEmotion.CELEBRANDO, size = 84.dp)
                    } else {
                        Text(
                            text = "${secondsLeft}s",
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = phaseText,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = primaryColor
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                completed -> {
                    Button(
                        onClick = onContinue,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("onboarding_microtest_done_button")
                    ) {
                        Text(
                            text = "Continuar para o meu plano",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                !started -> {
                    Button(
                        onClick = onStart,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("onboarding_microtest_start_button")
                    ) {
                        Text(
                            text = "Iniciar 20 segundos agora",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    TextButton(
                        onClick = onSkip,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_microtest_skip_button")
                    ) {
                        Text("Fazer depois", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    OutlinedButton(
                        onClick = onSkip,
                        shape = RoundedCornerShape(18.dp),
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
}

@Composable
private fun StepCommitmentReady(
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
    val greeting = if (userName.isNotBlank()) "Tudo pronto, $userName." else "O teu plano está pronto."
    val needsVpn = chosenPreset.requiresVpn && !hasVpnActive
    val needsNotif = !hasNotificationPermission
    val needsUsage = !hasUsageAccess

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            RunsMascot(emotion = MascotEmotion.CELEBRANDO, size = 102.dp)

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = greeting,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Cada dia longe do scroll automático conta. Eu caminho contigo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SummaryRow("Nível detetado", "${diagnosis.level.labelPt} (${diagnosis.score}/100)")
                    SummaryRow("Modo de proteção", chosenPreset.labelPt)
                    SummaryRow("Meta diária de foco", "${diagnosis.suggestedDailyFocusMin} min")
                    SummaryRow("Descanso noturno", if (enableBedtime) "23h00 – 07h00" else "Desligado")
                    SummaryRow("Tempo recuperável", "+${diagnosis.recoverableHoursPerMonth}h por mês")
                }
            }

            if (needsVpn || needsNotif || needsUsage) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Passos opcionais (podes ativar depois em Proteção):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (needsVpn) {
                        QuickPermissionRow(
                            icon = Icons.Outlined.Shield,
                            label = "Ativar filtro protetor",
                            onClick = onRequestVpn,
                            testTag = "onboarding_perm_vpn"
                        )
                    }
                    if (needsNotif) {
                        QuickPermissionRow(
                            icon = Icons.Outlined.NotificationsActive,
                            label = "Permitir avisos gentis",
                            onClick = onRequestNotifications,
                            testTag = "onboarding_perm_notif"
                        )
                    }
                    if (needsUsage) {
                        QuickPermissionRow(
                            icon = Icons.Outlined.VerifiedUser,
                            label = "Ver tempo gasto por app",
                            onClick = onOpenUsageAccess,
                            testTag = "onboarding_perm_usage"
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, bottom = 10.dp)
        ) {
            Button(
                onClick = onFinish,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("onboarding_finish_button")
            ) {
                Text(
                    text = "Começar a minha mudança",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun QuickPermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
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
