package com.trialfetch.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.trialfetch.app.R
import com.trialfetch.app.core.Chapter
import com.trialfetch.app.core.SeriesInfo
import com.trialfetch.app.data.ComicRepository
import com.trialfetch.app.data.DownloadProgress
import com.trialfetch.app.data.HistoryEntry
import com.trialfetch.app.ui.theme.BrutalButton
import com.trialfetch.app.ui.theme.BrutalCard
import com.trialfetch.app.ui.theme.CoverImage
import com.trialfetch.app.ui.theme.LocalExtraColors
import com.trialfetch.app.ui.theme.Space

/**
 * Detail series bergaya editorial: tanpa kartu, nomor chapter besar di
 * kiri, dan aksi utama berupa teks/outline. Ini sengaja berbeda jauh dari
 * tampilan kartu sein sebelumnya.
 */
@Composable
fun SeriesDetailScreen(
    info: SeriesInfo,
    progress: DownloadProgress,
    busyIds: Set<String> = emptySet(),
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onDownload: (Chapter) -> Unit,
    onRead: (Chapter) -> Unit,
    onEnqueue: (List<Chapter>) -> Unit,
    downloadedIds: Set<String>,
    readMap: Map<String, HistoryEntry>,
    onOpenWeb: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onContinue: (Chapter, Int) -> Unit = { _, _ -> },
    onBack: () -> Unit = {}
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var synopsisExpanded by remember { mutableStateOf(false) }
    var synopsisOverflow by remember { mutableStateOf(false) }
    var newestFirst by remember { mutableStateOf(true) }
    var filter by remember { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }

    LaunchedEffect(info.source, info.comicId) {
        selecting = false
        selectedIds = emptySet()
        filter = ""
    }

    val downloadedKey = remember(downloadedIds) { downloadedIds.map { it.lowercase() }.toSet() }
    val shown = remember(info.chapters, newestFirst, filter) {
        val q = filter.trim()
        // Urutan asli dari source dipakai sebagai fallback untuk chapter
        // yang tidak punya nomor, supaya tidak muncul acak di sela-sela
        // chapter bernomor. Semua source memakai aturan yang sama.
        val asc = info.chapters.mapIndexed { i, c ->
            Triple(c, c.chapterNumber ?: (info.chapters.size + i), i)
        }
            .sortedWith(compareBy({ it.second }, { it.third }))
            .map { it.first }
            .filter {
                q.isBlank() || it.title.contains(q, ignoreCase = true) ||
                    it.chapterNumber?.toString() == q
            }
        if (newestFirst) asc.asReversed() else asc
    }
    val lastRead = remember(readMap) { readMap.values.maxByOrNull { it.updatedAt } }
    val lastChapter = lastRead?.let { e -> info.chapters.firstOrNull { it.chapterId == e.chapterId } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            item {
                Column {
                    Row {
                        CoverImage(
                            url = info.coverUrl,
                            title = info.title,
                            contentDescription = stringResource(R.string.series_cover, info.title),
                            modifier = Modifier.size(width = 96.dp, height = 136.dp)
                        )
                        Spacer(Modifier.width(Space.md))
                        val ctx = LocalContext.current
                        val haptics = LocalHapticFeedback.current
                        val copiedMsg = stringResource(R.string.series_title_copied)
                        Column(Modifier.weight(1f)) {
                            // Judul series di body: sebelumnya hanya ada di
                            // TopAppBar sehingga layar terasa "tanpa judul".
                            // Tekan-dan-tahan = salin judul (fitur lama dari
                            // header series versi sebelumnya, kini dipulihkan).
                            Text(
                                info.title,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Space.xs)
                                    .pointerInput(info.title) {
                                        detectTapGestures(
                                            onLongPress = {
                                                val cm = ctx.getSystemService(
                                                    android.content.Context.CLIPBOARD_SERVICE
                                                ) as android.content.ClipboardManager
                                                cm.setPrimaryClip(
                                                    android.content.ClipData.newPlainText(
                                                        "judul komik", info.title
                                                    )
                                                )
                                                // Getar singkat mengiringi toast
                                                // "Judul disalin".
                                                haptics.performHapticFeedback(
                                                    HapticFeedbackType.LongPress
                                                )
                                                android.widget.Toast
                                                    .makeText(ctx, copiedMsg, android.widget.Toast.LENGTH_SHORT)
                                                    .show()
                                            }
                                        )
                                    }
                            )
                            Spacer(Modifier.height(Space.xs))
                            Text(
                                listOfNotNull(
                                    info.source.displayName,
                                    info.author.takeIf { it.isNotBlank() },
                                    info.status.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(Space.sm))
                            Text(
                                stringResource(R.string.series_chapter_count, info.chapters.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(Space.md))
                    // Tiga kolom aksi simetris: ikon + label pendek di bawah,
                    // sehingga fungsi tiap tombol jelas (sebelumnya tiga ikon
                    // polos tanpa label — membingungkan dan "tercolok").
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs)
                    ) {
                        SeriesAction(
                            icon = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            label = stringResource(
                                if (isBookmarked) R.string.series_saved else R.string.series_save
                            ),
                            tint = if (isBookmarked) LocalExtraColors.current.pink
                            else MaterialTheme.colorScheme.onSurface,
                            onClick = onToggleBookmark,
                            modifier = Modifier.weight(1f)
                        )
                        SeriesAction(
                            icon = Icons.Default.Public,
                            label = stringResource(R.string.series_open_web_short),
                            tint = MaterialTheme.colorScheme.onSurface,
                            onClick = onOpenWeb,
                            modifier = Modifier.weight(1f)
                        )
                        SeriesAction(
                            icon = Icons.Default.Refresh,
                            label = stringResource(R.string.series_refresh_short),
                            tint = MaterialTheme.colorScheme.onSurface,
                            onClick = onRefresh,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (info.synopsis.isNotBlank()) {
                        Spacer(Modifier.height(Space.md))
                        Text(
                            stringResource(R.string.series_synopsis),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(Space.xs))
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(
                                info.synopsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { result ->
                                    if (!synopsisExpanded) {
                                        synopsisOverflow = result.hasVisualOverflow
                                    }
                                }
                            )
                        }
                        if (synopsisExpanded || synopsisOverflow) {
                            TextButton(onClick = { synopsisExpanded = !synopsisExpanded }) {
                                Text(
                                    stringResource(
                                        if (synopsisExpanded) R.string.series_hide_synopsis
                                        else R.string.series_more_synopsis
                                    )
                                )
                            }
                        }
                    }
                }
            }
            item {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.series_chapter_count, shown.size),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).semantics { heading() }
                        )
                        TextButton(onClick = { newestFirst = !newestFirst }) {
                            Icon(
                                if (newestFirst) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(Space.xs))
                            Text(
                                stringResource(
                                    if (newestFirst) R.string.sort_newest else R.string.sort_oldest
                                ),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        TextButton(onClick = {
                            selecting = !selecting
                            selectedIds = emptySet()
                        }) {
                            Text(
                                stringResource(
                                    if (selecting) R.string.series_cancel_select else R.string.series_select
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.series_filter)) },
                        singleLine = true,
                        trailingIcon = {
                            if (filter.isNotBlank()) {
                                IconButton(onClick = { filter = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.series_clear_filter))
                                }
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null)
                            }
                        }
                    )
                    if (selecting) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                selectedIds = if (selectedIds.size == info.chapters.size) {
                                    emptySet()
                                } else info.chapters.map { it.chapterId }.toSet()
                            }) {
                                Text(
                                    stringResource(
                                        if (selectedIds.size == info.chapters.size) R.string.series_none
                                        else R.string.series_all
                                    )
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Button(onClick = {
                                val picked = info.chapters.filter { it.chapterId in selectedIds }
                                if (picked.isNotEmpty()) onEnqueue(picked)
                                selecting = false
                                selectedIds = emptySet()
                            }, enabled = selectedIds.isNotEmpty()) {
                                Text(stringResource(R.string.series_download_selected, selectedIds.size))
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.series_no_chapters),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Space.lg)
                    )
                }
            }
            items(shown, key = { it.chapterId }) { chapter ->
                val busy = (progress.state == DownloadProgress.State.RUNNING &&
                    progress.chapterId == chapter.chapterId) || chapter.chapterId in busyIds
                val entry = readMap[chapter.chapterId]
                val folderName = ComicRepository.sanitize(chapter.title).lowercase()
                val chapterToken = ComicRepository.chapterToken(chapter.title)
                    ?.dropWhile { it.isLetter() }?.lowercase()
                val downloaded = folderName in downloadedKey ||
                    (chapterToken != null && downloadedKey.any { it.contains(chapterToken) })
                ChapterLine(
                    title = chapter.title,
                    number = (chapter.chapterNumber
                        ?: Regex("""\d+""").find(chapter.title)?.value?.toIntOrNull())?.toString()
                        ?: chapter.title,
                    busy = busy,
                    downloaded = downloaded,
                    readText = entry?.let {
                        if (it.totalPages > 0) stringResource(R.string.series_read_pages, it.page + 1, it.totalPages)
                        else stringResource(R.string.series_read_last, it.chapterTitle)
                    },
                    selecting = selecting,
                    selected = chapter.chapterId in selectedIds,
                    onToggleSelect = {
                        selectedIds = if (chapter.chapterId in selectedIds) {
                            selectedIds - chapter.chapterId
                        } else selectedIds + chapter.chapterId
                    },
                    onRead = { onRead(chapter) },
                    onDownload = { onDownload(chapter) }
                )
            }
        }
        // Satu CTA merah yang selalu terlihat (sticky) di bawah daftar.
        // "Mulai baca" harus membuka chapter PALING AWAL. Sebagian sumber
        // masih mengirim daftar menurun (terbaru dulu), jadi jangan pakai
        // firstOrNull(); pilih chapterNumber terkecil dan untuk sumber yang
        // chapterNumber-nya null (urutan menaik) ambil elemen pertama.
        val startChapter = remember(info.chapters) {
            info.chapters.withIndex().minWithOrNull(
                compareBy({ it.value.chapterNumber ?: Int.MAX_VALUE }, { it.index })
            )?.value
        }
        val continueChapter = if (hasProgress(lastRead, lastChapter)) lastChapter
        else startChapter
        if (continueChapter != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline)
                    .padding(horizontal = Space.lg, vertical = Space.sm)
            ) {
                BrutalButton(
                    // Info "lanjut dari chapter ke-N" yang dulu ada di blok
                    // 'Lanjutkan membaca' kini ikut di label tombolnya.
                    text = when {
                        hasProgress(lastRead, lastChapter) -> lastChapter?.chapterNumber?.toString()
                            ?.let { stringResource(R.string.series_continue_with, it) }
                            ?: stringResource(R.string.series_continue)
                        else -> stringResource(R.string.series_start_read)
                    },
                    onClick = {
                        if (hasProgress(lastRead, lastChapter)) {
                            onContinue(continueChapter, lastRead?.page ?: 0)
                        } else onRead(continueChapter)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun hasProgress(lastRead: HistoryEntry?, lastChapter: Chapter?): Boolean =
    lastRead != null && lastChapter != null

@Composable
private fun ChapterLine(
    title: String,
    number: String,
    busy: Boolean,
    downloaded: Boolean,
    readText: String?,
    selecting: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onRead: () -> Unit,
    onDownload: () -> Unit
) {
    val extra = LocalExtraColors.current
    BrutalCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Space.md, vertical = Space.sm),
        onClick = { if (selecting) onToggleSelect() else onRead() }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) {
                Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
                Spacer(Modifier.width(Space.xs))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.chapter_with_number, number),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val detail = listOfNotNull(
                    readText,
                    if (downloaded && !busy) stringResource(R.string.series_downloaded) else null
                ).joinToString(" · ")
                if (detail.isNotBlank()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(Space.sm))
            Box(Modifier.size(Space.touch), contentAlignment = Alignment.Center) {
                when {
                    busy -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    downloaded && !selecting -> Icon(
                        Icons.Default.Check,
                        contentDescription = stringResource(R.string.series_downloaded),
                        tint = extra.green,
                        modifier = Modifier.size(24.dp)
                    )
                    readText != null && !selecting -> Box(
                        Modifier.size(10.dp).background(extra.blue, CircleShape)
                    )
                    !selecting -> Box(
                        Modifier.size(10.dp).background(extra.yellow, CircleShape)
                    )
                }
            }
            if (!selecting && !busy && !downloaded) {
                IconButton(onClick = onDownload) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = stringResource(R.string.series_download, title)
                    )
                }
            }
        }
    }
}

/**
 * Satu kolom aksi series: ikon di atas, label pendek di bawah, lebar sama
 * untuk ketiga kolom. Target sentuh minimal [Space.touch].
 */
@Composable
private fun SeriesAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Space.md))
            .clickable(onClick = onClick)
            .heightIn(min = Space.touch)
            .padding(vertical = Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(Space.xl)
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
