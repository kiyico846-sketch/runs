package com.example.guardian

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainActivity
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.theme.MyApplicationTheme

/**
 * Escudo de Modo Sono: bloqueia aplicativos noturnos e de alto risco durante a janela de descanso,
 * liberando exclusivamente utilitários essenciais e de emergência.
 */
class SleepShieldActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val blockedAppName = intent.getStringExtra(EXTRA_BLOCKED_APP).orEmpty()
        val scheduleTitle = intent.getStringExtra(EXTRA_SCHEDULE_TITLE).orEmpty().ifBlank { "Modo Sono" }
        val scheduleWindow = intent.getStringExtra(EXTRA_SCHEDULE_WINDOW).orEmpty()

        setContent {
            MyApplicationTheme(darkTheme = true) {
                BackHandler(enabled = true) {
                    // Impede voltar diretamente ao aplicativo bloqueado durante o sono
                }
                SleepShieldScreen(
                    blockedAppName = blockedAppName,
                    scheduleTitle = scheduleTitle,
                    scheduleWindow = scheduleWindow,
                    onEmergencyDial = { openDialer() },
                    onOpenContacts = { openContacts() },
                    onOpenAlarm = { openAlarmClock() },
                    onOpenSms = { openSms() },
                    onGoHome = { goHomeLauncher() },
                    onReturnToRuns = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                        )
                        finish()
                    }
                )
            }
        }
    }

    private fun openDialer() {
        runCatching {
            startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun openContacts() {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun openAlarmClock() {
        val candidates = listOf(
            Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(AlarmClock.ACTION_SET_ALARM).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        candidates.firstOrNull { runCatching { startActivity(it) }.isSuccess }
    }

    private fun openSms() {
        val candidates = listOf(
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_MESSAGING)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Intent.ACTION_VIEW).apply {
                data = android.net.Uri.parse("sms:")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        candidates.firstOrNull { runCatching { startActivity(it) }.isSuccess }
    }

    private fun goHomeLauncher() {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        finish()
    }

    companion object {
        const val EXTRA_BLOCKED_APP = "extra_blocked_app"
        const val EXTRA_SCHEDULE_TITLE = "extra_schedule_title"
        const val EXTRA_SCHEDULE_WINDOW = "extra_schedule_window"

        fun launch(
            context: Context,
            blockedAppName: String,
            scheduleTitle: String,
            scheduleWindow: String
        ) {
            val intent = Intent(context, SleepShieldActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(EXTRA_BLOCKED_APP, blockedAppName)
                putExtra(EXTRA_SCHEDULE_TITLE, scheduleTitle)
                putExtra(EXTRA_SCHEDULE_WINDOW, scheduleWindow)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun SleepShieldScreen(
    blockedAppName: String,
    scheduleTitle: String,
    scheduleWindow: String,
    onEmergencyDial: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenAlarm: () -> Unit,
    onOpenSms: () -> Unit,
    onGoHome: () -> Unit,
    onReturnToRuns: () -> Unit
) {
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0A245E),
            Color(0xFF080B11),
            Color(0xFF06080D)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF7C7AFF).copy(alpha = 0.22f),
                border = BorderStroke(0.8.dp, Color(0xFF7C7AFF).copy(alpha = 0.50f))
            ) {
                Text(
                    text = if (scheduleWindow.isNotBlank()) "$scheduleTitle · $scheduleWindow" else scheduleTitle,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = Color(0xFFC8C7FF),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            RunsMascot(
                emotion = MascotEmotion.DORMINDO,
                size = 144.dp,
                showArmsAndLegs = false
            )

            Text(
                text = "Hora de descansar",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (blockedAppName.isNotBlank()) {
                    "$blockedAppName foi bloqueado durante o Modo Sono. Apenas apps essenciais de emergência estão liberados."
                } else {
                    "Apps noturnos e de risco estão bloqueados até o fim do descanso. Apenas apps essenciais permanecem liberados."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB3BDCE),
                textAlign = TextAlign.Center
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "APPS ESSENCIAIS LIBERADOS",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                color = Color(0xFF8C97AB),
                modifier = Modifier.padding(start = 6.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EssentialAppTile(
                    icon = Icons.Outlined.Call,
                    label = "Emergência",
                    accent = Color(0xFFFF453A),
                    onClick = onEmergencyDial,
                    modifier = Modifier.weight(1f).testTag("sleep_emergency_call")
                )
                EssentialAppTile(
                    icon = Icons.Outlined.Contacts,
                    label = "Contatos",
                    accent = Color(0xFF0A84FF),
                    onClick = onOpenContacts,
                    modifier = Modifier.weight(1f).testTag("sleep_emergency_contacts")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EssentialAppTile(
                    icon = Icons.Outlined.Alarm,
                    label = "Alarme",
                    accent = Color(0xFFFF9F0A),
                    onClick = onOpenAlarm,
                    modifier = Modifier.weight(1f).testTag("sleep_emergency_alarm")
                )
                EssentialAppTile(
                    icon = Icons.Outlined.Sms,
                    label = "Mensagens",
                    accent = Color(0xFF30D158),
                    onClick = onOpenSms,
                    modifier = Modifier.weight(1f).testTag("sleep_emergency_sms")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onGoHome,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Icon(Icons.Outlined.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tela inicial", color = Color.White)
            }
            Button(
                onClick = onReturnToRuns,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Text("Abrir Runs")
            }
        }
    }
}

@Composable
private fun EssentialAppTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF141A26),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
            .height(84.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.18f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}
