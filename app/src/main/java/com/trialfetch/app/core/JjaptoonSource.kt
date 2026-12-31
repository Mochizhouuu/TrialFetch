package com.trialfetch.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import android.util.Base64
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Jjaptoon (짭툰) — domain aktif 2026-12: www.jjaptoon012.com (utama;
 * www.011 redirect ke sini), www.jjaptoon011.com, prod.jjaptoon010/009
 * (masih hidup). Domain lama prod.011-014 & www.009 sudah mati
 * (NXDOMAIN/525/404).
 *
 * PENTING: POST /api/file/visitsign ke www.011 di-redirect ke www.012
 * dan OkHttp men-downgrade POST 301/302 menjadi GET → 405. Karena itu
 * www.012 harus dicoba pertama / ada di daftar kandidat chapter().
 *
 * Situs ini Next.js/Nuxt. HTML search/series tetap server-render, tetapi
 * daftar chapter + metadata image disimpan di payload `__NUXT_DATA__`
 * (format devalue: tiap nilai adalah indeks ke dalam array). Tidak ada JSON
 * API publik untuk gambar.
 *
 *  - Cari:    GET {origin}/search?q={q}  → kartu `<a class="comic-card group">`
 *  - Series:  GET {origin}/comics/{id}   → daftar chapter dari `__NUXT_DATA__`,
 *              judul + config kripto (pubkey/aesKey/aesIv) dari HTML.
 *  - Gambar:  metadata chapter (contentDir/dirRan/dirPre/sorParams) diambil
 *            dari endpoint JSON resmi site, GET {origin}/reader-start?toonId={id}
 *            &ord={n}&client=1 — pendekatan yang sama dengan userscript
 *            jjaptoon-save-chapter (endpoint yang dipakai reader-nya sendiri).
 *            Payload Nuxt halaman series jadi FALLBACK bila endpoint ini mati.
 *            URL bersih: POST {origin}/api/file/visitsign (RSA-PKCS1 "cartoon"
 *            di header `sign`, body {val: base64(AES-CBC(array kunci))},
 *            respons terenkripsi AES) — satu-satunya jalur byte bersih.
 *            URL signed hidup ±1 jam (X-Amz-Expires: 3600).
 *
 * Catatan: situs memasang watermark di URL derivatif `/_reader/{w}/prod-obj/...`
 * dan host raw `image-*.jjaptoon.net` kini ikut menyajikan versi ber-watermark
 * bila diberi signature reader. Jalur bersih = URL signed hasil visitsign
 * (JPEG asli, tanpa logo Jjaptoon) — terverifikasi live 2026-12 di 011.
 * Build baru site (2026-12-23) menambah pipeline tile/derivative + R2
 * (readerImageSourceOrigin), namun metadata & protokol visitsign tidak berubah.
 */
class JjaptoonSource(private val http: HttpClient) : ComicSource {

    override val source = Source.JJAPTOON

