package com.trialfetch.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import android.util.Base64
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.putJsonArray
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Jjaptoon (짭툰) — domain aktif 2026: prod.jjaptoon009.com s.d. 014.
 *
 * Situs ini sekarang Next.js. HTML search/series/chapter tetap server-render,
 * tetapi daftar chapter disimpan di payload `__NUXT_DATA__` (format devalue:
 * tiap nilai adalah indeks ke dalam array). Tidak ada JSON API publik.
 *
 *  - Cari:    GET {origin}/search?q={q}  → kartu `<a class="comic-card group">`
 *  - Series:  GET {origin}/comics/{id}   → chapter dari `__NUXT_DATA__`
 *              (`/reader/{comicId}/{ord}`), metadata dari `<title>`/JSON-LD.
 *  - Chapter: GET {origin}/reader/{comicId}/{ord} → `<img alt="... {n}화 - {hal}">`.
 *              Halaman pertama bisa berupa `data:image/...;base64,` inline.
 *
 * Watermark sekarang disisipkan lewat URL derivatif
 * `/_reader/{lebar}/prod-obj/...`. WebViewGuard menyuntik port userscript
 * anti-watermark v3.6: <img> di-rehost langsung ke host CDN bersih
 * `image-*.jjaptoon.net` (img bebas CORS), dengan crop CSS dari /info.
 */
class JjaptoonSource(private val http: HttpClient) : ComicSource {

    override val source = Source.JJAPTOON

    private companion object {
        const val DEFAULT_ORIGIN = "https://prod.jjaptoon009.com"
        val ORIGIN_CANDIDATES = listOf(
            "https://prod.jjaptoon009.com",
            "https://prod.jjaptoon010.com",
            "https://prod.jjaptoon011.com",
            "https://prod.jjaptoon012.com",
            "https://prod.jjaptoon013.com",
            "https://prod.jjaptoon014.com"
        )

        fun headers(origin: String): Map<String, String> = mapOf(
            "User-Agent" to
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7",
            "Referer" to "$origin/"
        )

        val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }

    private val searchRe = Regex(
        """<a href="(/comics/\d+)" class="comic-card group">[\s\S]*?""" +
            """<img[^>]*src="([^"]+)"[^>]*>[\s\S]*?<h3>([^<]+)</h3>[\s\S]*?<p>([^<]*)</p>""",
        RegexOption.IGNORE_CASE
    )

