package com.trialfetch.app.core

import android.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Rumanhua (如漫画).
 *
 * Domain lama `rumanhua.org` sudah NXDOMAIN. Situs pindah ke
 * `rumanhua2.com` dengan CMS berbeda (belum punya sertifikat HTTPS yang
 * cocok, jadi memakai HTTP — izin cleartext HANYA untuk host ini ada di
 * res/xml/network_security_config.xml).
 *
 *  - Cari:    POST {base}/s  field `k={q}` (GET /search?key= sudah 404).
 *  - Series:  GET {base}/{kode}/ (±28 chapter terbaru) + POST /morechapter
 *             {id} (JSON daftar lengkap, terurut terbaru dulu).
 *  - Chapter: URL gambar dihasilkan JS halaman (script Packer inline +
 *             all2.js: tabel kunci per data-id, base64 + XOR, JSON URL
 *             signed shimolife) — di-port ke Kotlin, terverifikasi identik
 *             dengan eksekusi JS aslinya (lihat decodeRumanhua2Images).
 */
class RumanhuaSource(private val http: HttpClient) : ComicSource {

    override val source = Source.RUMAN
    override val imageReferer: String get() = "$BASE/"

    private companion object {
        const val BASE = "http://www.rumanhua2.com"
        const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

        fun headers(referer: String = "$BASE/") = mapOf(
            "User-Agent" to MOBILE_UA,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Referer" to referer
        )
    }

    private val cardRe = Regex(
        """<a href="/([A-Za-z0-9]{5,10})/">[\s\S]{0,600}?data-src="([^"]+)"[^>]*>""" +
            """[\s\S]{0,200}?<p class="e-title">([^<]+)</p>[\s\S]{0,200}?<p class="tip">([^<]*)</p>""",
        RegexOption.IGNORE_CASE
    )

    private val chapterRe = Regex(
        """<a href="/([A-Za-z0-9]{5,10})/([A-Za-z0-9]{5,10})\.html">\s*<li>([^<]+)</li>\s*</a>""",
        RegexOption.IGNORE_CASE
    )

    private val imageRe = Regex(
        """(?:data-src|src)="(https?://[^"'\s]+?\.(?:jpg|jpeg|png|webp)(?:\?[^"']*)?)"""",
        RegexOption.IGNORE_CASE
    )

    // --- Chapter rumanhua2 (CMS 2026) ------------------------------------
    // Halaman chapter TIDAK memuat URL gambar langsung: ada <input
    // id="secretData"> + <div class="readerContainer" data-id="N"> dan
    // script inline Packer (jsjiami v6) yang menghasilkan var __c0rst96.
    // Script statis /static/js/all2.js lalu menjalankan pipeline:
    //   key    = base64decode(RUM_KEYS[dataId])
    //   s1     = b64decode(__c0rst96)
    //   xored  = s1 XOR key (siklus)
    //   urls   = JSON.parse(b64decode(xored))
    // (Terverifikasi: hasil identik dengan eksekusi all2.js asli di Node
    // untuk 3 chapter live, 2026-12-28. Gambar = URL signed shimolife,
    // bisa di-fetch langsung tanpa Referer.)
    private val rumKeyB64 = listOf(
        "c21raHkyNTg=", "c21rZDk1ZnY=", "bWQ0OTY5NTI=", "Y2Rjc2R3cQ==",
        "dmJmc2EyNTY=", "Y2F3ZjE1MWM=", "Y2Q1NmN2ZGE=", "OGtpaG50OQ==",
        "ZHNvMTV0bG8=", "NWtvNnBsaHk="
    )

    private val b64Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/="

    /** Base64 decode ala all2.js: blok 4 char, posisi '=' menandai sisa byte. */
    private fun b64DecodeRum(s: String): ByteArray {
        val out = ArrayList<Byte>(s.length * 3 / 4 + 4)
        var i = 0
        while (i < s.length) {
            fun idx(j: Int): Int = if (j < s.length) b64Chars.indexOf(s[j]) else 0
            val c1 = idx(i); val c2 = idx(i + 1); val c3 = idx(i + 2); val c4 = idx(i + 3)
            val v = ((c1 shl 18) or (c2 shl 12) or (c3 shl 6)) or c4
            val b1 = ((v shr 16) and 0xff).toByte()
            val b2 = ((v shr 8) and 0xff).toByte()
            val b3 = (v and 0xff).toByte()
            when {
                c3 == 0x40 -> out += b1
                c4 == 0x40 -> { out += b1; out += b2 }
                else -> { out += b1; out += b2; out += b3 }
            }
            i += 4
        }
        return out.toByteArray()
    }

