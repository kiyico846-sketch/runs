package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.components.RunsSymbols
import com.example.ui.theme.RunsTheme
import com.example.update.AppUpdateChecker
import java.io.ByteArrayInputStream

private const val VIRTUAL_HOST = "appassets.androidplatform.net"
private const val LANDING_BASE_PATH = "/landing-page/"
private const val LANDING_ENTRY_URL = "https://$VIRTUAL_HOST${LANDING_BASE_PATH}index.html"
private const val GITHUB_RELEASES_URL = "https://github.com/kiyico846-sketch/runs/releases"

private val ALLOWED_LANDING_ASSETS = mapOf(
    "index.html" to "text/html",
    "styles.css" to "text/css",
    "theme-init.js" to "application/javascript",
    "mascot.js" to "application/javascript",
    "app.js" to "application/javascript",
    "assets/runs-logo.jpg" to "image/jpeg"
)

/**
 * Visualizador em ecrã inteiro da landing page oficial do Runs embutida em assets/,
 * servida via host HTTPS virtual seguro para manter CORS/localStorage funcionais.
 * Ligações externas HTTPS e downloads de APK abrem diretamente no navegador do sistema.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LandingPageDialog(
    onOpenExternalUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val statusTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(top = statusTopInset, bottom = navBottomInset)
        ) {
            // Cabeçalho nativo compacto com ações de fechar e abrir releases no navegador
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("landing_page_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.landing_page_close),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.landing_page_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.landing_page_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        IconButton(
                            onClick = { onOpenExternalUrl(GITHUB_RELEASES_URL) },
                            modifier = Modifier.testTag("landing_page_open_browser_button")
                        ) {
                            Icon(
                                imageVector = RunsSymbols.ArrowUpRight,
                                contentDescription = stringResource(R.string.landing_page_open_browser),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = RunsTheme.colors.divider)

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("landing_page_webview"),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            @Suppress("DEPRECATION")
                            allowFileAccessFromFileURLs = false
                            @Suppress("DEPRECATION")
                            allowUniversalAccessFromFileURLs = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            setSupportMultipleWindows(false)
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                safeBrowsingEnabled = true
                            }
                        }

                        setDownloadListener { url, _, _, _, _ ->
                            if (AppUpdateChecker.isSafeHttpsUrl(url)) {
                                onOpenExternalUrl(url)
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val uri = request?.url ?: return null
                                if (!uri.scheme.equals("https", ignoreCase = true) ||
                                    !uri.host.equals(VIRTUAL_HOST, ignoreCase = true)
                                ) {
                                    return null
                                }
                                val path = uri.path ?: return notFoundResponse()
                                if (!path.startsWith(LANDING_BASE_PATH)) {
                                    return notFoundResponse()
                                }
                                val relative = path.removePrefix(LANDING_BASE_PATH)
                                    .ifEmpty { "index.html" }
                                val mimeType = ALLOWED_LANDING_ASSETS[relative]
                                    ?: return notFoundResponse()
                                return runCatching {
                                    val stream = context.assets.open("landing-page/$relative")
                                    WebResourceResponse(mimeType, "UTF-8", stream)
                                }.getOrElse { notFoundResponse() }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return true
                                val urlStr = uri.toString()
                                if (uri.scheme.equals("https", ignoreCase = true) &&
                                    uri.host.equals(VIRTUAL_HOST, ignoreCase = true)
                                ) {
                                    return false
                                }
                                if (AppUpdateChecker.isSafeHttpsUrl(urlStr)) {
                                    onOpenExternalUrl(urlStr)
                                }
                                return true
                            }
                        }

                        webViewRef = this
                        loadUrl(LANDING_ENTRY_URL)
                    }
                }
            )
        }
    }
}

private fun notFoundResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    404,
    "Not Found",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0))
)
