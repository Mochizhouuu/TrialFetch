package com.trialfetch.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray

/**
 * Jjaptoon (짭툰) — domain aktif 2026: prod.jjaptoon009.com.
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
 * Watermark adalah overlay DOM `.reader-watermark` di reader web — gambar
 * yang diunduh aplikasi sudah bersih. Penyembunyian overlay dilakukan di
 * WebViewGuard (lihat injectAntiWatermark).
 */
class JjaptoonSource(private val http: HttpClient) : ComicSource {

    override val source = Source.JJAPTOON

    private companion object {
        const val DEFAULT_ORIGIN = "https://prod.jjaptoon009.com"
        const val FALLBACK_ORIGIN = "https://jjaptoon009.com"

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

    override suspend fun search(query: String): List<SearchResult> {
        val html = fetchHtml(
            "$DEFAULT_ORIGIN/search?q=${query.urlEncode()}",
            DEFAULT_ORIGIN
        )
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
                seriesUrl = "$DEFAULT_ORIGIN$path"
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
        val origin = DEFAULT_ORIGIN
        val html = fetchHtml("$origin/comics/$comicId", origin)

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
        val candidates = listOf(
            "$origin/reader/$comicId/$ord",
            "$DEFAULT_ORIGIN/reader/$comicId/$ord"
        ).distinct()

        var lastError: Exception? = null
        for (pageUrl in candidates) {
            val pageOrigin = originOf(pageUrl)
            val pageHtml = try {
                http.getHtmlWithHeaders(pageUrl, headers(pageOrigin))
            } catch (e: Exception) {
                lastError = e
                continue
            }
            val page = parseChapterImages(pageHtml, comicId, ord)
            if (page != null) return page
            lastError = SourceException("Tidak ada gambar di halaman chapter Jjaptoon.")
        }
        throw lastError ?: SourceException("Chapter Jjaptoon tidak ditemukan")
    }

    private fun parseChapterImages(html: String, comicId: String, ord: String): ChapterPage? {
        val pageTitle = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        val comicTitle = pageTitle.substringBefore(" 무료웹툰").trim()
        val chapterTitle = Regex("""${Regex.escape(comicId)}\s*(\d+)화""")
            .find(pageTitle)?.groupValues?.get(1)?.let { "${it}화" }
            ?: "${ord}화"

        val images = ArrayList<ImageRef>()
        for (tag in imgTagRe.findAll(html).map { it.value }) {
            val src = srcRe.find(tag)?.groupValues?.get(1) ?: continue
            val alt = altRe.find(tag)?.groupValues?.get(1) ?: continue
            // Alt konten berakhir dengan nomor halaman ("... 1화 - 3").
            // Logo/overlay (alt "짭툰 JJAPTOON") tidak berpola begini.
            if (trailingNumRe.find(alt) == null) continue
            val url = when {
                src.startsWith("data:image/") -> src
                src.startsWith("http") -> decodeEntities(src)
                src.startsWith("/") -> originOf(DEFAULT_ORIGIN) + decodeEntities(src)
                else -> continue
            }
            images += ImageRef(url, images.size + 1)
        }
        if (images.isEmpty()) return null
        return ChapterPage(
            source = source,
            comicTitle = comicTitle,
            chapterTitle = chapterTitle,
            images = images
        )
    }
}
