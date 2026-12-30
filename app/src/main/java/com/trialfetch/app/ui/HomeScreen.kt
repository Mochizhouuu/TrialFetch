package com.trialfetch.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.trialfetch.app.R
import com.trialfetch.app.core.SearchResult
import com.trialfetch.app.core.Source
import com.trialfetch.app.data.HistoryEntry
import com.trialfetch.app.data.QueueItem
import com.trialfetch.app.data.QueueItemState
import com.trialfetch.app.ui.theme.BrutalButton
import com.trialfetch.app.ui.theme.BrutalCard
import com.trialfetch.app.ui.theme.CoverImage
import com.trialfetch.app.ui.theme.LocalExtraColors
import com.trialfetch.app.ui.theme.Space

/**
 * Beranda: satu kolom cari, satu pilihan sumber, dan dua daftar ringkas.
 * Tidak ada kartu statistik maupun tab bergulir yang membuat isi berantakan.
 */
@Composable
fun HomeScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    searching: Boolean,
    sources: List<Source>,
    source: Source,
    onSourceChange: (Source) -> Unit,
    allSelected: Boolean = true,
    onAllSources: () -> Unit = {},
    results: List<SearchResult>,
    error: String?,
    urlInput: String,
    urlLoading: Boolean,
    onUrlChange: (String) -> Unit,
    onOpenUrl: () -> Unit,
    history: List<HistoryEntry>,
    onOpenHistory: (HistoryEntry) -> Unit,
    onPick: (SearchResult) -> Unit,
    storageGranted: Boolean,
    onReset: () -> Unit,
    recentDownloads: List<QueueItem> = emptyList(),
    onOpenDownloads: () -> Unit = {},
    failures: List<com.trialfetch.app.core.SearchFailure> = emptyList()
) {
    var showUrlDialog by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text(stringResource(R.string.url_dialog_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.url_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(4.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        if (!urlLoading && urlInput.isNotBlank()) {
                            onOpenUrl()
                            showUrlDialog = false
                        }
                    })
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onOpenUrl()
                    showUrlDialog = false
                }, enabled = !urlLoading && urlInput.isNotBlank()) {
                    Text(stringResource(R.string.action_open))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val recent = history.take(5)
    val doneDownloads = recentDownloads
        .filter { it.state == QueueItemState.DONE }
        .takeLast(3).asReversed()

    Column(Modifier.fillMaxSize().padding(horizontal = Space.lg)) {
        Spacer(Modifier.height(Space.lg))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showUrlDialog = true }) {
                Text(stringResource(R.string.open_url))
            }
        }
        Spacer(Modifier.height(Space.md))

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.search_label)) },
            singleLine = true,
            shape = RoundedCornerShape(4.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            trailingIcon = {
                if (searching) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(
                        onClick = onSearch,
                        enabled = query.isNotBlank(),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = LocalExtraColors.current.blue,
                            contentColor = LocalExtraColors.current.onAccent
                        )
                    ) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_label))
                    }
                }
            }
        )
        Spacer(Modifier.height(Space.sm))

        Text(
            stringResource(R.string.section_sources),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Space.sm))
        Box(Modifier.fillMaxWidth()) {
            val chipScroll = rememberScrollState()
            // Hint "ada sumber di kanan" hanya selama baris memang masih
            // bisa digeser — di ujung kanan kotak ini disembunyikan agar
            // tidak menutupi chip terakhir (yang sedang dipilih).
            val showRightHint = remember(chipScroll) {
                derivedStateOf { chipScroll.value < chipScroll.maxValue }
            }.value
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(chipScroll)
                    .padding(end = Space.xl),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                SourceChip(stringResource(R.string.all_sources), allSelected, onAllSources)
                sources.forEach { s ->
                    SourceChip(s.displayName, !allSelected && source == s, { onSourceChange(s) })
                }
            }
            if (showRightHint) {
                // Petunjuk bahwa baris bisa digeser; lebarnya = Space.xl,
                // sama dengan padding ujung baris di atas, jadi kotak ini
                // jatuh ke ruang kosong, bukan menutupi chip terakhir.
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(Space.xl)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
                )
            }
        }
        if (query.isNotBlank() || results.isNotEmpty() || error != null) {
            TextButton(onClick = onReset) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(Space.xs))
                Text(stringResource(R.string.reset))
            }
        }
        if (!storageGranted) {
            Text(
                stringResource(R.string.storage_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        if (failures.isNotEmpty()) {
            Spacer(Modifier.height(Space.xs))
            SearchFailures(failures)
        }
        Spacer(Modifier.height(Space.sm))

        // Status pencarian: selagi berjalan, area hasil tidak boleh terasa
        // kosong/macet — tampilkan apa yang sedang terjadi. Hasil & alasan
        // gagal (streaming) muncul di bawah baris ini saat sumber membalas.
        val searchStatus = when {
            searching && allSelected -> "Mencari di semua sumber…"
            searching && !allSelected -> "Mencari di ${source.displayName}…"
            else -> null
        }
        searchStatus?.let { status ->
            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(Space.xs))
        }

        // SATU LazyColumn persisten, bukan dua yang saling tukar. Dulu ada
        // `if (results.isNotEmpty()) { LazyColumn(A) } else { LazyColumn(B) }` —
        // saat hasil mengalir (kosong→penuh), Compose membuang satu dan membuat
        // LazyColumn baru, yang kadang tak ter-measure dengan benar sehingga
        // area hasil "hilang" sampai ada reflow lain (mis. swipe baris sumber).
        // Solusi: satu LazyColumn yang selalu ada; yang berubah hanya ITEM-nya.
        // Satu LazyColumn persisten + wrapper Box(weight) agar tinggi area
        // hasil stabil sejak layout pertama (tak perlu reflow/swipe untuk
        // tampil). Yang berubah hanya ITEM di dalam LazyColumn.
        Box(Modifier.weight(1f)) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = Space.md)
            ) {
                if (results.isNotEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.result_count, results.size),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    items(results, key = { it.source.id + it.comicId }) { r -> ResultRow(r) { onPick(r) } }
                } else {
                    if (recent.isEmpty() && doneDownloads.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.empty_home),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = Space.xl)
                            )
                        }
                    }
                    if (recent.isNotEmpty()) {
                        item { SectionLabel(stringResource(R.string.section_continue)) }
                        item { ContinueCard(recent.first()) { onOpenHistory(recent.first()) } }
                        items(recent.drop(1), key = { it.key() }) { h ->
                            HistoryRow(h) { onOpenHistory(h) }
                        }
                    }
                    if (doneDownloads.isNotEmpty()) {
                        item { SectionLabel(stringResource(R.string.section_downloads)) }
                        items(doneDownloads, key = { it.id }) { d -> DownloadRow(d, onOpenDownloads) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    // Sumber aktif memakai pink pastel seperti chip "Semua sumber" di web;
    // yang tidak aktif tetap outline dengan teks tinta.
    val pill = RoundedCornerShape(24.dp)
    val chip = Modifier.heightIn(min = Space.touch)
    if (selected) {
        androidx.compose.material3.Button(
            onClick = onClick,
            modifier = chip,
            shape = pill,
            colors = ButtonDefaults.buttonColors(
                containerColor = LocalExtraColors.current.pink,
                contentColor = LocalExtraColors.current.onAccent
            )
        ) {
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    } else {
        androidx.compose.material3.OutlinedButton(
            onClick = onClick,
            modifier = chip,
            shape = pill,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(bottom = Space.sm).semantics { heading() }
    )
}

/**
 * Catatan sumber yang tidak membalas pada pencarian lintas sumber.
 * Menampilkan hingga 4 alasan; sisanya diringkas. Tanpa ini, pengguna
 * hanya melihat "beberapa source tidak bisa" tanpa tahu mana dan mengapa.
 */
@Composable
private fun SearchFailures(failures: List<com.trialfetch.app.core.SearchFailure>) {
    val shown = failures.take(4)
    val extra = failures.size - shown.size
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.search_failures_title, failures.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        shown.forEach { f ->
            val name = f.source.displayName
            val label = if (f.reason.contains(name, ignoreCase = true)) {
                f.reason
            } else {
                "$name: ${f.reason}"
            }
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Space.xs)
            )
        }
        if (extra > 0) {
            Text(
                stringResource(R.string.search_failures_more, extra),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Space.xs)
            )
        }
    }
}

