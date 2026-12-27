package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.assistant.RunsAssistantHelper
import com.example.guardian.RunsCoachBackgroundService
import com.example.ui.RunsApp
import com.example.ui.RunsViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.GoogleAuthHelper
import com.example.ui.auth.GoogleAuthOutcome
import com.example.ui.auth.authStateFlow
import com.example.ui.components.RunsSplashOverlay
import com.example.ui.theme.MyApplicationTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var assistTriggerCounter by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)
        handleAssistIntent(intent)
        setContent {
            val app = application as RunsApplication
            val auth = remember { Firebase.auth }
            val currentUser by remember(auth) { auth.authStateFlow() }
                .collectAsStateWithLifecycle(initialValue = auth.currentUser)
            val useWithoutAccount by remember(app) { app.preferences.useWithoutAccount }
                .collectAsStateWithLifecycle(initialValue = false)
            var showSplash by remember { mutableStateOf(true) }
            val scope = rememberCoroutineScope()
            val systemDark = isSystemInDarkTheme()

            LaunchedEffect(currentUser?.uid) {
                if (currentUser != null) {
                    app.preferences.setUseWithoutAccount(false)
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                val user = currentUser
                if (user == null && !useWithoutAccount) {
                    MyApplicationTheme(darkTheme = systemDark) {
                        AuthScreen(
                            onAuthenticated = {
                                scope.launch { app.preferences.setUseWithoutAccount(false) }
                            },
                            onContinueWithoutAccount = {
                                scope.launch { app.preferences.setUseWithoutAccount(true) }
                            }
                        )
                    }
                } else {
                    val isLocalMode = user == null
                    val sessionKey = user?.uid ?: "local_guest"
                    key(sessionKey) {
                        val vm: RunsViewModel = viewModel(
                            key = sessionKey,
                            factory = ViewModelProvider.AndroidViewModelFactory.getInstance(application)
                        )
                        RunsApp(
                            viewModel = vm,
                            currentUser = user,
                            isLocalMode = isLocalMode,
                            assistTrigger = assistTriggerCounter,
                            onSignOut = {
                                scope.launch {
                                    app.preferences.setUseWithoutAccount(false)
                                    RunsCoachBackgroundService.stop(this@MainActivity)
                                    GoogleAuthHelper.signOutCleanly(this@MainActivity)
                                }
                            },
                            onConnectGoogleAccount = {
                                scope.launch {
                                    when (val res = GoogleAuthHelper.signInWithGoogle(this@MainActivity)) {
                                        is GoogleAuthOutcome.Success -> {
                                            app.preferences.setUseWithoutAccount(false)
                                            vm.postToast("Conta Google conectada. Sincronizando dados...")
                                        }
                                        GoogleAuthOutcome.Cancelled -> Unit
                                        is GoogleAuthOutcome.Error -> {
                                            vm.postToast(res.message)
                                        }
                                    }
                                }
                            }
                        )
                    }
                }

                MyApplicationTheme(darkTheme = systemDark) {
                    RunsSplashOverlay(
                        visible = showSplash,
                        onFinished = { showSplash = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAssistIntent(intent)
    }

    private fun handleAssistIntent(incoming: Intent?) {
        incoming ?: return
        val isAssist = incoming.action == Intent.ACTION_ASSIST ||
            incoming.getBooleanExtra(RunsAssistantHelper.EXTRA_OPEN_COACH_ASSIST, false)
        if (isAssist) {
            assistTriggerCounter += 1
        }
    }
}
