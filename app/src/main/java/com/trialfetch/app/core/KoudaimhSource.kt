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
 * koudaimh.com (口袋漫画).
 *
 * Dua hal yang membuat sumber ini agak ribet:
 *  1. Pencarian SSR penuh — GET /search?q= langsung memuat hasil.
 *     (Token __searchtoken__ versi lama sudah dihapus situs, 2026-12.)
 *  2. Halaman chapter tidak memuat URL gambar; semuanya dikemas dalam
 *     blob `params = '...'` (base64 → AES-128-CBC). Berbeda dengan
 *     manwang, di sini IV adalah 16 byte PERTAMA dari blob, sisanya
 *     ciphertext.
 *
 * CATATAN: gambar disajikan dari CDN *.shimolife.com dengan URL bertanda
 * tangan yang punya masa berlaku. Di web sering gagal karena tanda
 * tangannya sudah kedaluwarsa saat lewat proxy. Di native gambar diambil
 * di tempat & waktu yang sama sehingga masih valid — salah satu alasan
 * lagi kenapa aplikasi ini dibangun native.
 */
class KoudaimhSource(private val http: HttpClient) : ComicSource {

    override val source = Source.KOUDAIMH
    private val base = "https://m.koudaimh.com"

    /** CDN shimolife: tiru referrerpolicy no-referrer halaman aslinya. */
    override val noImageReferer: Boolean get() = true


    // Kelas live (2026): "block dark:bg-gray-800 transition" (suffix Tailwind
    // boleh berubah) — pola "block" di awal class dipertahankan.
    private val searchRe = Regex(
        """<a href="(/manhua/([^"/]+))" title="([^"]+)" class="block(?: [^"]*)?""",
        RegexOption.IGNORE_CASE
    )
    private val chapterTitleRe = Regex("""第\d+\s*[话話回章]""")

    // Cover selalu di img.koudaimh.com/cover/{slug}.webp; slug pada umumnya
    // identik dengan comicId di URL (/manhua/{slug}).
    private val coverRe = Regex("""https://img\.koudaimh\.com/cover/[^"'\s]+\.webp""")

    private fun coverFor(comicId: String) = "https://img.koudaimh.com/cover/$comicId.webp"

