package com.example.tvwifiswitcher.vpn

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONTokener

sealed interface VpnUiState {
    data object Checking : VpnUiState
    data object Unavailable : VpnUiState
    data class Disconnected(val statusText: String) : VpnUiState
    data class Connected(val statusText: String) : VpnUiState
    data class Transitioning(val statusText: String) : VpnUiState
}

class RouterVpnController(context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow<VpnUiState>(VpnUiState.Checking)
    val state: StateFlow<VpnUiState> = _state.asStateFlow()

    private enum class PendingAction { START, STOP }

    private var loadGeneration = 0
    private var hasLoadError = false
    private var hasReceivedStatus = false
    private var isForeground = false
    private var isDestroyed = false
    private var pendingAction: PendingAction? = null
    private var pendingActionDeadlineMs = 0L

    val webView: WebView = createHiddenWebView(context)

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (isDestroyed || !isForeground || hasLoadError) return
            pollStatus()
            val nextDelay = if (pendingAction != null) FAST_POLL_INTERVAL_MS else POLL_INTERVAL_MS
            mainHandler.postDelayed(this, nextDelay)
        }
    }

    private var timeoutRunnable: Runnable? = null

    @SuppressLint("SetJavaScriptEnabled")
    private fun createHiddenWebView(context: Context): WebView {
        return WebView(context).apply {
            isFocusable = false
            isFocusableInTouchMode = false

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE

            webChromeClient = object : WebChromeClient() {
                override fun onJsAlert(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?
                ): Boolean {
                    result?.confirm()
                    return true
                }

                override fun onJsConfirm(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?
                ): Boolean {
                    result?.confirm()
                    return true
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        markUnavailable()
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 500) >= 400) {
                        markUnavailable()
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (isDestroyed || hasLoadError) return
                    pollStatus()
                    if (isForeground) {
                        schedulePolling()
                    }
                }
            }
        }
    }

    fun onForeground() {
        if (isDestroyed) return
        isForeground = true
        reload()
    }

    fun onBackground() {
        isForeground = false
        stopPolling()
    }

    fun reload() {
        if (isDestroyed) return
        loadGeneration++
        val currentGen = loadGeneration
        hasLoadError = false
        hasReceivedStatus = false
        pendingAction = null
        _state.value = VpnUiState.Checking

        stopPolling()
        cancelTimeout()

        val timeout = Runnable {
            if (!isDestroyed && loadGeneration == currentGen && !hasReceivedStatus) {
                markUnavailable()
            }
        }
        timeoutRunnable = timeout
        mainHandler.postDelayed(timeout, LOAD_TIMEOUT_MS)

        webView.stopLoading()
        webView.loadUrl(ROUTER_URL)
    }

    fun startVpn() {
        if (isDestroyed || hasLoadError) return
        pendingAction = PendingAction.START
        pendingActionDeadlineMs = SystemClock.elapsedRealtime() + ACTION_TRANSITION_TIMEOUT_MS
        _state.value = VpnUiState.Transitioning("Starting...")
        executeActionScript(
            handlerName = "handleStart",
            buttonLabels = listOf("start", "start vpn")
        )
        if (isForeground) {
            schedulePolling(FAST_POLL_INTERVAL_MS)
        }
    }

    fun stopVpn() {
        if (isDestroyed || hasLoadError) return
        pendingAction = PendingAction.STOP
        pendingActionDeadlineMs = SystemClock.elapsedRealtime() + ACTION_TRANSITION_TIMEOUT_MS
        _state.value = VpnUiState.Transitioning("Stopping...")
        executeActionScript(
            handlerName = "handleStop",
            buttonLabels = listOf("stop", "stop vpn")
        )
        if (isForeground) {
            schedulePolling(FAST_POLL_INTERVAL_MS)
        }
    }

    fun destroy() {
        isDestroyed = true
        isForeground = false
        stopPolling()
        cancelTimeout()
        webView.stopLoading()
        webView.destroy()
    }

    private fun executeActionScript(handlerName: String, buttonLabels: List<String>) {
        val labelChecks = buttonLabels.joinToString(" || ") { "txt === '$it'" }
        val js = """
            (function() {
                var elements = Array.prototype.slice.call(
                    document.querySelectorAll('button, input[type="button"], input[type="submit"], a')
                );
                var target = null;
                for (var i = 0; i < elements.length; i++) {
                    var oc = elements[i].getAttribute('onclick') || '';
                    if (oc.indexOf('$handlerName') !== -1) {
                        target = elements[i];
                        break;
                    }
                }
                if (!target) {
                    for (var j = 0; j < elements.length; j++) {
                        var txt = (elements[j].innerText || elements[j].value || '').trim().toLowerCase();
                        if ($labelChecks) {
                            target = elements[j];
                            break;
                        }
                    }
                }
                if (target) {
                    target.click();
                    return 'clicked';
                }
                if (typeof run === 'function' && typeof $handlerName === 'function') {
                    run(null, $handlerName);
                    return 'run_called';
                }
                if (typeof $handlerName === 'function') {
                    $handlerName();
                    return 'fn_called';
                }
                return 'not_found';
            })();
        """.trimIndent()

        webView.evaluateJavascript(js) {
            if (!isDestroyed && isForeground) {
                mainHandler.postDelayed({ pollStatus() }, 700L)
                mainHandler.postDelayed({ pollStatus() }, 1800L)
            }
        }
    }

    private fun pollStatus() {
        if (isDestroyed || hasLoadError) return
        val currentGen = loadGeneration
        val js = "document.getElementById('headerChipText')?.innerText?.trim() || ''"
        webView.evaluateJavascript(js) { rawResult ->
            if (isDestroyed || loadGeneration != currentGen || hasLoadError) return@evaluateJavascript
            val text = decodeJsString(rawResult)
            if (text.isNotEmpty()) {
                hasReceivedStatus = true
                cancelTimeout()
                val newState = classifyStatus(text)
                applyPolledState(newState)
            }
        }
    }

    private fun applyPolledState(newState: VpnUiState) {
        val action = pendingAction
        if (action != null) {
            val expired = SystemClock.elapsedRealtime() >= pendingActionDeadlineMs
            if (expired) {
                pendingAction = null
                _state.value = newState
                return
            }

            when (action) {
                PendingAction.START -> when (newState) {
                    is VpnUiState.Disconnected -> return // Ignore stale pre-start status
                    is VpnUiState.Connected -> {
                        pendingAction = null
                        _state.value = newState
                    }
                    else -> _state.value = newState
                }

                PendingAction.STOP -> when (newState) {
                    is VpnUiState.Connected -> return // Ignore stale pre-stop status
                    is VpnUiState.Disconnected -> {
                        pendingAction = null
                        _state.value = newState
                    }
                    else -> _state.value = newState
                }
            }
        } else {
            _state.value = newState
        }
    }

    private fun classifyStatus(text: String): VpnUiState {
        val lower = text.trim().lowercase()
        return when {
            lower.contains("checking") ||
                lower.contains("connecting") ||
                lower.contains("disconnecting") ||
                lower.contains("starting") ||
                lower.contains("stopping") ||
                lower.contains("loading") ||
                lower.contains("updating") ||
                lower.contains("fetching") ||
                lower.contains("pending") ||
                lower.contains("wait") ||
                lower.contains("unknown") ||
                lower == "--" ||
                lower == "-" ||
                lower.endsWith("...") ||
                lower.endsWith("\u2026") -> VpnUiState.Transitioning(text)

            lower.contains("disconnected") ||
                lower.contains("stopped") ||
                lower.contains("offline") ||
                lower.contains("inactive") -> VpnUiState.Disconnected(text)

            lower.contains("connected") ||
                lower.contains("active") ||
                lower.contains("online") ||
                lower.contains("running") ||
                lower.contains("protected") -> VpnUiState.Connected(text)

            else -> VpnUiState.Transitioning(text)
        }
    }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return try {
            val parsed = JSONTokener(raw).nextValue()
            (parsed as? String)?.trim().orEmpty()
        } catch (_: Exception) {
            raw.trim().removeSurrounding("\"")
        }
    }

    private fun markUnavailable() {
        hasLoadError = true
        pendingAction = null
        stopPolling()
        cancelTimeout()
        _state.value = VpnUiState.Unavailable
    }

    private fun schedulePolling(delayMs: Long = POLL_INTERVAL_MS) {
        stopPolling()
        mainHandler.postDelayed(pollRunnable, delayMs)
    }

    private fun stopPolling() {
        mainHandler.removeCallbacks(pollRunnable)
    }

    private fun cancelTimeout() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    companion object {
        const val ROUTER_URL = "http://192.168.8.1:90"
        private const val LOAD_TIMEOUT_MS = 5000L
        private const val POLL_INTERVAL_MS = 2500L
        private const val FAST_POLL_INTERVAL_MS = 1000L
        private const val ACTION_TRANSITION_TIMEOUT_MS = 15000L
    }
}