    private val imgTagRe = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val srcRe = Regex("""\bsrc="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val altRe = Regex("""\balt="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val trailingNumRe = Regex("""\d+\s*$""")
    private val coverRe = Regex("""https://image-[^"'\s]+/prod-obj/[^"'\s]+""")

    private suspend fun fetchHtml(url: String, origin: String): String {
        return try {
            http.getHtmlWithHeaders(url, headers(origin))
        } catch (e: Exception) {
            throw SourceException("Gagal menghubungi Jjaptoon: ${e.message}", e)
        }
    }

    private fun originOf(url: String): String {
        val m = Regex("""^(https?://[^/]*jjaptoon[^/]*)""", RegexOption.IGNORE_CASE).find(url)
        return m?.groupValues?.get(1) ?: DEFAULT_ORIGIN
    }

    private fun decodeEntities(s: String): String = s
        .replace("&amp;", "&")
        .replace("&#39;", "'")
        .replace("&quot;", "\"")

    /** Coba domain aktif berurutan; kembalikan origin yang berhasil. */
    private suspend fun fetchFirst(path: String): Pair<String, String> {
        var last: Exception? = null
        for (origin in ORIGIN_CANDIDATES) {
            try {
                return origin to fetchHtml("$origin$path", origin)
            } catch (e: Exception) {
                last = e
            }
        }
        throw SourceException("Gagal menghubungi Jjaptoon: ${last?.message}")
    }

    override suspend fun search(query: String): List<SearchResult> {
        val (origin, html) = fetchFirst("/search?q=${query.urlEncode()}")
        val out = ArrayList<SearchResult>(30)
        val seen = HashSet<String>()
        for (m in searchRe.findAll(html)) {
            if (out.size >= 30) break
            val path = m.groupValues[1]
            if (!seen.add(path)) continue
            out += SearchResult(
                source = source,
                comicId = path.substringAfterLast("/"),
                title = cleanText(m.groupValues[3]),
                author = cleanText(m.groupValues[4]),
                coverUrl = decodeEntities(m.groupValues[2]).trim(),
                seriesUrl = "$origin$path"
            )
        }
        if (out.isEmpty()) throw SourceException("Tidak ada hasil untuk \"$query\"")
        return out
    }

    /** Baca array devalue Nuxt dari `<script id="__NUXT_DATA__">`. */
    private fun nuxtData(html: String): List<JsonElement>? {
        val m = Regex("""<script[^>]*id="__NUXT_DATA__"[^>]*>([\s\S]*?)</script>""")
            .find(html) ?: return null
        return runCatching {
            json.parseToJsonElement(m.groupValues[1]).jsonArray.toList()
        }.getOrNull()
    }

    /**
     * Devalue menyimpan tiap nilai sekali di array, lalu field mereferensikan
     * indeksnya. Cukup SATU hop: resolusi rekursif salah karena angka literal
     * (mis. ord = 1) juga merupakan indeks array yang valid.
     */
    private fun resolve(data: List<JsonElement>, value: JsonElement?): JsonElement? {
        val idx = (value as? JsonPrimitive)?.intOrNull ?: return value
        return data.getOrNull(idx)
    }

    private fun textOf(data: List<JsonElement>, value: JsonElement?): String =
        (resolve(data, value) as? JsonPrimitive)?.content.orEmpty()

    private fun intOf(data: List<JsonElement>, value: JsonElement?): Int? =
        (resolve(data, value) as? JsonPrimitive)?.intOrNull

    /**
     * SSR hanya menyisipkan 5 URL bertanda tangan. Situs membuat sisanya
     * lewat `/api/file/visitsign` dari `dirRan`/`contentDir`/`dirPre` yang
     * ada di payload Nuxt (chapter 1 = 103 halaman, bukan 5).
     */
    private fun imageKeys(data: List<JsonElement>, ord: String): List<String>? {
        for (v in data) {
            val o = v as? JsonObject ?: continue
            if (!o.containsKey("dirRan") || !o.containsKey("contentDir")) continue
            if (intOf(data, o["ord"])?.toString() != ord) continue
            var dir = textOf(data, o["contentDir"]).trim().trimEnd('/')
            if (dir.isEmpty()) continue
            if (!dir.startsWith("cartoon/")) dir = "cartoon/$dir"
            val count = intOf(data, o["dirRan"]) ?: continue
            if (count <= 0 || count > 2000) continue
            val pre = textOf(data, o["dirPre"]).trim().lowercase().removePrefix(".")
            // sorParams bisa berupa objek devalue (field = indeks) ATAU
            // string JSON literal ('{"image_number_width":3}'). Keduanya
            // harus dibaca dengan cara berbeda.
            val sorResolved = resolve(data, o["sorParams"])
            val sorIsString = sorResolved is JsonPrimitive
            val sor = (sorResolved as? JsonObject)
                ?: (sorResolved as? JsonPrimitive)?.content
                    ?.takeIf { it.trimStart().startsWith("{") }
                    ?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
            val sorFormatsRaw = sor?.get("image_formats")
            val formats = (if (sorIsString) sorFormatsRaw else sorFormatsRaw?.let { resolve(data, it) })
                ?.let { it as? JsonArray }
                ?.mapNotNull { (it as? JsonPrimitive)?.content }
            // visitsign menolak key tanpa padding: situs memakai
            // `sorParams.image_number_width` (mis. 3 -> 001.jpg, bukan 1.jpg).
            val widthRaw = sor?.get("image_number_width")
            val width = ((if (sorIsString) (widthRaw as? JsonPrimitive)?.intOrNull
                else widthRaw?.let { intOf(data, it) }) ?: 1)
                .coerceIn(1, 10)
            val exts = if (pre == "mixed" && formats?.size == count) {
                formats!!
            } else {
                List(count) { if (pre in setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "bmp")) pre else "jpg" }
            }
            return exts.mapIndexed { i, ext ->
                "$dir/${(i + 1).toString().padStart(width, '0')}.$ext"
            }
        }
        return null
    }

    /** Nilai config Nuxt (pubkey/aesKey/aesIv) dari `<script>` halaman. */
    private fun configValue(html: String, key: String): String? =
        Regex("""$key:\s*"([^"]+)"""").find(html)?.groupValues?.get(1)

    private fun aes(keyB64: String, ivB64: String, mode: Int): Cipher {
        val key = SecretKeySpec(Base64.decode(keyB64, Base64.DEFAULT), "AES")
        return Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(mode, key, IvParameterSpec(Base64.decode(ivB64, Base64.DEFAULT)))
        }
    }