    override suspend fun search(query: String): List<SearchResult> {
        // SSR penuh: GET /search?q= langsung mengembalikan halaman hasil
        // (verifikasi live 2026-12: tanpa cookie, tanpa POST, tanpa
        // __searchtoken__ — token lama sudah dihapus situs, landing page
        // tak lagi memilikinya). Request token dulu dihapus karena
        // percuma: satu HTTP extra tiap pencarian.
        val html = try {
            http.getHtml(
                "$base/search?q=${query.urlEncode()}",
                referer = "$base/search"
            )
        } catch (e: Exception) {
            throw SourceException("Gagal mencari di Koudaimh: ${e.message}", e)
        }

        val results = searchRe.findAll(html).map { m ->
            val slug = m.groupValues[2]
            val rawTitle = cleanText(m.groupValues[3])
            val block = html.substring(
                m.range.first,
                (m.range.last + 500).coerceAtMost(html.length)
            )
            SearchResult(
                source = source,
                comicId = slug,
                title = rawTitle,
                // <img> cover ada tepat setelah <a> dalam blok yang sama;
                // kalau struktur berubah, rakit URL-nya dari slug.
                coverUrl = coverRe.find(block)?.value ?: coverFor(slug),
                seriesUrl = base + m.groupValues[1]
            )
        }.distinctBy { it.comicId }.toList()

        // Cari-tapi-halus: server boleh mengembalikan cocok samar;
        // letakkan yang mengandung kata kunci utuh paling atas.
        val exact = results.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.comicId.contains(query, ignoreCase = true)
        }
        val fin = exact + results.filter { u -> exact.none { it.comicId == u.comicId } }
        if (fin.isEmpty()) {
            throw SourceException("Tidak ada hasil untuk \"$query\"")
        }
        return fin.take(30)
    }

    override suspend fun series(comicId: String): SeriesInfo {
        val html = try {
            http.getHtml("$base/manhua/$comicId", referer = "$base/")
        } catch (e: Exception) {
            throw SourceException("Gagal mengambil daftar chapter: ${e.message}", e)
        }

        val linkRe = Regex(
            """<a[^>]+href="(?:https?://(?:www\.|m\.)?koudaimh\.com)?/manhua/""" +
                Regex.escape(comicId) + """/(\d+)\.html"[^>]*>\s*([\s\S]*?)\s*</a>""",
            RegexOption.IGNORE_CASE
        )
        val chapters = linkedMapOf<String, Chapter>()
        linkRe.findAll(html).forEach { m ->
            val chId = m.groupValues[1]
            val title = cleanText(m.groupValues[2].replace(Regex("<[^>]+>"), " "))
                .ifBlank { "Chapter $chId" }
            val prev = chapters[chId]
            // id yang sama bisa muncul dua kali: CTA "开始阅读" di atas
            // (cth. id 1) dan judul asli di daftar chapter. Menangkan judul
            // yang memuat nomor chapter.
            if (prev == null ||
                (!chapterTitleRe.containsMatchIn(prev.title) &&
                    chapterTitleRe.containsMatchIn(title))
            ) {
                chapters[chId] = Chapter(
                    chapterId = chId,
                    title = title,
                    // ID numerik bukan nomor chapter (live: id 1012 =
                    // "第451回 活死人", id 1040 = "第479回 天域冰原").
                    // Nomor di judul juga tidak konsisten antar-bagian
                    // (id 932 = "371回" setelah "第927话"), jadi chapterNumber
                    // dikosongkan dan urutan ID menaik dipakai sebagai acuan.
                    chapterNumber = null,
                    url = "$base/manhua/$comicId/$chId.html"
                )
            }
        }

        if (chapters.isEmpty()) {
            throw SourceException("Daftar chapter kosong — struktur berubah?")
        }
        val sorted = chapters.values.sortedBy { it.chapterId.toLongOrNull() ?: Long.MAX_VALUE }

        val title = Regex("""<h1[^>]*>\s*([\s\S]*?)\s*</h1>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let(::cleanText) ?: comicId
        // HTML: <strong>作者:</strong> <span>任翔</span> — lewati tag dulu.
        val author = Regex("""作者[:：]\s*(?:<[^>]+>\s*)*([^<\n]+)""").find(html)
            ?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        val status = Regex("""状态[:：]\s*(?:<[^>]+>\s*)*([^<\n]+)""").find(html)
            ?.groupValues?.get(1)?.let(::cleanText).orEmpty()

        return SeriesInfo(
            source = source,
            comicId = comicId,
            title = title,
            synopsis = extractMetaDescription(html),
            author = author,
            // Cover utama adalah <img> pertama dalam <figure> yang dekat <main>;
            // regex pertama page ini biasanya sudah cover seangkatan.
            coverUrl = coverRe.find(html)?.value ?: coverFor(comicId),
            status = status,
            // Blok "最新话" situs bisa basi (live: menunjuk id 1012 "第451回"
            // padahal chapter terbaru id 1040 "第479回").
            latestChapterTitle = sorted.lastOrNull()?.title.orEmpty(),
            chapters = sorted
        )
    }

    override suspend fun chapter(url: String): ChapterPage {
        val absolute = if (url.startsWith("http")) url else "$base$url"
        val html = try {
            http.getHtml(absolute, referer = "$base/")
        } catch (e: Exception) {
            throw SourceException("Gagal mengambil chapter: ${e.message}", e)
        }

        val blob = Regex("""params\s*=\s*['"]([^'"]+)""").find(html)?.groupValues?.get(1)
            ?: throw SourceException(
                "Blob params tidak ditemukan — situs mungkin sedang pakai " +
                "endpoint baru (versi mobile)."
            )

        val key: Key = SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "AES")
        val raw = try {
            // Escape JSON di halaman live ("\/" untuk / dan "\u002b" untuk +)
            // membuat base64 gagal didekode bila tidak dibersihkan dulu —
            // inilah penyebab semua chapter Koudaimh gagal dibaca.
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

        // Jalur utama: host + path lokal yang masa berlakunya masih baru.
        // `chapter_images` memakai URL lama (expires 2025-11) → 403.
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
                .firstNotNullOfOrNull { key -> json[key]?.jsonArray }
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
        /** Kunci statis situs (16 byte → AES-128), terverifikasi manual. */
        const val KEY = "5V&RoR%Jf@pJPydF"
    }
}
