package com.trialfetch.app.core

/**
 * Mengambil userscript Jjaptoon dari GitHub (mode auto) atau mem-parsing
 * teks yang diimpor pengguna (mode manual). Tidak ada dependensi baru —
 * memakai HttpClient yang sudah dipakai semua source.
 */
class UserScriptLoader(private val http: HttpClient) {

    companion object {
        const val DEFAULT_URL =
            "https://raw.githubusercontent.com/tamvanpr/jjaptoon-anti-watermark/main/jjaptoon-anti-watermark.user.js"
        const val CORE_URL =
            "https://raw.githubusercontent.com/tamvanpr/jjaptoon-anti-watermark/main/jjaptoon-anti-watermark-core.user.js"
        private const val ALT_URL =
            "https://raw.githubusercontent.com/tamvanpr/jjaptoon-anti-watermark/master/jjaptoon-anti-watermark.user.js"
        private const val CORE_ALT_URL =
            "https://raw.githubusercontent.com/tamvanpr/jjaptoon-anti-watermark/master/jjaptoon-anti-watermark-core.user.js"
    }

    /** v3.8 membutuhkan shim + core; unduh keduanya lalu gabungkan. */
    suspend fun downloadBundle(url: String = DEFAULT_URL): UserScript {
        val coreUrl = if (url == DEFAULT_URL || url == ALT_URL) CORE_URL else CORE_ALT_URL
        val shim = downloadWithFallback(url)
        val core = downloadWithFallback(coreUrl)
        return UserScript.bundle(listOf(core, shim))
    }

    suspend fun download(url: String = DEFAULT_URL): UserScript {
        val target = url.takeIf { it.isNotBlank() } ?: DEFAULT_URL
        if (!target.startsWith("https://raw.githubusercontent.com/tamvanpr/jjaptoon-anti-watermark/")) {
            throw SourceException("URL userscript tidak diizinkan")
        }
        val raw = http.getHtml(target, mobile = false)
        return UserScript.parse(raw)
            ?: throw SourceException("Userscript tidak valid atau tidak memenuhi pagar keamanan")
    }

    suspend fun downloadWithFallback(url: String = DEFAULT_URL): UserScript =
        runCatching { download(url) }.getOrElse { first ->
            runCatching { download(ALT_URL) }.getOrElse { throw first }
        }
}