    /**
     * Unpacker Packer (jsjiami) standar v4 — identik dengan decoder
     * on-page di rumanhua2 (`eval(function(p,a,c,k,e,d){...}(...))`).
     * [keys] = daftar string hasil `.split('|')` di halaman.
     */
    private fun unpackPacked(p: String, a: Int, c: Int, keys: List<String>): String {
        fun enc(x: Int): String {
            val sb = StringBuilder()
            var v = x
            while (true) {
                val r = v % a
                sb.append(if (r > 35) (r + 29).toChar() else "0123456789abcdefghijklmnopqrstuvwxyz"[r])
                v = v / a
                if (v == 0) break
            }
            return sb.reverse().toString()
        }
        val map = HashMap<String, String>(c)
        for (i in 0 until c) {
            val k = if (i < keys.size) keys[i] else ""
            map[enc(i)] = if (k.isNotEmpty()) k else enc(i)
        }
        return Regex("""\b\w+\b""").replace(p) { m -> map[m.value] ?: m.value }
    }

    /**
     * P string di halaman adalah literal JS single-quoted — capture
     * mentahnya masih memuat escape (`\'`, `\\`). Data live 2026-12
     * tidak memuat escape apa pun (unpacker di atas sudah teruji identik
     * dengan eksekusi JS aslinya), tapi escape tetap ditangani supaya
     * varian halaman berikutnya tetap terbaca.
     */
    private fun unescJsSingleQuoted(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (val nx = s[i + 1]) {
                    '\\', '\'' -> { sb.append(nx); i += 2; continue }
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    /** Pipeline all2.js: dari HTML chapter rumanhua2 → daftar URL gambar. */
    private fun decodeRumanhua2Images(html: String): List<String> {
        val dataId = Regex("""readerContainer[^>]*data-id="(\d+)"""")
            .find(html)?.groupValues?.get(1)?.toIntOrNull()
            ?: throw SourceException("Rumanhua2: data-id chapter tidak ditemukan — struktur halaman berubah.")
        if (dataId !in rumKeyB64.indices) {
            throw SourceException("Rumanhua2: data-id $dataId di luar tabel kunci (0–9) — all2.js mungkin ter-update.")
        }
        // Script inline pertama yang mulai dengan eval( = blob Packer yang
        // mendefinisikan __c0rst96.
        val packed = Regex("""<script(?![^>]*src=)[^>]*>([\s\S]*?)</script>""")
            .findAll(html)
            .map { it.groupValues[1] }
            .firstOrNull { it.trimStart().startsWith("eval(") }
            ?: throw SourceException("Rumanhua2: script decode tidak ditemukan — struktur halaman berubah.")
        val m = Regex("""\}\('(.*)',(\d+),(\d+),'(.*)'\.split\('\|'\),0,\{\}\)""", RegexOption.DOT_MATCHES_ALL)
            .find(packed)
            ?: throw SourceException("Rumanhua2: format script Packer tidak dikenali.")
        val unpacked = unpackPacked(
            unescJsSingleQuoted(m.groupValues[1]),
            m.groupValues[2].toInt(),
            m.groupValues[3].toInt(),
            unescJsSingleQuoted(m.groupValues[4]).split('|')
        )
        val payload = Regex("""__c0rst96="([^"]+)"""").find(unpacked)?.groupValues?.get(1)
            ?: throw SourceException("Rumanhua2: payload __c0rst96 tidak ditemukan.")
        val key = String(Base64.decode(rumKeyB64[dataId], Base64.DEFAULT), Charsets.UTF_8)
        val s1 = b64DecodeRum(payload)
        val xored = ByteArray(s1.size) { (s1[it].toInt() xor key[it % key.length].code).toByte() }
        // char 0..255 (setara String.fromCharCode di JS), lalu base64 lagi.
        val xoredStr = String(xored, Charsets.ISO_8859_1)
        val urlsJson = b64DecodeRum(xoredStr).toString(Charsets.UTF_8)
        val urls = Json.parseToJsonElement(urlsJson).jsonArray
            .mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
        if (urls.isEmpty()) throw SourceException("Rumanhua2: daftar gambar kosong setelah decode.")
        return urls
    }

    private suspend fun fetchHtml(url: String, referer: String = "$BASE/"): String =
        try {
            http.getHtmlWithHeaders(url, headers(referer))
        } catch (e: Exception) {
            throw SourceException("Gagal menghubungi Rumanhua: ${e.message}", e)
        }

    private fun decode(s: String) = s.replace("&amp;", "&").replace("\\/", "/")

    override suspend fun search(query: String): List<SearchResult> {
        val html = try {
            http.postForm("$BASE/s", mapOf("k" to query), headers())
        } catch (e: Exception) {
            throw SourceException("Gagal mencari di Rumanhua: ${e.message}", e)
        }
        val out = ArrayList<SearchResult>(30)
        val seen = HashSet<String>()
        for (m in cardRe.findAll(html)) {
            if (out.size >= 30) break
            val code = m.groupValues[1]
            if (!seen.add(code)) continue
            out += SearchResult(
                source = source,
                comicId = code,
                title = cleanText(m.groupValues[3]),
                author = cleanText(m.groupValues[4]),
                coverUrl = decode(m.groupValues[2]),
                seriesUrl = "$BASE/$code/"
            )
        }
        if (out.isEmpty()) throw SourceException("Tidak ada hasil untuk \"$query\"")
        return out
    }

    override suspend fun series(comicId: String): SeriesInfo {
        val html = fetchHtml("$BASE/$comicId/")

        val chapters = ArrayList<Chapter>()
        val seen = HashSet<String>()
        for (m in chapterRe.findAll(html)) {
            val code = m.groupValues[2]
            if (!seen.add(code)) continue
            val name = cleanText(m.groupValues[3])
            chapters += Chapter(
                chapterId = code,
                title = name,
                // Nomor di judul campur aduk (live: "番外06", "第626话 480
                // 天煞噬魂丹", "公告" tanpa angka) — angka pertama judul
                // bukan nomor urut yang aman. chapterNumber null + urutan
                // kronologis menaik dipakai sebagai acuan.
                chapterNumber = null,
                url = "$BASE/$comicId/$code.html"
            )
        }
        // Halaman series hanya memuat ±28 chapter TERBARU; daftar lengkap
        // ada di POST /morechapter {id} (JSON {code:"200", data:[{chapterid,
        // chaptername}]} terurut terbaru dulu, dari sebelum chapter pertama
        // di halaman sampai prolog). Gagalnya tidak fatal: daftar pendek
        // tetap lebih berguna daripada series yang gagal total.
        try {
            val moreJson = http.postForm("$BASE/morechapter", mapOf("id" to comicId), headers())
            val root = Json.parseToJsonElement(moreJson).jsonObject
            if (root["code"]?.jsonPrimitive?.content == "200") {
                val rows = root["data"]?.jsonArray ?: JsonArray(emptyList())
                for (el in rows) {
                    val o = el.jsonObject
                    val code = o["chapterid"]?.jsonPrimitive?.content ?: continue
                    if (!seen.add(code)) continue
                    val name = cleanText(o["chaptername"]?.jsonPrimitive?.content.orEmpty())
                    chapters += Chapter(
                        chapterId = code,
                        title = name.ifBlank { "Chapter $code" },
                        chapterNumber = null,
                        url = "$BASE/$comicId/$code.html"
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // /morechapter down: daftar dari halaman utama tetap dipakai.
        }

        if (chapters.isEmpty()) {
            throw SourceException("Daftar chapter Rumanhua kosong — struktur situs mungkin berubah.")
        }
        // Halaman + /morechapter datang terurut terbaru -> terlama (termasuk
        // 番外 & pengumuman di posisi aslinya); balik supaya menaik.
        val sorted = chapters.reversed()

        val title = Regex("""<h1[^>]*class="name_mh"[^>]*>([^<]+)</h1>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText)
            ?: Regex("""property="og:title"[^>]*content="([^"]+)"""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.substringBefore('_')?.trim()
            ?: "Komik $comicId"
        val cover = Regex("""property="og:image"[^>]*content="([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::decode).orEmpty()
        val author = Regex("""property="og:author"[^>]*content="([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        val status = Regex("""状\s*态[:：]\s*([^<\n]+)""").find(html)
            ?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        val synopsis = Regex("""<p class="content">([^<]+)</p>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText).orEmpty()
            .ifBlank { extractMetaDescription(html) }

        return SeriesInfo(
            source = source,
            comicId = comicId,
            title = title,
            coverUrl = cover,
            author = author,
            status = status,
            synopsis = synopsis,
            latestChapterTitle = sorted.lastOrNull()?.title.orEmpty(),
            chapters = sorted
        )
    }

    override suspend fun seriesIdFromChapterUrl(chapterUrl: String): String? {
        val m = Regex("""/([A-Za-z0-9]{5,10})/[A-Za-z0-9]{5,10}\.html""").find(chapterUrl)
            ?: return null
        return m.groupValues[1]
    }

    override suspend fun chapter(url: String): ChapterPage {
        val m = Regex("""/([A-Za-z0-9]{5,10})/([A-Za-z0-9]{5,10})\.html""").find(url)
            ?: throw SourceException("URL chapter Rumanhua tidak dikenali")
        val comicId = m.groupValues[1]
        val html = fetchHtml("$BASE/$comicId/${m.groupValues[2]}.html")

        // CMS rumanhua2: URL gambar dihasilkan JS halaman (lihat
        // decodeRumanhua2Images). Fallback: URL gambar polos di HTML
        // (template lama / variasi halaman yang memuat data-src langsung).
        val images = try {
            decodeRumanhua2Images(html)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            imageRe.findAll(html).map { decode(it.groupValues[1]) }.distinct().toList()
        }
        if (images.isEmpty()) {
            throw SourceException(
                "Gambar chapter Rumanhua tidak bisa di ekstrak (pipeline decode " +
                    "dan URL langsung kosong). Coba buka chapter lain."
            )
        }
        val comicTitle = Regex("""property="og:comicname"[^>]*content="([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText)
            ?: Regex("""<a href="/$comicId/"[^>]*title="([^"]+)"""").find(html)?.groupValues?.get(1)?.let(::cleanText)
            .orEmpty()
        val chapterTitle = Regex("""<h1 class="chaptername_title"[^>]*>([^<]+)</h1>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText)
            ?: Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.let(::cleanText)
            .orEmpty()
        return ChapterPage(
            source = source,
            comicTitle = comicTitle,
            chapterTitle = chapterTitle,
            images = images.mapIndexed { i, u -> ImageRef(u, i + 1) }
        )
    }
}
