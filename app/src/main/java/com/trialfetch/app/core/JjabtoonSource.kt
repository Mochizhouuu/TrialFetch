package com.trialfetch.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Jjabtoon.
 *
 * Situs BEDA dari jjaptoon (bukan varian domain). Arsitekturnya REST JSON
 * bersih, jadi tidak perlu scrape HTML sama sekali. Diport dari Trial Fetch
 * web (worker.js: searchJjabtoon + handler episode).
 *
 *  - Cari:    GET {origin}/api/webtoons?search={q}
 *  - Series:  GET {origin}/api/webtoons/{id}  (metadata)
 *             GET {origin}/api/webtoons/{id}/episodes  (daftar episode)
 *  - Chapter: GET {origin}/api/episodes/{episodeId}  (images + sortOrder)
 *
 * Domain API bernomor (jjabtoon002.com, dst) dan bisa mati (522); domain
 * CDN gambar juga bernomor (jjabtoon004.com/cdn/...). API mengembalikan
 * URL gambar/cover absolut, jadi host CDN tidak perlu di-hardcode.
 */
class JjabtoonSource(private val http: HttpClient) : ComicSource {

    override val source = Source.JJABTOON

    private companion object {
        // Host API yang diketahui hidup; dicoba berurutan.
        val API_ORIGINS = listOf(
            "https://jjabtoon002.com",
            "https://jjabtoon004.com",
            "https://jjabtoon001.com"
        )
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"

        fun apiHeaders(origin: String): Map<String, String> = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "User-Agent" to DESKTOP_UA,
            "Referer" to "$origin/"
        )

