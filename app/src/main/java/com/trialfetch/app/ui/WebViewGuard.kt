package com.trialfetch.app.ui

import android.util.Base64
import android.webkit.WebSettings
import android.webkit.WebView
import java.net.URI

/**
 * Hardening WebView untuk dua layar yang memuat konten eksternal:
 * verifikasi Cloudflare dan reader alternatif. Keduanya butuh JavaScript,
 * tetapi tidak boleh mengakses berkas lokal atau berpindah ke host sembarangan.
 */
object WebViewGuard {

    /** Host sumber yang didukung aplikasi + host challenge Cloudflare. */
    private val ALLOWED_HOSTS = setOf(
        "twmanga.com", "baozimh.com",
        "manwang.net", "wmanhua.com", "koudaimh.com",
        "jjaptoon008.com", "jjaptoon009.com", "jjaptoon.net", "jjabtoon001.com",
        "goodtoon009.com", "goodtoon005.com", "goodtoon013.com", "goodtoon014.com", "goodtoon.top",
        // CDN GoodToon (img.goodtoon9001.top, dst — host dinamis).
        "goodtoon9001.top",
        "rumanhua.org", "rumanhua2.com", "uslook.top", "ecombdimg.com", "byteimg.com",
        // Manwang/Rumanhua host gambar (mwp: img1.baipiaoguai.org, dmw.546457.xyz).
        "baipiaoguai.org", "546457.xyz",
        "manhuahao.com", "img.manhuahao.com", "mgeko.cc",
        "hipmh.com", "reader.hipmh.top", "s3file.top", "s3imgs.top"
    )

    /**
     * Terapkan pengaturan aman. JavaScript sengaja tidak diubah di sini:
     * caller menentukan sendiri apakah diperlukan.
     */
    fun harden(settings: WebSettings) {
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
    }

    /** Izinkan hanya HTTPS ke host yang dikenal (atau host awal halaman). */
    fun isAllowed(rawUrl: String, initialHost: String? = null): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val httpAllowed = host == "rumanhua2.com" || host.endsWith(".rumanhua2.com") ||
            host == "uslook.top" || host.endsWith(".uslook.top")
        if (!uri.scheme.equals("https", ignoreCase = true) &&
            !(uri.scheme.equals("http", ignoreCase = true) && httpAllowed)
        ) return false
        val matches: (String) -> Boolean = { allowed ->
            val a = allowed.lowercase()
            host == a || host.endsWith(".$a")
        }
        return initialHost?.let(matches) == true || ALLOWED_HOSTS.any(matches)
    }

    fun hostOf(rawUrl: String): String? =
        runCatching { URI(rawUrl).host?.lowercase() }.getOrNull()

    /**
     * Sembunyikan overlay watermark Jjaptoon di WebView (port dari
     * antiwmjjaptoon.user.js). Gambar yang diunduh aplikasi sudah bersih —
     * watermark hanya ditambahkan sebagai elemen DOM `.reader-watermark`
     * di reader web, jadi cukup disembunyikan lewat CSS.
     *
     * Dipanggil di onPageFinished; aman dipanggil ulang (style dengan ID
     * sama hanya diperbarui, tidak menumpuk).
     */
    fun injectAntiWatermark(view: WebView, url: String?) {
        val host = hostOf(url ?: "") ?: return
        if (!host.contains("jjaptoon")) return
        val css = listOf(
            ".reader-watermark",
            "[class*=\"watermark\" i]", "[id*=\"watermark\" i]",
            "[data-watermark]", "[class*=\"wm-overlay\" i]", "[class*=\"wmark\" i]"
        ).joinToString(",") + "{" +
            "display:none!important;visibility:hidden!important;" +
            "opacity:0!important;pointer-events:none!important;" +
            "background:none!important}"
        val b64 = Base64.encodeToString(css.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val js = "(()=>{var id='__tf_no_wm__',s=document.getElementById(id);" +
            "if(!s){s=document.createElement('style');s.id=id;" +
            "(document.head||document.documentElement).appendChild(s)}" +
            "s.textContent=atob('$b64')})()"
        view.evaluateJavascript(js, null)
    }
}