    /** `sign` = RSA-PKCS1 encrypt "cartoon" dengan pubkey situs. */
    private fun visitSign(pubB64: String): String {
        val key = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.decode(pubB64, Base64.DEFAULT)))
        return Cipher.getInstance("RSA/ECB/PKCS1Padding").run {
            init(Cipher.ENCRYPT_MODE, key)
            Base64.encodeToString(doFinal("cartoon".toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        }
    }

    /**
     * Protokol visitsign live (terverifikasi): body `{"val": base64(AES(array key))}`,
     * header `sign`, batch 10. Respons `{"data": base64(AES('{"data":[url,...]}'))}`.
     */
    private suspend fun signedImages(
        origin: String,
        keys: List<String>,
        referer: String,
        pageHtml: String
    ): List<String>? {
        if (keys.isEmpty()) return null
        val pub = configValue(pageHtml, "pubkey") ?: return null
        val aesKey = configValue(pageHtml, "aesKey") ?: return null
        val aesIv = configValue(pageHtml, "aesIv") ?: return null
        val sign = runCatching { visitSign(pub) }.getOrNull() ?: return null
        val out = ArrayList<String>(keys.size)
        for (part in keys.chunked(10)) {
            val plain = buildJsonArray { part.forEach { add(it) } }.toString()
            val enc = Base64.encodeToString(
                aes(aesKey, aesIv, Cipher.ENCRYPT_MODE)
                    .doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP
            )
            val raw = try {
                http.postJson(
                    "$origin/api/file/visitsign",
                    """{"val":"$enc"}""",
                    referer = referer,
                    extraHeaders = mapOf(
                        "Origin" to origin,
                        "X-Requested-With" to "XMLHttpRequest",
                        "sign" to sign,
                        "os" to "pc"
                    )
                )
            } catch (e: Exception) {
                return null
            }
            val encrypted = runCatching {
                (json.parseToJsonElement(raw) as? JsonObject)
                    ?.get("data")?.jsonPrimitive?.content
            }.getOrNull() ?: return null
            val text = runCatching {
                String(
                    aes(aesKey, aesIv, Cipher.DECRYPT_MODE)
                        .doFinal(Base64.decode(encrypted, Base64.DEFAULT)),
                    Charsets.UTF_8
                )
            }.getOrNull() ?: return null
            val arr = runCatching {
                (json.parseToJsonElement(text) as? JsonObject)?.get("data")?.jsonArray
            }.getOrNull() ?: return null
            val urls = arr.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf { u -> u.startsWith("http") } }
            if (urls.size != part.size) return null
            out += urls
        }
        return out
    }

    /** Ambil daftar chapter dari payload Nuxt (array objek dengan id/ord/name). */
    private fun chaptersFromNuxt(data: List<JsonElement>, origin: String, comicId: String): List<Chapter> {
        val candidates = data.mapNotNull { el ->
            (el as? JsonArray)?.takeIf { arr ->
                arr.size > 1 && runCatching {
                    val first = resolve(data, arr[0]) as? JsonObject
                    first != null && first.containsKey("id") &&
                        first.containsKey("ord") && first.containsKey("name")
                }.getOrDefault(false)
            }
        }
        val refs = candidates.maxByOrNull { it.size } ?: return emptyList()
        val out = ArrayList<Chapter>(refs.size)
        val seen = HashSet<Int>()
        for (ref in refs) {
            val o = resolve(data, ref) as? JsonObject ?: continue
            val ord = intOf(data, o["ord"]) ?: continue
            if (!seen.add(ord)) continue
            val name = textOf(data, o["name"]).ifBlank { "${ord}화" }
            out += Chapter(
                chapterId = ord.toString(),
                title = cleanText(name),
                chapterNumber = ord,
                url = "$origin/reader/$comicId/$ord"
            )
        }
        // Ascending: chapter 1 dulu (konsisten dengan pilihan default web).
        return out.sortedBy { it.chapterNumber ?: 0 }
    }

    override suspend fun series(comicId: String): SeriesInfo {
        val (origin, html) = fetchFirst("/comics/$comicId")

        val data = nuxtData(html)
        val chapters = if (data != null) chaptersFromNuxt(data, origin, comicId) else emptyList()
        if (chapters.isEmpty()) {
            throw SourceException("Daftar chapter Jjaptoon kosong — struktur situs mungkin berubah.")
        }

        val title = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText)
            ?.substringBefore(" 무료웹툰")?.trim()?.takeIf { it.isNotBlank() }
            ?: "Komik $comicId"
        val author = Regex(""""author":\s*\{\s*"@type"\s*:\s*"Person"\s*,\s*"name"\s*:\s*"([^"]+)"""")
            .find(html)?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        val cover = coverRe.find(html)?.value?.let(::decodeEntities).orEmpty()

        return SeriesInfo(
            source = source,
            comicId = comicId,
            title = title,
            author = author,
            coverUrl = cover,
            synopsis = extractMetaDescription(html),
            latestChapterTitle = chapters.lastOrNull()?.title.orEmpty(),
            chapters = chapters
        )
    }

    override suspend fun chapter(url: String): ChapterPage {
        val m = Regex("""/reader/(\d+)/(\d+)""").find(url)
            ?: throw SourceException("URL chapter Jjaptoon tidak dikenali (pakai /reader/{comic}/{n})")
        val comicId = m.groupValues[1]
        val ord = m.groupValues[2]
        val origin = originOf(url)
        val candidates = (listOf(origin) + ORIGIN_CANDIDATES)
            .map { "$it/reader/$comicId/$ord" }
            .distinct()

        var lastError: Exception? = null
        for (pageUrl in candidates) {
            val pageOrigin = originOf(pageUrl)
            val pageHtml = try {
                http.getHtmlWithHeaders(pageUrl, headers(pageOrigin))
            } catch (e: Exception) {
                lastError = e
                continue
            }
            val page = parseChapterImages(pageHtml, comicId, ord, pageOrigin)
            if (page != null) return page
            lastError = SourceException("Tidak ada gambar di halaman chapter Jjaptoon.")
        }
        throw lastError ?: SourceException("Chapter Jjaptoon tidak ditemukan")
    }

    /**
     * Ubah URL derivatif reader `/_reader/{w}/tile/{n}/prod-obj/...` menjadi
     * URL raw bersih di host CDN gambar (pembaca: image*.jjaptoon.net).
     * Query tanda tangan dipertahankan; terbukti balas 200 image/jpeg bersih,
     * sedangkan URL derivatif yang sama di origin situs balas WebP ber-watermark.
     */
    private fun cleanReaderUrl(src: String, origin: String, html: String): String? {
        val decoded = decodeEntities(src)
        if (decoded.startsWith("data:image/")) return decoded
        val readerPrefix = Regex("""\/_reader\/\d+(?:\/r2)?(?:\/tile\/\d+)?(?:\/info)?(?=\/prod-obj\/)""")
        val rawHost = Regex("""(image-[a-z0-9-]+\.jjaptoon\.net)""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1) ?: "image-e9a3dae.jjaptoon.net"
        if (readerPrefix.containsMatchIn(decoded)) {
            val path = readerPrefix.replaceFirst(decoded, "")
            val pathOnly = path.replace(Regex("""^https?://[^/]+"""), "")
            return "https://$rawHost$pathOnly"
        }
        return when {
            decoded.startsWith("http") -> decoded
            decoded.startsWith("/") -> origin + decoded
            else -> null
        }
    }

    private suspend fun parseChapterImages(
        html: String,
        comicId: String,
        ord: String,
        origin: String
    ): ChapterPage? {
        val pageTitle = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        val comicTitle = pageTitle.substringBefore(" 무료웹툰").trim()
        val chapterTitle = Regex("""${Regex.escape(comicId)}\s*(\d+)화""")
            .find(pageTitle)?.groupValues?.get(1)?.let { "${it}화" }
            ?: "${ord}화"

        // Fallback: 5 URL yang memang dirender server (halaman pertama bisa
        // berupa data: inline). Dipakai kalau endpoint tanda tangan gagal.
        val fallback = ArrayList<String>()
        for (tag in imgTagRe.findAll(html).map { it.value }) {
            val src = srcRe.find(tag)?.groupValues?.get(1) ?: continue
            val alt = altRe.find(tag)?.groupValues?.get(1) ?: continue
            if (trailingNumRe.find(alt) == null) continue
            val url = cleanReaderUrl(src, origin, html) ?: continue
            fallback += url
        }

        // Jalur utama: minta tanda tangan untuk SEMUA halaman (dirRan),
        // bukan hanya 5 yang disisipkan SSR.
        val keys = nuxtData(html)?.let { imageKeys(it, ord) }
        val signed = keys?.let { signedImages(origin, it, "$origin/reader/$comicId/$ord", html) }
        val urls = if (!signed.isNullOrEmpty()) signed else fallback
        if (urls.isEmpty()) return null
        val images = urls.mapIndexed { i, u -> ImageRef(u, i + 1) }
        return ChapterPage(
            source = source,
            comicTitle = comicTitle,
            chapterTitle = chapterTitle,
            images = images
        )
    }
}