        val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }

    private suspend fun getJson(url: String, origin: String): String {
        return try {
            http.getHtmlWithHeaders(url, apiHeaders(origin))
        } catch (e: Exception) {
            throw SourceException("Gagal menghubungi Jjabtoon: ${e.message}", e)
        }
    }

    /** Host API yang pertama berhasil (origin hidup bisa berganti). */
    private suspend fun resolveOrigin(): String {
        for (origin in API_ORIGINS) {
            val ok = runCatching {
                getJson("$origin/api/webtoons?limit=1", origin)
            }.isSuccess
            if (ok) return origin
        }
        throw SourceException("Semua host API Jjabtoon tidak bisa dihubungi.")
    }

    override suspend fun search(query: String): List<SearchResult> {
        val origin = resolveOrigin()
        val body = getJson(
            "$origin/api/webtoons?search=${query.urlEncode()}",
            origin
        )
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: throw SourceException("Respons pencarian Jjabtoon tidak dikenali")
        if (root["success"]?.jsonPrimitive?.content != "true") {
            throw SourceException("Pencarian Jjabtoon ditolak server")
        }
        val data = root["data"]?.jsonArray ?: return emptyList()

        val out = ArrayList<SearchResult>(30)
        for (el in data.take(30)) {
            val o = el.jsonObject
            val id = o["id"]?.jsonPrimitive?.content ?: continue
            val title = o["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: "Webtoon $id"
            out += SearchResult(
                source = source,
                comicId = id,
                title = cleanText(title),
                author = cleanText(o["authorName"]?.jsonPrimitive?.content.orEmpty()),
                // Cover dari API (URL absolut, host CDN dinamis jjabtoon00N).
                coverUrl = o["thumbnailUrl"]?.jsonPrimitive?.content.orEmpty(),
                seriesUrl = "$origin/webtoons/$id"
            )
        }
        if (out.isEmpty()) throw SourceException("Tidak ada hasil untuk \"$query\"")
        return out
    }

    override suspend fun series(comicId: String): SeriesInfo {
        val origin = resolveOrigin()
        val metaBody = getJson("$origin/api/webtoons/$comicId", origin)
        val meta = runCatching {
            json.parseToJsonElement(metaBody).jsonObject["data"]?.jsonObject
        }.getOrNull() ?: throw SourceException("Series Jjabtoon tidak ditemukan")

        val title = meta["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: "Webtoon $comicId"

        val epBody = getJson("$origin/api/webtoons/$comicId/episodes", origin)
        val eps = runCatching {
            json.parseToJsonElement(epBody).jsonObject["data"]?.jsonArray
        }.getOrNull() ?: throw SourceException("Daftar episode Jjabtoon kosong")

        val chapters = ArrayList<Chapter>(eps.size)
        val seen = HashSet<String>()
        for (el in eps) {
            val o = el.jsonObject
            val id = o["id"]?.jsonPrimitive?.content ?: continue
            if (!seen.add(id)) continue
            val no = o["episodeNo"]?.jsonPrimitive?.intOrNull
            val epTitle = o["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: no?.let { "$it 화" } ?: "Episode $id"
            chapters += Chapter(
                chapterId = id,
                title = cleanText(epTitle),
                chapterNumber = no,
                url = "$origin/episodes/$id"
            )
        }
        if (chapters.isEmpty()) {
            throw SourceException("Daftar episode Jjabtoon kosong.")
        }
        // Sortir eksplisit (terbaru di atas) — jangan andalkan urutan API.
        val sorted = chapters.sortedByDescending { it.chapterNumber ?: 0 }

        return SeriesInfo(
            source = source,
            comicId = comicId,
            title = cleanText(title),
            author = cleanText(meta["authorName"]?.jsonPrimitive?.content.orEmpty()),
            coverUrl = meta["thumbnailUrl"]?.jsonPrimitive?.content.orEmpty(),
            synopsis = cleanText(meta["description"]?.jsonPrimitive?.content.orEmpty()),
            latestChapterTitle = sorted.firstOrNull()?.title.orEmpty(),
            chapters = sorted
        )
    }

    override suspend fun chapter(url: String): ChapterPage {
        val episodeId = Regex("""/episodes/(\d+)""").find(url)?.groupValues?.get(1)
            ?: throw SourceException("URL episode Jjabtoon tidak dikenali")
        val origin = Regex("""^(https?://[^/]+)""").find(url)?.groupValues?.get(1)
            ?.takeIf { "jjabtoon" in it }

        // Origin dari URL dicoba dulu (paling mungkin domain aktif),
        // baru host API yang hidup — sama seperti web.
        val candidates = buildList {
            if (origin != null) add("$origin/api/episodes/$episodeId")
            for (o in API_ORIGINS) {
                if (o != origin) add("$o/api/episodes/$episodeId")
            }
        }

        var lastError: Exception? = null
        for (apiUrl in candidates) {
            val reqOrigin = Regex("""^(https?://[^/]+)""").find(apiUrl)
                ?.groupValues?.get(1) ?: API_ORIGINS.first()
            val body = try {
                http.getHtmlWithHeaders(apiUrl, apiHeaders(reqOrigin))
            } catch (e: Exception) {
                lastError = e
                continue
            }
            val data = runCatching {
                val root = json.parseToJsonElement(body).jsonObject
                if (root["success"]?.jsonPrimitive?.content != "true") null
                else root["data"]?.jsonObject
            }.getOrNull()
            if (data == null) {
                lastError = SourceException("Respons episode Jjabtoon tidak dikenali")
                continue
            }
            val imgs = data["images"]?.jsonArray
            if (imgs == null) {
                lastError = SourceException("Episode Jjabtoon tidak berisi gambar")
                continue
            }
            if (imgs.isEmpty()) {
                lastError = SourceException("Episode Jjabtoon tidak berisi gambar")
                continue
            }

            val sorted = imgs.mapIndexed { i, el ->
                val o = el.jsonObject
                val u = o["url"]?.jsonPrimitive?.content ?: return@mapIndexed null
                val order = o["sortOrder"]?.jsonPrimitive?.intOrNull ?: i
                order to u
            }.filterNotNull().sortedBy { it.first }

            val images = sorted.mapIndexed { i, (_, u) -> ImageRef(u, i + 1) }
            val chTitle = data["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: data["episodeNo"]?.jsonPrimitive?.content?.let { "$it 화" }
                ?: "Episode $episodeId"
            return ChapterPage(
                source = source,
                comicTitle = "",
                chapterTitle = cleanText(chTitle),
                images = images
            )
        }
        throw lastError ?: SourceException("Episode Jjabtoon tidak ditemukan")
    }
}
