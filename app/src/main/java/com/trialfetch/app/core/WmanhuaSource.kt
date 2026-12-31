package com.trialfetch.app.core

import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * wmanhua.com — sumber paling "jujur": tidak ada enkripsi maupun signing.
 * Halaman chapter memblok dua variabel JS polos:
 *   var num  = eval("239")              → jumlah halaman
 *   var pasd = "https://.../{uuid}/"    → folder dasar
 * URL gambar = ${pasd}{i}.webp untuk i = 1..num.
 */
class WmanhuaSource(private val http: HttpClient) : ComicSource {

    override val source = Source.WMANHUA
    private val base = "https://www.wmanhua.com"

    // Situs diredesain (aset CSS v20261027): kartu hasil kini
    // <a class="book" href="/comic/{id}.html"> dengan cover sebagai
    // background-image pada <div class="thumb">, judul di <h3>.
    private val cardRe = Regex(
        """<a class="book" href="/comic/([a-z0-9-]+)\.html">[\s\S]{0,450}?<h3>([^<]+)</h3>""",
        RegexOption.IGNORE_CASE
    )
    private val cardCoverRe = Regex("""background-image:\s*url\(['"]([^'"]+)['"]\)""")
    private val numRe = Regex("""var\s+num\s*=\s*eval\(\s*["'](\d+)["']\s*\)""")
    private val pasdRe = Regex("""var\s+pasd\s*=\s*["']([^"']+)["']""")

    // Struktur chapter BARU (Nov 2026): jumlah halaman dan folder gambar
    // tidak lagi lewat num/pasd, melainkan:
    //   var totalPages = parseInt('14');
    //   var imgBaseUrl = 'https://image4.wmanhua.com/mh/{folder}/' + ('{uuid}' || 'judul') + '/';
    // URL gambar = {imgBaseUrl}{halaman}.webp untuk halaman 1..totalPages.
    private val totalPagesRe = Regex("""var\s+totalPages\s*=\s*parseInt\(\s*["'](\d+)["']\s*\)""")
    // Situs memakai `('{uuid}' || '{judul}')`. JS memilih operand KIRI
    // karena UUID selalu truthy; kanan dipakai hanya kalau kiri kosong.
    private val imgBaseRe = Regex(
        """var\s+imgBaseUrl\s*=\s*'([^']*)'\s*\+\s*\('([^']*)'\s*\|\|\s*'([^']*)'[^)]*\)\s*\+\s*'([^']*)'"""
    )

    /**
     * Cari `data-source-base="https://image4.wmanhua.com"` di halaman —
     * ini host default yang dipakai `source-lines.js` (dapat di-override
     * user via localStorage, tapi default host-nya selalu ada di HTML).
     * Kalau tidak ketemu, fallback ke image4.wmanhua.com.
     */
    private fun sourceLinesHost(html: String): String =
        Regex("""data-source-base="(https?://[^"]+)"""")
            .find(html)?.groupValues?.get(1)?.trimEnd('/')
            ?: "https://image4.wmanhua.com"

    // Judul komik & chapter eksplisit di halaman baru
    // (fallback lama: parsing <title> "第N页 {komik} - ...").
    private val contentTitleRe = Regex("""var\s+contentTitle\s*=\s*'([^']+)'""")
    private val chapterNameRe = Regex("""var\s+chapterName\s*=\s*'([^']+)'""")

    override suspend fun search(query: String): List<SearchResult> {
        val searchUrl = "$base/search?query=${query.urlEncode()}"
        // Server kadang membalas 200 dengan body 0 byte ( transient ).
        // Satu retry setelah jeda singkat cukup tanpa menggugurkan sumber.
        var html = try {
            http.getHtml(searchUrl, referer = "$base/")
        } catch (e: Exception) {
            throw SourceException("Gagal mencari di Wmanhua: ${e.message}", e)
        }
        if (html.isBlank()) {
            delay(700)
            html = try {
                http.getHtml(searchUrl, referer = "$base/")
            } catch (e: Exception) {
                throw SourceException("Gagal mencari di Wmanhua: ${e.message}", e)
            }
        }
        val results = cardRe.findAll(html).map { m ->
            val block = m.value
            SearchResult(
                source = source,
                comicId = m.groupValues[1],
                title = cleanText(m.groupValues[2]),
                coverUrl = cardCoverRe.find(block)?.groupValues?.get(1).orEmpty(),
                seriesUrl = "$base/comic/${m.groupValues[1]}.html"
            )
        }.distinctBy { it.comicId }.toList()

        // Cocok samar masih diterima; yang mengandung kata kunci utuh
        // paling atas (simpul 24 item silang sumber "beganikata-kata" saja).
        if (results.isNotEmpty()) {
            val exact = results.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.comicId.contains(query, ignoreCase = true)
            }
            val fin = exact + results.filter { u -> exact.none { it.comicId == u.comicId } }
            return fin.take(30)
        }

        if (results.isEmpty()) {
            throw SourceException(
                "Tidak ada hasil untuk \"$query\". " +
                "Situs ini kadang membalas kosong untuk kueri tanpa hasil."
            )
        }
        return results.take(30)
    }

