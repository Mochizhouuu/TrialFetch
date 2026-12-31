package com.trialfetch.app.core

import android.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.Key
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * manhuahao.com (漫画号) — satu keluarga CMS dengan Koudaimh
 * (blob `params` AES-128-CBC dengan kunci dan format IV yang SAMA:
 * 16 byte pertama = IV).
 *
 *  - Cari:    GET {base}/search?q={q} (SSR penuh; token __searchtoken__
 *             versi lama sudah dihapus situs, 2026-12);
 *             hasil `<article class="manga-card">`.
 *  - Series:  GET {base}/{slug}-{kode}; cover
 *             `https://img.manhuahao.com/cover/{slug}.webp`;
 *             chapter `<a href="/{slug}/{n}.html">第N话 …</a>`.
 *  - Chapter: GET {base}/{slug}/{n}.html → dekripsi `params`
 *             menjadi JSON { chapter_images[] } berisi URL penuh
 *             bertanda tangan.
 */
class ManhuahaoSource(private val http: HttpClient) : ComicSource {

    override val source = Source.MANHUAHAO
    private val base = "https://m.manhuahao.com"

    /** CDN shimolife: tiru referrerpolicy no-referrer halaman aslinya. */
    override val noImageReferer: Boolean get() = true

    private val searchRe = Regex(
        // Template live kini "manga-card"/"manga-cover" (bukan comic-*);
        // alternasi lama dipertahankan bila front-end bolak-balik template.
        """<article class="(?:manga|comic)-card">[\s\S]*?<a class="(?:manga|comic)-cover" href="(/([a-z0-9A-Z-]+))"[^>]*title="([^"]+)"""",
        RegexOption.IGNORE_CASE
    )
    private val searchCoverRe = Regex(
        """<img src="(https://img\.manhuahao\.com/cover/[^"]+)"[^>]*alt="([^"]*)"""",
        RegexOption.IGNORE_CASE
    )
    /** Judul chapter live memakai 第N回 (bukan 第N话) untuk series CN. */
    private val chapterTitleRe = Regex("""第\d+\s*[话話回章]""")

