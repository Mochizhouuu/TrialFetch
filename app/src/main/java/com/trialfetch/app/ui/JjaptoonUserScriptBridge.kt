package com.trialfetch.app.ui

import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.trialfetch.app.core.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Jembatan `GM_xmlhttpRequest` untuk userscript Jjaptoon di WebView.
 *
 * Pagar: hanya HTTPS, host harus lolos WebViewGuard, ukuran respons dibatasi,
 * dan callback dipanggil kembali di thread UI WebView. Tidak ada akses file
 * lokal, tidak ada API native selain HTTP.
 */
class JjaptoonUserScriptBridge(
    private val view: WebView,
    private val http: HttpClient,
    private val scope: CoroutineScope
) {
    private val pending = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    @JavascriptInterface
    fun xhr(payload: String, id: String) {
        if (pending.size > 64) return
        pending[id] = true
        scope.launch(Dispatchers.IO) {
            try {
                val req = JSONObject(payload)
                val url = req.optString("url")
                if (!WebViewGuard.isAllowed(url, "prod.jjaptoon009.com")) {
                    callback(id, 403, ByteArray(0))
                    return@launch
                }
                val method = req.optString("method", "GET").ifBlank { "GET" }
                val h = req.optJSONObject("headers")
                val headerMap = if (h != null) {
                    h.keys().asSequence().associateWith { k -> h.optString(k) }
                } else emptyMap()
                val safeHeaders = headerMap.filterKeys {
                    it.lowercase() !in setOf("cookie", "origin")
                }
                val body = req.optString("data").takeIf { it.isNotBlank() }
                val (status, bytes) = http.requestBytes(method, url, safeHeaders, body)
                callback(id, status, if (bytes.size > MAX_BYTES) ByteArray(0) else bytes)
            } catch (e: Exception) {
                callback(id, 0, ByteArray(0))
            } finally {
                pending.remove(id)
            }
        }
    }

    private fun callback(id: String, status: Int, bytes: ByteArray) {
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        view.post {
            runCatching {
                view.evaluateJavascript("window.__tfXhrCb('$id',$status,'$b64')", null)
            }
        }
    }

    private companion object {
        const val MAX_BYTES = 12 * 1024 * 1024
    }
}
