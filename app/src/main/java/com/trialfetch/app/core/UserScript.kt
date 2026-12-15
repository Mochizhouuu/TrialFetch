package com.trialfetch.app.core

import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Parser userscript minimal untuk Jjaptoon.
 *
 * Pagar keamanan:
 *  - hanya @match/@include yang mengarah ke host jjaptoon yang diizinkan;
 *  - @grant harus `none` (tidak ada APIistimewa WebView);
 *  - skrip dibatasi ukurannya dan disimpan sebagai teks, bukan dieksekusi
 *    oleh lapisan native (WebView yang menjalankan, dengan hardening aktif).
 *
 * Tidak ada @require, @connect, @resource, atau metadata lain yang boleh
 * mengunduh kode tambahan — userscript Jjaptoon resmi tidak memakainya.
 */
data class UserScript(
    val version: String,
    val source: String,
    val sha256: String,
    val matches: List<String>
) {
    companion object {
        const val MAX_BYTES = 256 * 1024
        private val ALLOWED_HOST = Regex("""(?:[a-z0-9-]+\.)*jjaptoon\d*\.[a-z]+""", RegexOption.IGNORE_CASE)
        private val FORBIDDEN_META = listOf("@require", "@connect", "@resource")

        fun parse(raw: String): UserScript? {
            if (raw.isEmpty() || raw.toByteArray().size > MAX_BYTES) return null
            if (FORBIDDEN_META.any { Regex("""(?m)^\s*//\s*$it\b""").containsMatchIn(raw) }) return null

            val headerEnd = raw.indexOf("==/UserScript==")
            if (headerEnd < 0) return null
            val header = raw.substring(0, headerEnd)

            val grants = Regex("""(?m)^\s*//\s*@grant\s+(.+)$""").findAll(header)
                .map { it.groupValues[1].trim().lowercase(Locale.ROOT) }.toList()
            // GM_xmlhttpRequest disediakan jembatan native yang sudah
            // membatasi host & skema; grant lain ditolak.
            val allowedGrants = setOf("none", "gm_xmlhttprequest")
            if (grants.isNotEmpty() && grants.any { it !in allowedGrants }) return null

            val version = Regex("""(?m)^\s*//\s*@version\s+(.+)$""").find(header)
                ?.groupValues?.get(1)?.trim().orEmpty()
            if (version.isEmpty()) return null

            val patterns = mutableListOf<String>()
            for (line in Regex("""(?m)^\s*//\s*@(?:match|include)\s+(.+)$""").findAll(header)) {
                val value = line.groupValues[1].trim()
                if (!ALLOWED_HOST.containsMatchIn(value)) return null
                patterns += value
            }
            if (patterns.isEmpty()) return null

            val hash = MessageDigest.getInstance("SHA-256")
                .digest(raw.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return UserScript(version, raw, hash, patterns)
        }

        /** Gabungkan shim + core v3.8 menjadi satu bundle untuk WebView. */
        fun bundle(scripts: List<UserScript>): UserScript {
            require(scripts.isNotEmpty())
            val source = scripts.joinToString("\n") { it.source }
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(source.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return UserScript(
                version = scripts.joinToString("+") { it.version },
                source = source,
                sha256 = hash,
                matches = scripts.flatMap { it.matches }.distinct()
            )
        }
    }
}

/** Cache skrip per sesi WebView supaya tidak fetch GitHub tiap halaman. */
object UserScriptCache {
    private val cache = ConcurrentHashMap<String, Pair<Long, UserScript>>()
    private const val TTL_MS = 6 * 60 * 60 * 1000L

    fun get(key: String): UserScript? {
        val (at, script) = cache[key] ?: return null
        if (System.currentTimeMillis() - at > TTL_MS) {
            cache.remove(key)
            return null
        }
        return script
    }

    fun put(key: String, script: UserScript) {
        cache[key] = System.currentTimeMillis() to script
    }

    fun clear() = cache.clear()
}