    override suspend fun series(comicId: String): SeriesInfo {
        val html = try {
            http.getHtml("$base/comic/$comicId.html", referer = "$base/")
        } catch (e: Exception) {
            throw SourceException("Gagal mengambil daftar chapter: ${e.message}", e)
        }

        val title = Regex("""<h1[^>]*>\s*([^<]+?)\s*</h1>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText) ?: comicId
        val cover = Regex("""class="cover"[^>]*style="background-image:\s*url\(['"]([^'"]+)['"]\)""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)
            ?: Regex("""<img[^>]*data-src="([^"]+)"[^>]*class="[^"]*cover""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)
            ?: Regex("""class="[^"]*cover[^"]*"[^>]*data-src="([^"]+)"""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)
            ?: Regex("""property="og:image"[^>]*content="([^"]+)"""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)
            ?: ""

        // Halaman seri hanya merender ~24 chapter terbaru; sisanya diambil
        // dari endpoint JSON internal yang mengembalikan SEMUA chapter
        // sekaligus (POST /comic/{id} body {}).
        val chapters = fetchAllChapters(comicId, html)

        if (chapters.isEmpty()) {
            throw SourceException("Daftar chapter kosong.")
        }
        // Urutan baku aplikasi: MENAIK (lama → baru) = urutan baca. UI
        // menormalisasi daftar dengan mengurutkan chapterNumber lalu
        // me-reverse untuk mode "terbaru di atas"; "Mulai baca" memakai
        // item pertama, dan navigasi prev/next reader memakai urutan
        // sumber sebagai fallback. `id` adalah primary key DB yang naik
        // seiring urutan unggah (live 31-Des: array API sudah menaik;
        // HTML fallback justru menurun, jadi harus di-sort). toLongOrNull
        // agar aman bila id melewati batas Int.
        val sorted: List<Chapter> = chapters.sortedBy { chapter ->
            chapter.chapterId.toLongOrNull() ?: Long.MAX_VALUE
        }

        return SeriesInfo(
            source = source,
            comicId = comicId,
            title = title,
            synopsis = extractMetaDescription(html),
            coverUrl = cover,
            latestChapterTitle = sorted.lastOrNull()?.title.orEmpty(),
            chapters = sorted
        )
    }

    private suspend fun fetchAllChapters(comicId: String, fallbackHtml: String): List<Chapter> {
        // API series hanya menerima comicId NUMERIK: comic berslug (varian
        // "高清版", mis. "doupocangqiong") dibalas {"code":50,"message":
        // "路由参数错误！"}. ContentId numeriknya diambil dari link chapter
        // di halaman HTML (/chapter/{contentId}-{chapterId}.html), lalu
        // dipakai untuk POST API.
        val apiId = if (comicId.all { it.isDigit() }) comicId else
            Regex("""/chapter/(\d+)-[a-z0-9-]+\.html""", RegexOption.IGNORE_CASE)
                .find(fallbackHtml)?.groupValues?.get(1) ?: comicId
        runCatching {
            val json = http.postJson("$base/comic/$apiId", "{}", referer = "$base/comic/$comicId.html")
            val root = Json.parseToJsonElement(json).jsonObject
            if (root["code"]?.jsonPrimitive?.content == "0") {
                val list = root["data"]?.jsonObject?.get("chapters")
                    ?.let { Json.parseToJsonElement(it.toString()).jsonArray }
                    .orEmpty()
                return list.mapNotNull { el ->
                    val o = el.jsonObject
                    val contentId = o["contentId"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val name = o["chapterName"]?.jsonPrimitive?.content.orEmpty()
                    // PENTING: `chapterNum` dari API adalah JUMLAH HALAMAN
                    // chapter (live 31-Des: "第01話" → 46, "第02話" → 38),
                    // bukan nomor urut chapter. Jangan diisi ke
                    // Chapter.chapterNumber: UI memakainya untuk mengurutkan
                    // daftar, label "Chapter N", dan navigasi prev/next
                    // reader — akibatnya daftar terurut acak menurut jumlah
                    // halaman. Biarkan null; urutan memakai urutan array API
                    // (menaik = urutan baca), dirapikan di series().
                    Chapter(
                        chapterId = id,
                        title = cleanText(name).ifBlank { "Chapter $id" },
                        url = "$base/chapter/$contentId-$id.html"
                    )
                }
            }
        }
        // Fallback: daftar chapter langsung dari HTML halaman series.
        // contentId dan id boleh non-digit (slug seperti "doupocangqiong").
        val re = Regex(
            """<a[^>]+href="/chapter/([a-z0-9-]+)-([a-z0-9-]+)\.html"[^>]*>([\s\S]{0,120}?)</a>""",
            RegexOption.IGNORE_CASE
        )
        return re.findAll(fallbackHtml).map { m ->
            // groupValues[2] = id chapter (primary key), BUKAN nomor chapter
            // → jangan diisi ke chapterNumber; urutan dirapikan di series().
            Chapter(
                chapterId = m.groupValues[2],
                title = cleanText(m.groupValues[3].replace(Regex("<[^>]+>"), " "))
                    .ifBlank { "Chapter ${m.groupValues[2]}" },
                url = "$base/chapter/${m.groupValues[1]}-${m.groupValues[2]}.html"
            )
        }.distinctBy { it.chapterId }.toList()
    }

    override suspend fun seriesIdFromChapterUrl(chapterUrl: String): String? {
        // URL chapter /chapter/{contentId}-{id}.html — contentId adalah comicId
        // (bisa digit atau slug).
        return Regex(
            """/chapter/([a-z0-9-]+)-[a-z0-9-]+""",
            RegexOption.IGNORE_CASE
        ).find(chapterUrl)?.groupValues?.get(1)
    }

    override suspend fun chapter(url: String): ChapterPage {
        val absolute = if (url.startsWith("http")) url else "$base$url"
        val html = try {
            http.getHtml(absolute, referer = "$base/")
        } catch (e: Exception) {
            throw SourceException("Gagal mengambil chapter: ${e.message}", e)
        }

        // Gambar Wmanhua: struktur (Nov 2026) = totalPages + imgBaseUrl.
        // url = lineHost (default https://image4.wmanhua.com, bisa diganti
        // oleh /api/source-lines/{id}) + path relatif.
        val imgHost = sourceLinesHost(html)
        val numNew = totalPagesRe.find(html)?.groupValues?.get(1)?.toIntOrNull()
        val baseNew = imgBaseRe.find(html)?.let { m ->
            val folder = m.groupValues[2].ifBlank { m.groupValues[3] }
            val p = m.groupValues[1] + folder + m.groupValues[4]
            // p = "https://image4.wmanhua.com/mh/{id}/{sub}/" — ambil mulai /mh/
            val relPath = "/mh/" + p.substringAfter("/mh/", "")
            "$imgHost$relPath"
        }
        // Struktur LAMA: num = eval(...) + pasd = folder dasar.
        val num = numNew ?: numRe.find(html)?.groupValues?.get(1)?.toIntOrNull()
        val pasd = baseNew ?: pasdRe.find(html)?.groupValues?.get(1)
        if (num == null || pasd == null) {
            throw SourceException(
                "Variabel jumlah halaman/folder gambar tidak ditemukan — " +
                    "struktur situs berubah?"
            )
        }
        if (num <= 0) throw SourceException("Jumlah halaman tidak valid: $num")

        val folder = if (pasd.endsWith("/")) pasd else "$pasd/"
        // Judul eksplisit di halaman baru; fallback lama: <title> berformat
        // "{chapter} {komik} - ...".
        val pageTitle = Regex("""<title>\s*([\s\S]*?)\s*</title>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)
            ?.replace(Regex("""\s*\|\s*W漫画\s*$"""), "")
            ?.let(::cleanText).orEmpty()
        val first = pageTitle.substringBefore(" - ").trim()
        val spaceIdx = first.indexOf(' ')
        val comicTitle = contentTitleRe.find(html)?.groupValues?.get(1)?.let(::cleanText)
            ?: if (spaceIdx > -1) first.drop(spaceIdx + 1).trim() else ""
        val chapterTitle = chapterNameRe.find(html)?.groupValues?.get(1)?.let(::cleanText)
            ?: if (spaceIdx > -1) first.take(spaceIdx) else first

        val images = (1..num).map { i -> ImageRef("$folder$i.webp", i) }

        return ChapterPage(
            source = source,
            comicTitle = comicTitle,
            chapterTitle = chapterTitle,
            images = images
        )
    }
}