    private companion object {
        const val DEFAULT_ORIGIN = "https://www.jjaptoon012.com"
        val ORIGIN_CANDIDATES = listOf(
            "https://www.jjaptoon012.com",
            "https://www.jjaptoon011.com",
            "https://prod.jjaptoon010.com",
            "https://prod.jjaptoon009.com"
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

    /**
     * Daftar chapter lengkap dari endpoint resmi situs:
     * `GET /api/toons/itemlist?toonId={id}&offset={n}&limit=100&sort=ord`
     * dengan header `sign` (RSA-PKCS1 "cartoon") + `os: pc`.
     * Respons `{code, data: base64(AES-CBC({data:{rows,total}}))}` — protokol
     * kripto sama dengan visitsign. Live 2026-12: /comics/2531 punya 220
     * chapter (3 halaman), sedangkan payload Nuxt hanya memuat 100 chapter
     * terbaru (ord 121..223).
     */
    private suspend fun chaptersFromApi(
        origin: String,
        pageHtml: String,
        comicId: String
    ): List<Chapter>? {
        val pub = configValue(pageHtml, "pubkey") ?: return null
        val aesKey = configValue(pageHtml, "aesKey") ?: return null
        val aesIv = configValue(pageHtml, "aesIv") ?: return null
        val sign = runCatching { visitSign(pub) }.getOrNull() ?: return null
        val headers = mapOf(
            "User-Agent" to
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7",
            "Referer" to "$origin/comics/$comicId",
            "os" to "pc",
            "sign" to sign
        )
        val out = LinkedHashMap<Int, Chapter>()
        var offset = 0
        var total = Int.MAX_VALUE
        var guard = 0
        while (guard < 30) {
            guard++
            val raw = http.getHtmlWithHeaders(
                "$origin/api/toons/itemlist?toonId=$comicId&offset=$offset&limit=100&sort=ord",
                headers
            )
            val body = runCatching { json.parseToJsonElement(raw) as? JsonObject }
                .getOrNull() ?: return null
            val enc = (body["data"] as? JsonPrimitive)?.content ?: return null
            val plain = runCatching {
                String(
                    aes(aesKey, aesIv, Cipher.DECRYPT_MODE)
                        .doFinal(Base64.decode(enc, Base64.DEFAULT)),
                    Charsets.UTF_8
                )
            }.getOrNull() ?: return null
            val root = runCatching { json.parseToJsonElement(plain) as? JsonObject }
                .getOrNull() ?: return null
            val payload = root["data"] as? JsonObject ?: return null
            val rows = payload["rows"] as? JsonArray ?: return null
            total = (payload["total"] as? JsonPrimitive)?.intOrNull ?: rows.size
            for (el in rows) {
                val o = el as? JsonObject ?: continue
                val ord = (o["ord"] as? JsonPrimitive)?.intOrNull ?: continue
                if (out.containsKey(ord)) continue
                val name = (o["name"] as? JsonPrimitive)?.content.orEmpty()
                out[ord] = Chapter(
                    chapterId = ord.toString(),
                    title = cleanText(name.ifBlank { "${ord}화" }),
                    chapterNumber = ord,
                    url = "$origin/reader/$comicId/$ord"
                )
            }
            offset += rows.size
            if (rows.isEmpty() || offset >= total) break
        }
        return out.values.sortedBy { it.chapterNumber ?: Int.MAX_VALUE }
    }

    override suspend fun series(comicId: String): SeriesInfo {
        val (origin, html) = fetchFirst("/comics/$comicId")

        val data = nuxtData(html)
        val fromNuxt = if (data != null) chaptersFromNuxt(data, origin, comicId) else emptyList()
        // Utamakan API resmi (semua chapter); fallback payload Nuxt (100 terbaru)
        // bila API gagal.
        val fromApi = try {
            chaptersFromApi(origin, html, comicId).orEmpty()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val merged = LinkedHashMap<String, Chapter>()
        for (c in fromApi) merged[c.chapterId] = c
        for (c in fromNuxt) merged.putIfAbsent(c.chapterId, c)
        val chapters = merged.values.sortedBy { it.chapterNumber ?: Int.MAX_VALUE }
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
        val candidates = (listOf(origin) + ORIGIN_CANDIDATES).distinct()

        var lastError: Exception? = null
        for (candOrigin in candidates) {
            val refererUrl = "$candOrigin/reader/$comicId/$ord"
            // Halaman series: judul komik, config kripto, dan payload Nuxt
            // (fallback kunci bila /reader-start tidak bisa dipakai).
            val pageHtml = try {
                http.getHtmlWithHeaders("$candOrigin/comics/$comicId", headers(candOrigin))
            } catch (e: Exception) {
                lastError = e
                continue
            }

            // PRIMARY — pendekatan userscript: endpoint JSON resmi site.
            val rsBody = try {
                http.getHtmlWithHeaders(
                    "$candOrigin/reader-start?toonId=$comicId&ord=$ord&client=1",
                    headers(candOrigin) + ("Accept" to "application/json, text/plain, */*")
                )
            } catch (e: Exception) {
                null
            }
            val rsChapter = (rsBody?.let {
                runCatching { json.parseToJsonElement(it) }.getOrNull()
            } as? JsonObject)?.get("chapter") as? JsonObject

            val data = nuxtData(pageHtml)
            // PRIMARY — pendekatan userscript: kunci dari /reader-start.
            // FALLBACK — payload Nuxt halaman series bila reader-start kosong
            // atau metadatanya tidak valid.
            val keys = rsChapter?.let { keysFromReaderStart(it) }
                ?: data?.let { imageKeys(it, ord) }
            val chapterTitle = (rsChapter?.get("name")?.jsonPrimitive?.content?.trim()
                ?.ifBlank { null }
                ?: data?.let { chapterNameOf(it, ord) }
                ?: "${ord}화")
            if (keys == null) {
                lastError = SourceException(
                    "Kunci image chapter Jjaptoon tidak ditemukan (reader-start & Nuxt)."
                )
                continue
            }

            val comicTitle = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
                .find(pageHtml)?.groupValues?.get(1)?.let(::cleanText)
                ?.substringBefore(" 무료웹툰")?.trim()?.takeIf { it.isNotBlank() }
                ?: "Komik $comicId"
            val urls = signedImages(candOrigin, keys, refererUrl, pageHtml)
            if (urls == null) {
                lastError = SourceException("Tanda tangan image Jjaptoon gagal (visitsign).")
                continue
            }
            return ChapterPage(
                source = source,
                comicTitle = comicTitle,
                chapterTitle = chapterTitle,
                images = urls.mapIndexed { i, u -> ImageRef(u, i + 1) }
            )
        }
        throw lastError ?: SourceException("Chapter Jjaptoon tidak ditemukan")
    }

    /** Nama chapter dari payload Nuxt (objek {ord, name}); null bila tak ada. */
    private fun chapterNameOf(data: List<JsonElement>, ord: String): String? {
        for (v in data) {
            val o = v as? JsonObject ?: continue
            if (!o.containsKey("ord") || !o.containsKey("name")) continue
            if (intOf(data, o["ord"])?.toString() != ord) continue
            return textOf(data, o["name"]).ifBlank { null }
        }
        return null
    }

    /**
     * Kunci image dari respons /reader-start (pendekatan userscript
     * jjaptoon-save-chapter). Persiapan mengikuti builder resmi site:
     *  - contentDir dinormalisasi ke "cartoon/upload/..." (mengesankan
     *    "upload/..." jadi "cartoon/upload/..."), divalidasi per-segmen;
     *  - dirPre "mixed" → ekstensi per-halaman dari sorParams.image_formats,
     *    selain itu ekstensi tetap (default "webp" bila tak dikenal);
     *  - padding 3 digit HANYA bila sorParams.image_number_width == 3
     *    (builder site membulatkan ke pad-3, bukan ke lebar apa pun).
     * Null bila metadata tidak valid.
     */
    private fun keysFromReaderStart(ch: JsonObject): List<String>? {
        var dir = (ch["contentDir"]?.jsonPrimitive?.content ?: "").trim().trimEnd('/')
        if (dir.isEmpty()) return null
        if (dir.startsWith("upload/")) dir = "cartoon/$dir"
        if (!dir.startsWith("cartoon/upload/")) return null
        val segs = dir.removePrefix("cartoon/upload/").split('/')
        val segBad = segs.any {
            it.isBlank() || it == "." || it == ".." ||
                it.any { c -> c == '\\' || c == '%' || c == '\u0000' || c in '\u0001'..'\u001f' || c in '\u007f'..'\u009f' }
        }
        val asciiBad = segs.size != 2 && segs.any { !it.matches(Regex("[A-Za-z0-9_-]+")) }
        if (segBad || asciiBad) return null

        val preRaw = (ch["dirPre"]?.jsonPrimitive?.content ?: "")
            .trim().lowercase().removePrefix(".")
        val pre = if (preRaw == "mixed") "mixed"
            else if (preRaw in setOf("avif", "bmp", "gif", "jpg", "jpeg", "png", "webp")) preRaw
            else "webp"
        val total = (ch["dirRan"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 2000)
        if (total == 0) return null

        val sor = when (val el = ch["sorParams"]) {
            is JsonObject -> el
            is JsonPrimitive -> runCatching { json.parseToJsonElement(el.content) }
                .getOrNull() as? JsonObject
            else -> null
        }
        val pad3 = sor?.get("image_number_width")?.jsonPrimitive?.intOrNull == 3
        val validExt = setOf("avif", "bmp", "gif", "jpg", "jpeg", "png", "webp")
        val formats = if (pre == "mixed")
            sor?.get("image_formats")?.jsonArray
                ?.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf { c -> c in validExt } }
                ?.takeIf { it.size == total && it.none { e -> e == null } }
        else null

        val exts = if (formats != null) formats else List(total) { pre }
        return (1..total).map { i ->
            "$dir/${if (pad3) i.toString().padStart(3, '0') else i}.${exts[i - 1]}"
        }
    }
}