    override suspend fun search(query: String): List<SearchResult> {
        // Situs SSR penuh: GET /search?q= langsung memuat hasilnya
        // (verifikasi live 2026-12: tanpa cookie/POST/token). Token
        // __searchtoken__ sudah tidak ada di landing — request
        // pembukaannya dihapus karena percuma. Fallback /update
        // dihapus juga: hasil "kebetulan" dari daftar update tidak
        // pernah dipakai karena pencarian nyata bekerja.
        val html = try {
            http.getHtml(
                "$base/search?q=${query.urlEncode()}",
                referer = "$base/search"
            )
        } catch (e: Exception) {
            throw SourceException("Gagal mencari di Manhuahao: ${e.message}", e)
        }

        val all = ArrayList<SearchResult>(30)
        val seen = HashSet<String>()
        for (m in searchRe.findAll(html)) {
            if (all.size >= 30) break
            val path = m.groupValues[1]
            val slug = m.groupValues[2]
            if (!seen.add(path)) continue
            val rawTitle = cleanText(m.groupValues[3])
            val block = html.substring(
                m.range.first,
                (m.range.last + 800).coerceAtMost(html.length)
            )
            // Hasil search live memakai cover CDN ecombdimg, bukan host
            // img.manhuahao.com; cover resmi per-slug tetap tersedia (200).
            val cover = searchCoverRe.find(block)?.groupValues?.get(1)
                ?.takeIf { it.isNotBlank() }
                ?: "https://img.manhuahao.com/cover/$slug.webp"
            all += SearchResult(
                source = source,
                comicId = slug,
                title = rawTitle,
                coverUrl = cover,
                seriesUrl = base + path
            )
        }

        // Cocok samar masih diterima; yang mengandung kata kunci utuh
        // di-urutkan paling atas.
        val exact = all.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.comicId.contains(query, ignoreCase = true)
        }
        val fin = exact + all.filter { u -> exact.none { it.comicId == u.comicId } }
        if (fin.isEmpty()) {
            throw SourceException("Tidak ada hasil untuk \"$query\"")
        }
        return fin.take(30)
    }

    override suspend fun series(comicId: String): SeriesInfo {
        val html = try {
            http.getHtml("$base/$comicId", referer = "$base/")
        } catch (e: Exception) {
            throw SourceException("Gagal mengambil daftar chapter: ${e.message}", e)
        }

        val linkRe = Regex(
            """<a[^>]+href="/""" + Regex.escape(comicId) +
                """/(\d+)\.html"[^>]*>\s*([\s\S]*?)\s*</a>""",
            RegexOption.IGNORE_CASE
        )
        val chapters = linkedMapOf<String, Chapter>()
        linkRe.findAll(html).forEach { m ->
            val chId = m.groupValues[1]
            val title = cleanText(m.groupValues[2].replace(Regex("<[^>]+>"), " "))
                .ifBlank { "Chapter $chId" }
            val prev = chapters[chId]
            // Satu chapter bisa tercantum dua kali ("Mulai baca" + judul
            // aslinya): menangkan yang judulnya mirip nomor chapter.
            if (prev == null ||
                (!chapterTitleRe.containsMatchIn(prev.title) &&
                    chapterTitleRe.containsMatchIn(title))
            ) {
                chapters[chId] = Chapter(
                    chapterId = chId,
                    title = title,
                    // ID numerik bukan nomor chapter (live: id 702 =
                    // "第700话", id 1012 = "第451回"). Urutan ID menaik
                    // adalah kronologi yang benar, jadi chapterNumber null
                    // dan daftar dikirim menaik.
                    chapterNumber = null,
                    url = "$base/$comicId/$chId.html"
                )
            }
        }

        if (chapters.isEmpty()) {
            throw SourceException("Daftar chapter kosong — struktur berubah?")
        }
        val sorted = chapters.values.sortedBy { it.chapterId.toLongOrNull() ?: Long.MAX_VALUE }

        val title = Regex("""<h1[^>]*>\s*([\s\S]*?)\s*</h1>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText)
            ?.takeIf { it.isNotBlank() }
            ?: Regex("""<title>([^<]+)</title>""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.let(::cleanText)
                ?.substringBefore("漫画")?.trim()
            ?: comicId
        val author = Regex("""作者[:：]\s*([^<\n]+)""").find(html)
            ?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        val status = Regex("""状态[:：]\s*([^<\n]+)""").find(html)
            ?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        // Cover dinamai persis {slug}.webp; fallback img cover pertama.
        val cover = Regex(
            """<img[^>]+src="(https://img\.manhuahao\.com/cover/""" +
                Regex.escape(comicId) + """\.webp[^"]*)"""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.get(1)
            ?: Regex(
                """<img[^>]+src="(https://img\.manhuahao\.com/cover/[^"]+)"[^>]*>""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.get(1)
            .orEmpty()

        return SeriesInfo(
            source = source,
            comicId = comicId,
            title = title,
            synopsis = extractMetaDescription(html),
            author = author,
            coverUrl = cover,
            status = status,
            // Blok "最新" situs bisa basi (live: "第451回 活死人" padahal
            // chapter terbaru id 1040 = "第479回 天域冰原").
            latestChapterTitle = sorted.lastOrNull()?.title.orEmpty(),
            chapters = sorted
        )
    }

    /** Slug series terbaca langsung dari URL chapter /{slug}/{n}.html
     *  (slug live bisa mixed-case). */
    override suspend fun seriesIdFromChapterUrl(chapterUrl: String): String? {
        return Regex("""/([a-zA-Z0-9-]+)/\d+\.html""")
            .find(chapterUrl)?.groupValues?.get(1)
    }

    override suspend fun chapter(url: String): ChapterPage {
        val absolute = if (url.startsWith("http")) url else "$base$url"
        val html = try {
            http.getHtml(absolute, referer = "$base/")
        } catch (e: Exception) {
            throw SourceException("Gagal mengambil chapter: ${e.message}", e)
        }

        val blob = Regex("""params\s*=\s*['"]([^'"]+)""").find(html)?.groupValues?.get(1)
            ?: throw SourceException("Blob params tidak ditemukan — struktur berubah?")

        val key: Key = SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "AES")
        val raw = try {
            // Escape JSON di halaman live ("\/" untuk / dan "\u002b" untuk +)
            // membuat base64 gagal didekode bila tidak dibersihkan dulu —
            // inilah penyebab semua chapter Manhuahao gagal dibaca.
            val b64 = blob.trim()
                .replace("\\/", "/")
                .replace("\\u002b", "+")
                .replace("\\u002f", "/")
                .replace("-", "+")
                .replace("_", "/")
            Base64.decode(b64 + "=".repeat((4 - (b64.length % 4)) % 4), Base64.DEFAULT)
        } catch (e: Exception) {
            throw SourceException("Blob params bukan base64 valid", e)
        }
        if (raw.size <= 16) throw SourceException("Blob params terlalu pendek")

        val plaintext = try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE, key,
                IvParameterSpec(raw.copyOfRange(0, 16))
            )
            cipher.doFinal(raw.copyOfRange(16, raw.size))
        } catch (e: Exception) {
            throw SourceException("Gagal dekripsi params: ${e.message}", e)
        }

        val json = try {
            Json.parseToJsonElement(String(plaintext, Charsets.UTF_8)).jsonObject
        } catch (e: Exception) {
            throw SourceException("JSON params rusak: ${e.message}", e)
        }

        fun cleanUrl(s: String) = s.replace("\\/", "/")
            .replace("\\u0026", "&").replace("&amp;", "&")

        // Jalur utama: host lokal yang masa berlakunya masih baru.
        // `chapter_images` memakai URL lama (x-expires 2025) → 403.
        val hosts = json["images_hosts"]?.jsonArray
            ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
        val locals = json["chapter_local_images"]?.jsonArray
            ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
            ?.filter { it.isNotBlank() }
        val preferred = if (!hosts.isNullOrEmpty() && !locals.isNullOrEmpty()) {
            locals.map { cleanUrl(hosts.first().trimEnd('/') + if (it.startsWith("/")) it else "/$it") }
        } else emptyList()

        val images = preferred.ifEmpty {
            listOf("chapter_images", "chapterImages", "images", "image_list")
                .firstNotNullOfOrNull { k -> json[k]?.jsonArray }
                .orEmpty()
                .mapNotNull { el ->
                    when (el) {
                        is kotlinx.serialization.json.JsonNull -> null
                        is kotlinx.serialization.json.JsonPrimitive -> el.content
                        is kotlinx.serialization.json.JsonObject ->
                            el.stringOrNull("url")
                                ?: el.stringOrNull("src")
                                ?: el.stringOrNull("image_url")
                        else -> null
                    }
                }
                .map(::cleanUrl)
                .filter { it.startsWith("http") }
        }

        if (images.isEmpty()) throw SourceException("Chapter ini tidak berisi gambar.")

        return ChapterPage(
            source = source,
            comicTitle = cleanText(json.stringOrNull("comic_name").orEmpty()),
            chapterTitle = cleanText(json.stringOrNull("chapter_title").orEmpty()),
            images = images.mapIndexed { i, u -> ImageRef(u, i + 1) }
        )
    }

    private companion object {
        /** Kunci sama dengan Koudaimh (satu keluarga CMS), terverifikasi manual. */
        const val KEY = "5V&RoR%Jf@pJPydF"
    }
}
