package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.RunsTheme
import com.example.update.AppUpdateInfo

/**
 * Pop-up modal elegante de nova versão disponível, usando a logo oficial azul do Runs
 * e abrindo o link seguro HTTPS via navegador externo (sem REQUEST_INSTALL_PACKAGES).
 */
@Composable
fun UpdateAvailableDialog(
    update: AppUpdateInfo,
    currentVersionName: String,
    onDownload: () -> Unit,
    onLater: () -> Unit,
    onIgnoreVersion: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Image(
                painter = painterResource(id = R.drawable.runs_logo_blue),
                contentDescription = "Logo do Runs",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Nova versão disponível",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(6.dp))
                StatusPill(
                    label = "v$currentVersionName → v${update.versionName}",
                    dotColor = RunsTheme.colors.success
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (update.isGitHubRelease) "Origem: GitHub Releases" else "Origem: Feed JSON HTTPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (update.notes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = update.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Melhorias gerais de estabilidade e proteção.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (update.isDirectApk) {
                        "O APK será baixado no app e preparado para instalar."
                    } else {
                        "O link será aberto no navegador seguro do sistema."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = RunsTheme.colors.textTertiary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDownload,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("update_download_button")
            ) {
                Icon(
                    imageVector = RunsSymbols.InstallPackage,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (update.isDirectApk) "Atualizar agora" else "Abrir download")
            }
        },
        dismissButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(
                    onClick = onLater,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("update_later_button")
                ) {
                    Text("Mais tarde")
                }
                TextButton(
                    onClick = onIgnoreVersion,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("update_ignore_button")
                ) {
                    Text(
                        text = "Ignorar v${update.versionName}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    )
}
