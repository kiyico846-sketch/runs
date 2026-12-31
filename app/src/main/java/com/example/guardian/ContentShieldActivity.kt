package com.example.guardian

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.mascot.MascotEmotion
import com.example.mascot.RunsMascot
import com.example.ui.components.RunsSymbols
import com.example.ui.theme.MyApplicationTheme

/**
 * Tela de bloqueio imediato exibida pelo Escudo de Navegador / Limite de Apps
 * para impedir acesso a sites, links, buscas ou abas restritas na primeira tentativa.
 */
class ContentShieldActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val blockedTarget = intent.getStringExtra(EXTRA_TARGET).orEmpty()
        val reason = intent.getStringExtra(EXTRA_REASON).orEmpty()
            .ifBlank { "Esta página, busca ou app faz parte da sua lista de proteção." }

        setContent {
            MyApplicationTheme(darkTheme = true) {
                BackHandler(enabled = true) {
                    goHomeSafely()
                }
                ContentShieldScreen(
                    blockedTarget = blockedTarget,
                    reason = reason,
                    onGoHome = ::goHomeSafely,
                    onOpenRuns = {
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

    private fun goHomeSafely() {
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
        const val EXTRA_TARGET = "extra_shield_target"
        const val EXTRA_REASON = "extra_shield_reason"

        fun launch(context: Context, blockedTarget: String, reason: String) {
            val intent = Intent(context, ContentShieldActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(EXTRA_TARGET, blockedTarget)
                putExtra(EXTRA_REASON, reason)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun ContentShieldScreen(
    blockedTarget: String,
    reason: String,
    onGoHome: () -> Unit,
    onOpenRuns: () -> Unit
) {
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0A245E),
            Color(0xFF080C14),
            Color(0xFF06080D)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xFF0A84FF).copy(alpha = 0.22f),
            border = BorderStroke(0.8.dp, Color(0xFF5AC8FA).copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = RunsSymbols.ShieldHexBold,
                    contentDescription = null,
                    tint = Color(0xFF5AC8FA),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Escudo Runs ativo",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RunsMascot(
                emotion = MascotEmotion.ALERTA,
                size = 152.dp,
                showArmsAndLegs = false
            )

            Text(
                text = "Acesso bloqueado pelo Runs",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Text(
                text = reason,
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFC5D0E0),
                textAlign = TextAlign.Center
            )

            if (blockedTarget.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF131A26),
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = blockedTarget,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8FA0B8),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onGoHome,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("shield_go_home_button")
            ) {
                Text("Tela inicial", color = Color.White)
            }
            Button(
                onClick = onOpenRuns,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("shield_open_runs_button")
            ) {
                Text("Voltar ao Runs")
            }
        }
    }
}
