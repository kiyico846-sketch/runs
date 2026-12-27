package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.components.RunsCard
import com.example.ui.components.RunsSymbols
import com.example.ui.components.StatusPill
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

    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
        isBusy = true
        val silent = GoogleAuthHelper.trySilentSignIn(context)
        isBusy = false
        if (silent != null) {
            onAuthenticated()
        }
    }

    val heroBrush = Brush.verticalGradient(
        colors = listOf(
            RunsTheme.colors.heroTop,
            RunsTheme.colors.heroMid,
            MaterialTheme.colorScheme.background
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .background(heroBrush)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 18.dp)
            ) {
                StatusPill(
                    label = "Winners 2.0 · Coach IA & Escudo Visual",
                    dotColor = Color.White,
                    containerColor = Color.White.copy(alpha = 0.16f)
                )
                Text(
                    text = "Winners",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
                Text(
                    text = "O teu escudo inteligente de foco, hábitos e proteção visual com IA integrada.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically { it / 8 }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(210.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        Color(0xFF38BDF8).copy(alpha = if (isDark) 0.28f else 0.22f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    RunsMascot(
                        emotion = if (isBusy) MascotEmotion.PENSANDO else MascotEmotion.FELIZ,
                        size = 166.dp,
                        showArmsAndLegs = true
                    )
                }
            }

            RunsCard(
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = RunsTheme.colors.borderStrong,
                contentPadding = PaddingValues(20.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = RunsSymbols.GuardHex,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Proteção contínua entre dispositivos",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Metas, listas imutáveis de bloqueio, link MCP e modo sono salvos na sua conta.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = RunsTheme.colors.dangerContainer,
                            border = BorderStroke(0.6.dp, RunsTheme.colors.danger.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = RunsTheme.colors.danger,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            haptics.confirm()
                            errorMessage = null
                            isBusy = true
                            scope.launch {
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
                                        errorMessage = res.message
                                    }
                                }
                            }
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Conectando sua conta...")
                        } else {
                            Icon(
                                imageVector = RunsSymbols.LinkRings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Entrar com Google",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onContinueWithoutAccount()
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, RunsTheme.colors.borderStrong),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("continue_without_account_button")
                    ) {
                        Text(
                            text = stringResource(R.string.auth_continue_without_account),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = stringResource(R.string.auth_local_mode_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}
