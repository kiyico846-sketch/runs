package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.RunsPreferences
import com.example.ui.theme.RunsTheme

/**
 * Folha modal iOS 27 dos Termos e Condições de Utilização do Winners.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermsAndConditionsSheet(
    onDismiss: () -> Unit,
    acceptedVersion: String = "",
    onAccept: (() -> Unit)? = null
) {
    val currentVersion = RunsPreferences.CURRENT_TERMS_VERSION
    val isAccepted = acceptedVersion == currentVersion
    val scrollState = rememberScrollState()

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Termos e Condições",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                StatusPill(
                    label = if (isAccepted) "Aceite · v$currentVersion" else "Versão $currentVersion",
                    dotColor = if (isAccepted) RunsTheme.colors.success else MaterialTheme.colorScheme.primary
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Ao utilizar o Winners, concordas com estas regras simples de utilização, transparência e responsabilidade. Última atualização: versão $currentVersion.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LegalSectionItem(
                    icon = Icons.Outlined.Gavel,
                    title = "1. Finalidade e uso responsável",
                    body = "O Winners é uma ferramenta pessoal de foco, bem-estar digital e bloqueio de distrações. Não substitui acompanhamento médico, psicológico ou terapêutico profissional."
                )
                LegalSectionItem(
                    icon = Icons.Outlined.Shield,
                    title = "2. Proteções e listas de bloqueio",
                    body = "Podes escolher modos de proteção (Leve, Equilibrado ou Blindado), definir PIN e adicionar regras personalizadas. O filtro de conteúdos adultos de sistema destina-se a apoiar o teu autocontrolo."
                )
                LegalSectionItem(
                    icon = Icons.Outlined.AccessibilityNew,
                    title = "3. Escudo Visual transparente",
                    body = "Quando ativado por ti no Android 11 ou superior, o Escudo Visual realiza verificações pontuais do ecrã em memória a cada 7 a 15 segundos via Acessibilidade, sem gravar vídeo nem guardar imagens. Apps bancárias, ecrãs seguros de palavras-passe e o próprio Winners são ignorados."
                )
                LegalSectionItem(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "4. Coach IA e limitações",
                    body = "O Coach IA gera recomendações automáticas com base nas tuas metas e hábitos. As respostas podem conter imprecisões e nunca deves partilhar palavras-passe, documentos ou dados financeiros no chat."
                )
                LegalSectionItem(
                    icon = Icons.Outlined.AccountCircle,
                    title = "5. Conta, sincronização e encerramento",
                    body = "Se entrares com Google, as tuas preferências, metas, hábitos, agendas e regras são sincronizadas na tua conta protegida. O diagnóstico inicial de vícios nunca é enviado para a nuvem. Podes terminar sessão ou usar o modo local a qualquer momento."
                )
                LegalSectionItem(
                    icon = Icons.Outlined.Lock,
                    title = "6. Segurança e atualizações",
                    body = "Alterações críticas exigem confirmação adicional e/ou PIN quando definido. Estes termos podem ser atualizados em novas versões da app, solicitando novo aceite quando relevante."
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (onAccept != null && !isAccepted) {
                Button(
                    onClick = {
                        onAccept()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("terms_accept_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Li e aceito os Termos")
                }
            } else {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("terms_close_button")
                ) {
                    Text("Fechar")
                }
            }
        }
    }
}

/**
 * Diálogo calmo de consentimento explícito para o Escudo Visual pontual (Android 11+).
 */
@Composable
fun VisualShieldDisclosureDialog(
    isAccessibilityEnabled: Boolean,
    intervalSeconds: Int,
    onConfirm: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(26.dp),
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.PrivacyTip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = "Escudo Visual sem gravação",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "No Android 11 ou superior, o Winners usa capturas pontuais via Acessibilidade em vez de gravação de ecrã.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(0.6.dp, RunsTheme.colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DisclosureBullet(
                            icon = Icons.Outlined.Timer,
                            text = "Verificação automática a cada ${intervalSeconds}s apenas quando o ecrã está ligado e desbloqueado."
                        )
                        DisclosureBullet(
                            icon = Icons.Outlined.VisibilityOff,
                            text = "Ignora bancos, janelas seguras de palavras-passe, Ajustes e o próprio Winners."
                        )
                        DisclosureBullet(
                            icon = Icons.Outlined.Lock,
                            text = "Cada imagem fica só em memória temporária, é fechada logo após a análise e nunca é guardada."
                        )
                    }
                }
                if (!isAccessibilityEnabled) {
                    Text(
                        text = "Primeiro precisas de ativar o serviço de Acessibilidade do Winners nas definições do Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = if (isAccessibilityEnabled) onConfirm else onOpenAccessibilitySettings,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("visual_shield_consent_confirm")
            ) {
                Text(if (isAccessibilityEnabled) "Ativar agora" else "Abrir Acessibilidade")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("visual_shield_consent_cancel")
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun LegalSectionItem(
    icon: ImageVector,
    title: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DisclosureBullet(icon: ImageVector, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
