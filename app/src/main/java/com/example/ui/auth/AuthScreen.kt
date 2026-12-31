package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.RunsApplication
import com.example.data.local.RunsPreferences
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.components.PrivacySummarySheet
import com.example.ui.components.StatusPill
import com.example.ui.components.TermsAndConditionsSheet
import com.example.ui.components.rememberRunsHaptics
import com.example.ui.theme.RunsTheme
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    onAuthenticated: () -> Unit,
    onContinueWithoutAccount: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberRunsHaptics()
    val isDark = RunsTheme.colors.isDark
    val app = remember(context) { context.applicationContext as RunsApplication }
    val currentTermsVersion = RunsPreferences.CURRENT_TERMS_VERSION

    var isBusy by remember { mutableStateOf(false) }
    var errorTitle by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }
    var termsAccepted by remember { mutableStateOf(false) }
    var showTermsSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }

    fun showError(title: String, message: String) {
        errorTitle = title
        errorMessage = message
    }

    fun clearError() {
        errorTitle = null
        errorMessage = null
    }

    LaunchedEffect(Unit) {
        visible = true
        val (savedVersion, _) = app.preferences.getTermsAcceptedSnapshot()
        val alreadyAccepted = savedVersion == currentTermsVersion
        termsAccepted = alreadyAccepted
        if (alreadyAccepted) {
            isBusy = true
            val silent = GoogleAuthHelper.trySilentSignIn(context)
            isBusy = false
            if (silent != null) {
                onAuthenticated()
            }
        }
    }

    val mascotPeekFraction by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessLow
        ),
        label = "auth_mascot_peek"
    )

    val heroTop = RunsTheme.colors.heroTop
    val heroMid = RunsTheme.colors.heroMid
    val skyAccent = RunsTheme.colors.skyAccent
    val cardSurface = MaterialTheme.colorScheme.surface
    val cardBorder = if (isDark) RunsTheme.colors.borderStrong else Color.White.copy(alpha = 0.85f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to heroTop,
                        0.48f to heroMid,
                        1.0f to if (isDark) MaterialTheme.colorScheme.background else Color(0xFF2B8DFF)
                    )
                )
            )
    ) {
        val compactHeight = maxHeight < 680.dp
        val mascotSize = when {
            maxWidth >= 600.dp -> 310.dp
            compactHeight -> 235.dp
            else -> 284.dp
        }
        val peekOverlap = if (compactHeight) 64.dp else 82.dp

        // Fundo vibrante com formas orgânicas e anéis orbitais suaves
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            val w = size.width
            val h = size.height
            val orbCenter = Offset(x = w * 0.5f, y = h * 0.36f)

            // Brilho radial suave atrás do mascote
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.16f else 0.30f),
                        skyAccent.copy(alpha = if (isDark) 0.14f else 0.22f),
                        Color.Transparent
                    ),
                    center = orbCenter,
                    radius = w * 0.65f
                ),
                radius = w * 0.65f,
                center = orbCenter
            )

            // Anéis orbitais delicados (referência 1)
            val ringStroke = Stroke(width = 1.4.dp.toPx())
            listOf(0.30f, 0.44f, 0.58f).forEachIndexed { idx, factor ->
                drawCircle(
                    color = Color.White.copy(alpha = (0.20f - idx * 0.05f).coerceAtLeast(0.05f)),
                    radius = w * factor,
                    center = orbCenter,
                    style = ringStroke
                )
            }

            // Formas circulares lúdicas no topo e laterais (referência 2)
            drawCircle(
                color = Color.White.copy(alpha = if (isDark) 0.08f else 0.16f),
                radius = w * 0.28f,
                center = Offset(x = w * 0.10f, y = h * 0.06f)
            )
            drawCircle(
                color = skyAccent.copy(alpha = if (isDark) 0.18f else 0.28f),
                radius = w * 0.18f,
                center = Offset(x = w * 0.92f, y = h * 0.17f)
            )
            drawCircle(
                color = Color.White.copy(alpha = if (isDark) 0.07f else 0.18f),
                radius = w * 0.065f,
                center = Offset(x = w * 0.72f, y = h * 0.09f)
            )
            drawCircle(
                color = Color(0xFF0A2463).copy(alpha = if (isDark) 0.28f else 0.14f),
                radius = w * 0.11f,
                center = Offset(x = w * 0.18f, y = h * 0.28f)
            )
        }

        // Camada principal: selo no topo + mascote gigante a espreitar atrás do cartão inferior
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(if (compactHeight) 14.dp else 22.dp))

            AnimatedVisibility(
                visible = visible && errorMessage == null,
                enter = fadeIn(tween(320)) + slideInVertically { -it / 2 },
                exit = fadeOut(tween(180))
            ) {
                StatusPill(
                    label = "Winners $currentTermsVersion · Foco & IA",
                    dotColor = Color.White,
                    containerColor = Color.White.copy(alpha = if (isDark) 0.16f else 0.22f)
                )
            }

            // Espaço flexível com o mascote gigante encostado e parcialmente oculto pelo cartão
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .offset(y = peekOverlap)
                        .graphicsLayer {
                            translationY = mascotPeekFraction * size.height * 0.45f
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(mascotSize * 0.31f),
                        color = Color.White,
                        border = BorderStroke(
                            width = if (isDark) 2.5.dp else 4.dp,
                            color = Color.White.copy(alpha = if (isDark) 0.88f else 0.96f)
                        ),
                        shadowElevation = if (isDark) 8.dp else 18.dp
                    ) {
                        Box(
                            modifier = Modifier.padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            RunsMascot(
                                emotion = if (isBusy) MascotEmotion.PENSANDO else MascotEmotion.FELIZ,
                                size = mascotSize,
                                showArmsAndLegs = false
                            )
                        }
                    }
                }
            }

            // Cartão inferior arredondado em primeiro plano (sobreposto à base do mascote)
            Surface(
                shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
                color = cardSurface,
                border = BorderStroke(if (isDark) 0.8.dp else 1.dp, cardBorder),
                shadowElevation = if (isDark) 0.dp else 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(
                            start = 24.dp,
                            end = 24.dp,
                            top = if (compactHeight) 22.dp else 26.dp,
                            bottom = if (compactHeight) 16.dp else 22.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (compactHeight) 10.dp else 12.dp)
                ) {
                    // Cabeçalho compacto com a logo do Winners
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.runs_logo_blue),
                                contentDescription = "Logo do Winners",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pronto para recuperar o foco?",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "Entra para sincronizar metas, hábitos e proteções. O diagnóstico de vícios fica só no teu aparelho.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Botão principal "Entrar com Google" com a logo colorida enviada pelo utilizador
                    val googleEnabled = !isBusy && termsAccepted
                    Surface(
                        onClick = {
                            if (!termsAccepted) {
                                showError(
                                    title = "Aceite necessário",
                                    message = "Marca a caixa de Termos e Privacidade abaixo para continuar."
                                )
                                return@Surface
                            }
                            haptics.confirm()
                            clearError()
                            isBusy = true
                            scope.launch {
                                app.preferences.setTermsAccepted(currentTermsVersion)
                                when (val res = GoogleAuthHelper.signInWithGoogle(context)) {
                                    is GoogleAuthOutcome.Success -> {
                                        isBusy = false
                                        onAuthenticated()
                                    }
                                    GoogleAuthOutcome.Cancelled -> {
                                        isBusy = false
                                    }
                                    is GoogleAuthOutcome.Error -> {
                                        isBusy = false
                                        showError(
                                            title = "Falha ao entrar com Google",
                                            message = res.message
                                        )
                                    }
                                }
                            }
                        },
                        enabled = googleEnabled,
                        shape = RoundedCornerShape(999.dp),
                        color = when {
                            isDark && googleEnabled -> Color.White
                            isDark -> Color.White.copy(alpha = 0.14f)
                            googleEnabled -> Color.White
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            width = if (isDark) 0.dp else 1.dp,
                            color = when {
                                isDark -> Color.Transparent
                                googleEnabled -> RunsTheme.colors.borderStrong
                                else -> RunsTheme.colors.border
                            }
                        ),
                        shadowElevation = if (googleEnabled && !isDark) 4.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.2.dp,
                                    color = if (isDark) Color.White else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "A ligar a tua conta...",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isDark) Color.White.copy(alpha = 0.9f) else Color(0xFF090D16)
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_google_g_logo),
                                    contentDescription = "Logo da Google",
                                    contentScale = ContentScale.Fit,
                                    alpha = if (googleEnabled) 1f else 0.45f,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Entrar com Google",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.5.sp
                                    ),
                                    color = when {
                                        googleEnabled -> Color(0xFF090D16)
                                        isDark -> Color.White.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }

                    // Botão secundário limpo: Continuar sem conta (modo local)
                    val guestEnabled = !isBusy && termsAccepted
                    Surface(
                        onClick = {
                            if (!termsAccepted) {
                                showError(
                                    title = "Aceite necessário",
                                    message = "Marca a caixa de Termos e Privacidade abaixo para continuar."
                                )
                                return@Surface
                            }
                            haptics.tick()
                            clearError()
                            scope.launch {
                                app.preferences.setTermsAccepted(currentTermsVersion)
                                onContinueWithoutAccount()
                            }
                        },
                        enabled = guestEnabled,
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = if (guestEnabled) 0.72f else 0.36f
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("continue_without_account_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.auth_continue_without_account),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (guestEnabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }

                    // Caixa obrigatória compacta de Termos e Privacidade dentro do cartão
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = termsAccepted,
                            onCheckedChange = { checked ->
                                haptics.tick()
                                termsAccepted = checked
                                if (checked) clearError()
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("auth_terms_checkbox")
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Aceito v$currentTermsVersion:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Termos",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable(role = Role.Button) { showTermsSheet = true }
                                    .padding(horizontal = 4.dp)
                                    .testTag("auth_open_terms_button")
                            )
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Privacidade",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable(role = Role.Button) { showPrivacySheet = true }
                                    .padding(horizontal = 4.dp)
                                    .testTag("auth_open_privacy_button")
                            )
                        }
                    }
                }
            }
        }

        // Aviso flutuante de erro no topo (inspirado na referência 1)
        AnimatedVisibility(
            visible = !errorMessage.isNullOrBlank(),
            enter = slideInVertically(
                initialOffsetY = { -it - 40 },
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(targetOffsetY = { -it - 40 }) + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(10f)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 520.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isDark) RunsTheme.colors.danger else Color(0xFFEA4335),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(12.dp, RoundedCornerShape(20.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = ::clearError
                    )
                    .testTag("auth_error_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = errorTitle.orEmpty().ifBlank { "Algo correu mal" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = ::clearError,
                        modifier = Modifier.testTag("auth_error_dismiss_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Fechar aviso",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTermsSheet) {
        TermsAndConditionsSheet(
            acceptedVersion = if (termsAccepted) currentTermsVersion else "",
            onAccept = {
                termsAccepted = true
                clearError()
            },
            onDismiss = { showTermsSheet = false }
        )
    }

    if (showPrivacySheet) {
        PrivacySummarySheet(
            onDismiss = { showPrivacySheet = false }
        )
    }
}