@Composable
private fun ContinueCard(entry: HistoryEntry, onContinue: () -> Unit) {
    val extra = LocalExtraColors.current
    val number = Regex("""\d+""").find(entry.chapterTitle)?.value ?: entry.chapterTitle
    BrutalCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverImage(
                url = entry.coverUrl,
                title = entry.title,
                contentDescription = null,
                modifier = Modifier.size(width = 72.dp, height = 96.dp)
            )
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    stringResource(R.string.chapter_with_number, number),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Space.sm))
                LinearProgressIndicator(
                    progress = { entry.fraction ?: 0f },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = extra.blue,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    stringResource(R.string.page_of_total, entry.page + 1, entry.totalPages),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Space.sm))
                BrutalButton(
                    text = stringResource(R.string.series_continue),
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = Space.touch),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverImage(
            url = entry.coverUrl,
            title = entry.title,
            contentDescription = null,
            modifier = Modifier.size(width = 48.dp, height = 64.dp)
        )
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Text(
                entry.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                entry.chapterTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.totalPages > 0) {
                LinearProgressIndicator(
                    progress = { entry.fraction ?: 0f },
                    modifier = Modifier.fillMaxWidth().padding(top = Space.xs)
                )
            }
        }
    }
}

@Composable
private fun DownloadRow(item: QueueItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = Space.touch),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                item.series.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                item.chapter.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ResultRow(r: SearchResult, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = Space.touch),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverImage(
            url = r.coverUrl,
            title = r.title,
            contentDescription = null,
            modifier = Modifier.size(width = 48.dp, height = 64.dp)
        )
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Text(
                r.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable {
                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("judul komik", r.title))
                    // Getar singkat mengiringi toast "Judul disalin".
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    Toast.makeText(ctx, R.string.title_copied, Toast.LENGTH_SHORT).show()
                }
            )
            Text(
                listOf(r.source.displayName, r.author).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
