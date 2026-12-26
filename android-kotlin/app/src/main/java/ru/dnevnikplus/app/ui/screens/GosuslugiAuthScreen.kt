package ru.dnevnikplus.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ru.dnevnikplus.app.model.AuthSession
import ru.dnevnikplus.app.model.RegionConfig
import ru.dnevnikplus.app.ui.theme.BrandSuccess
import java.net.URI

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GosuslugiAuthScreen(
    region: RegionConfig,
    customServerUrl: String,
    onBack: () -> Unit,
    onAuthenticated: (AuthSession) -> Unit,
) {
    val startUrl = remember(region, customServerUrl) {
        if (region.requiresServerUrl && customServerUrl.isNotBlank()) {
            "${customServerUrl.trimEnd('/')}/esia/login"
        } else {
            region.gosuslugiAuthUrl
        }
    }

    var currentUrl by remember { mutableStateOf(startUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var captured by remember { mutableStateOf(false) }

    val hostLabel = remember(currentUrl) {
        runCatching { URI(currentUrl).host ?: "esia.gosuslugi.ru" }.getOrDefault("esia.gosuslugi.ru")
    }

    fun finishCapture(url: String, token: String?) {
        if (captured) return
        captured = true
        val cm = CookieManager.getInstance()
        val cookieDomains = listOf(
            url,
            "https://dnevnik.ru",
            "https://schools.dnevnik.ru",
            "https://children.dnevnik.ru",
            "https://login.dnevnik.ru",
            "https://api.dnevnik.ru",
            region.portalUrl,
        ).distinct()
        val mergedCookies = cookieDomains
            .mapNotNull { cm.getCookie(it) }
            .flatMap { it.split(";") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("; ")
        onAuthenticated(
            AuthSession(
                systemId = region.id,
                regionName = region.name,
                serverUrl = customServerUrl.ifBlank { region.portalUrl },
                accessToken = token?.takeIf { it.isNotBlank() },
                cookies = mergedCookies.ifBlank { null },
                studentName = "Ученик (Госуслуги)",
                schoolName = region.name,
                className = "Профиль ЕСИА",
                isDemo = false,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть")
            }
            Surface(
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = BrandSuccess,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = hostLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = { webViewRef?.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Обновить")
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AndroidView(
            modifier = Modifier.weight(1f),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onToken(token: String) {
                                post { finishCapture(url ?: currentUrl, token) }
                            }
                        },
                        "DnevnikBridge",
                    )

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        private fun extractUrlToken(url: String): String? {
                            return Regex("(?:[#?&])access_token=([^&]+)")
                                .find(url)?.groupValues?.getOrNull(1)
                                ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val reqUrl = request?.url?.toString() ?: return false
                            val urlToken = extractUrlToken(reqUrl)
                            if (!urlToken.isNullOrBlank()) {
                                finishCapture(reqUrl, urlToken)
                                return true
                            }
                            return false
                        }

                        private fun isAuthHost(url: String): Boolean {
                            val host = runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
                            return host == "login.dnevnik.ru" || host == "gosuslugi.ru" || host.endsWith(".gosuslugi.ru")
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            val pageUrl = url ?: return
                            currentUrl = pageUrl
                            val urlToken = extractUrlToken(pageUrl)
                            if (!urlToken.isNullOrBlank()) {
                                finishCapture(pageUrl, urlToken)
                                return
                            }
                            val matched = !isAuthHost(pageUrl) && region.callbackUrlPatterns.any {
                                pageUrl.contains(it, ignoreCase = true)
                            }
                            if (matched && !captured) {
                                view?.evaluateJavascript(
                                    "(function(){ var t = localStorage.getItem('access_token') || localStorage.getItem('token') || ''; DnevnikBridge.onToken(t); })();",
                                    null,
                                )
                            } else if (pageUrl.contains("dnevnik.ru", ignoreCase = true) || pageUrl.contains("invalid_scope", ignoreCase = true)) {
                                // Fallback to standard Dnevnik.ru login/portal if OAuth2 scope/client_id is restricted
                                view?.evaluateJavascript(
                                    "(function(){ var t = ((document.body && document.body.innerText) || '').toLowerCase(); if(t.indexOf('неправильный набор прав') !== -1 || t.indexOf('не разрешен') !== -1 || t.indexOf('неразрешен') !== -1 || t.indexOf('не разрешён') !== -1){ window.location.href='https://login.dnevnik.ru/login'; } })();",
                                    null,
                                )
                            }
                        }
                    }

                    loadUrl(startUrl)
                    webViewRef = this
                }
            },
        )

        Surface(
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = { finishCapture(currentUrl, null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Я уже вошёл в дневник", fontWeight = FontWeight.Bold)
            }
        }
    }
}
