package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RunsTheme

private object BlockedTextToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) = Unit

    override fun hide() = Unit
}

private val HARD_CHALLENGE_PHRASES = listOf(
    "A disciplina silenciosa de hoje protege minha clareza mental contra impulsos momentâneos e distrações vazias.",
    "Escolho perseverar no propósito verdadeiro mesmo quando a facilidade imediata tenta desviar minha atenção.",
    "Cada minuto preservado longe de telas compulsivas fortalece minha autonomia e respeita meu descanso noturno.",
    "Renunciar à gratificação instantânea exige coragem constante, lucidez absoluta e compromisso com o amanhã.",
    "Não entrego minha concentração ao acaso; construo barreiras conscientes para honrar minhas metas essenciais.",
    "Quando o cansaço sugere atalhos fáceis, lembro que a constância diária vale mais do que promessas passageiras.",
    "Proteger meu tempo de sono e estudo é um ato firme de respeito próprio e responsabilidade duradoura.",
    "Desligar notificações e bloqueios sem necessidade real enfraquece a barreira que eu mesmo ergui com esforço.",
    "Minha mente merece silêncio produtivo, noites restauradoras e escolhas alinhadas ao que realmente importa.",
    "A verdadeira liberdade digital nasce da capacidade de dizer não ao excesso antes que ele domine a rotina.",
    "Sustentar bons hábitos nos dias difíceis transforma intenção abstrata em caráter sólido e confiável.",
    "Evito decisões impulsivas porque sei exatamente o custo invisível de interromper meu foco no meio do caminho.",
    "Prefiro atravessar o desconforto breve da espera do que lamentar horas perdidas em navegação automática.",
    "Cada obstáculo superado com paciência constrói uma mente menos ansiosa, mais presente e mais resiliente.",
    "O controle sobre minha atenção é um patrimônio precioso que não deve ser cedido por impulso passageiro.",
    "Respeitar limites definidos com lucidez garante manhãs lúcidas, trabalho profundo e tranquilidade genuína.",
    "Nenhuma distração efêmera compensa o peso de quebrar um combinado sério feito comigo mesmo.",
    "Ao digitar cada palavra com calma, reavalio se vale mesmo a pena reduzir uma camada crítica de proteção.",
    "Persistência tranquila supera entusiasmos curtos; protejo minhas noites e meu foco com rigor e serenidade.",
    "Quem governa os próprios impulsos noturnos acorda dono do próprio dia, sem dívida de sono nem arrependimento."
)

/**
 * Desafio rigoroso de 15 frases aleatórias longas com bloqueio explícito de colar texto,
 * menu de contexto e sugestões do teclado, exigido antes de desativar qualquer função crítica.
 */
@Composable
fun HardenedChallengeDialog(
    actionTitle: String,
    onCompleted: () -> Unit,
    onDismiss: () -> Unit
) {
    val phrases = remember { HARD_CHALLENGE_PHRASES.shuffled().take(15) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var typedText by remember { mutableStateOf("") }
    var pasteWarning by remember { mutableStateOf<String?>(null) }

    val total = phrases.size
    val targetPhrase = phrases[currentIndex]
    val isExactMatch = typedText == targetPhrase
    val haptics = rememberRunsHaptics()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Shield,
                contentDescription = null,
                tint = RunsTheme.colors.warning
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = actionTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Proteção crítica · Frase ${currentIndex + 1} de $total",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = RunsTheme.colors.warning
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(
                    progress = { (currentIndex.toFloat() / total.toFloat()).coerceIn(0.03f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = RunsTheme.colors.warning,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Text(
                    text = "Para desativar esta proteção, digite exatamente todas as $total frases aleatórias (colar texto está bloqueado):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(0.8.dp, RunsTheme.colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = targetPhrase,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 20.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                CompositionLocalProvider(LocalTextToolbar provides BlockedTextToolbar) {
                    OutlinedTextField(
                        value = typedText,
                        onValueChange = { next ->
                            val delta = next.length - typedText.length
                            if (delta > 2) {
                                pasteWarning = "Colar texto está bloqueado. Digite manualmente letra por letra."
                                haptics.reject()
                            } else {
                                typedText = next
                                pasteWarning = null
                            }
                        },
                        label = { Text("Digite a frase exatamente como acima") },
                        keyboardOptions = KeyboardOptions(
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Password
                        ),
                        isError = pasteWarning != null,
                        supportingText = {
                            when {
                                pasteWarning != null -> Text(pasteWarning!!, color = RunsTheme.colors.danger)
                                typedText.isNotEmpty() && !targetPhrase.startsWith(typedText) ->
                                    Text("Verifique acentos, pontuação e maiúsculas.", color = RunsTheme.colors.danger)
                                else -> Text(
                                    "${typedText.length}/${targetPhrase.length} caracteres",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hardened_challenge_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isExactMatch) {
                        haptics.confirm()
                        if (currentIndex + 1 >= total) {
                            onCompleted()
                        } else {
                            currentIndex += 1
                            typedText = ""
                            pasteWarning = null
                        }
                    }
                },
                enabled = isExactMatch,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hardened_challenge_confirm")
            ) {
                Text(if (currentIndex + 1 >= total) "Desativar (${total}/$total)" else "Próxima (${currentIndex + 1}/$total)")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptics.tick()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Manter proteção")
            }
        }
    )
}
