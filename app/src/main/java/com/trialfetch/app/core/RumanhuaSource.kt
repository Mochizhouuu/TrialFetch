package com.trialfetch.app.core

/**
 * Rumanhua (如漫画).
 *
 * Domain lama `rumanhua.org` sudah NXDOMAIN. Situs pindah ke
 * `rumanhua2.com` dengan CMS berbeda (belum punya sertifikat HTTPS yang
 * cocok, jadi memakai HTTP — izin cleartext HANYA untuk host ini ada di
 * res/xml/network_security_config.xml).
 *
 *  - Cari:    POST {base}/s  field `k={q}` (GET /search?key= sudah 404).
 *  - Series:  GET {base}/{kode}/  dengan chapter /{kode}/{chapterKode}.html.
 *  - Chapter: halaman tidak lagi memakai blob `params`; daftar gambar
 *             diambil lewat JS memakai `data_url` + `secretData`. Jika tidak
 *             ada URL gambar yang bisa diekstrak, beri error yang jelas.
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
                chapterNumber = Regex("""\d+""").find(name)?.value?.toIntOrNull(),
                url = "$BASE/$comicId/$code.html"
            )
        }
        if (chapters.isEmpty()) {
            throw SourceException("Daftar chapter Rumanhua kosong — struktur situs mungkin berubah.")
        }
        val sorted = chapters.sortedByDescending { it.chapterNumber ?: 0 }

        val title = Regex("""<h1[^>]*class="name_mh"[^>]*>([^<]+)</h1>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText)
            ?: Regex("""property="og:comicname"[^>]*content="([^"]+)"""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.let(::cleanText)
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
            latestChapterTitle = sorted.firstOrNull()?.title.orEmpty(),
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

        // CMS baru memuat daftar gambar lewat JS (data_url + secretData),
        // bukan blob `params`. Pakai URL gambar absolut yang masih tersedia
        // di HTML; kalau tidak ada, laporkan dengan jelas.
        val images = imageRe.findAll(html)
            .map { decode(it.groupValues[1]) }
            .distinct()
            .toList()
        if (images.isEmpty()) {
            throw SourceException(
                "Gambar chapter Rumanhua dimuat lewat host JS yang tidak merespons. " +
                    "Coba buka lewat WebView atau pilih chapter lain."
            )
        }
        val pageTitle = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        return ChapterPage(
            source = source,
            comicTitle = Regex("""property="og:comicname"[^>]*content="([^"]+)"""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.let(::cleanText).orEmpty(),
            chapterTitle = pageTitle.substringBefore("_").trim().ifBlank { "Chapter" },
            images = images.mapIndexed { i, u -> ImageRef(u, i + 1) }
        )
    }
}
