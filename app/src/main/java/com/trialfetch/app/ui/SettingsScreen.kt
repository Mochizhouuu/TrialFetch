package com.trialfetch.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import com.trialfetch.app.BuildConfig
import com.trialfetch.app.R
import com.trialfetch.app.core.DohProvider
import com.trialfetch.app.data.DownloadSettings
import com.trialfetch.app.data.NamingRule
import com.trialfetch.app.data.OutputMode
import com.trialfetch.app.data.ReaderMode
import com.trialfetch.app.data.ThemeMode
import com.trialfetch.app.ui.theme.BrutalButton
import com.trialfetch.app.ui.theme.LocalExtraColors
import com.trialfetch.app.ui.theme.Space

private val SettingShape = RoundedCornerShape(8.dp)

/** Pengaturan: grup tonal, baris polos, satu aksi utama di bawah. */
@Composable
fun SettingsScreen(
    settings: DownloadSettings,
    onChange: (DownloadSettings) -> Unit,
    onReset: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    diagResult: String = "",
    onRunDiagnostics: () -> Unit = {},
    manageGranted: Boolean = true,
    onRequestManage: () -> Unit = {},
    userScriptVersion: String = "bawaan",
    userScriptSource: String = "bawaan",
    userScriptHash: String = "",
    userScriptBusy: Boolean = false,
    onRefreshUserScript: () -> Unit = {},
    onImportUserScript: (String) -> Unit = {},
    onSetAutoUserScript: () -> Unit = {},
    onClearUserScript: () -> Unit = {}
) {
    val ctx = LocalContext.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg, vertical = Space.lg)
    ) {
        Spacer(Modifier.height(Space.sm))

        SettingsGroup(stringResource(R.string.settings_section_display)) {
            SettingChoice(
                title = stringResource(R.string.settings_theme),
                description = stringResource(R.string.settings_theme_desc),
                options = ThemeMode.entries.map { it.label },
                selectedIndex = ThemeMode.entries.indexOf(settings.themeMode)
            ) { i -> onChange(settings.copy(themeMode = ThemeMode.entries[i])) }
        }

        SettingsGroup(stringResource(R.string.settings_section_reader)) {
            SettingChoice(
                title = stringResource(R.string.settings_reader_mode),
                description = stringResource(R.string.settings_reader_mode_desc),
                options = ReaderMode.entries.map { it.label },
                selectedIndex = ReaderMode.entries.indexOf(settings.readerMode)
            ) { i -> onChange(settings.copy(readerMode = ReaderMode.entries[i])) }
        }

        SettingsGroup(stringResource(R.string.settings_section_download)) {
            SettingChoice(
                title = stringResource(R.string.settings_output_mode),
                description = stringResource(R.string.settings_output_mode_desc),
                options = listOf(
                    stringResource(R.string.settings_output_folder),
                    stringResource(R.string.settings_output_zip)
                ),
                selectedIndex = if (settings.outputMode == OutputMode.FOLDER) 0 else 1
            ) { i ->
                onChange(
                    settings.copy(
                        outputMode = if (i == 0) OutputMode.FOLDER else OutputMode.ZIP
                    )
                )
            }
            SettingChoice(
                title = stringResource(R.string.settings_naming),
                description = stringResource(R.string.settings_naming_desc),
                options = NamingRule.PRESETS.map { it.second },
                selectedIndex = NamingRule.PRESETS.indexOfFirst { it.first == settings.naming }
                    .takeIf { it >= 0 } ?: 0
            ) { i -> onChange(settings.copy(naming = NamingRule.PRESETS[i].first)) }
            SettingNote(
                stringResource(
                    R.string.settings_naming_example,
                    listOf(1, 12, 121).joinToString("  ") { settings.naming.fileName(it, "jpg") }
                )
            )
            SettingSwitch(
                title = stringResource(R.string.settings_crop_banner),
                description = stringResource(R.string.settings_crop_banner_hint),
                checked = settings.cropBanner
            ) { v -> onChange(settings.copy(cropBanner = v)) }
        }

        SettingsGroup(stringResource(R.string.settings_section_network)) {
            SettingSwitch(
                title = stringResource(R.string.settings_doh),
                description = stringResource(R.string.settings_doh_hint),
                checked = settings.dohEnabled
            ) { v -> onChange(settings.copy(dohEnabled = v)) }
            if (settings.dohEnabled) {
                SettingChoice(
                    title = stringResource(R.string.settings_doh_provider),
                    description = stringResource(R.string.settings_doh_provider_desc),
                    options = DohProvider.entries.map { it.label },
                    selectedIndex = DohProvider.entries.indexOf(settings.dohProvider)
                ) { i -> onChange(settings.copy(dohProvider = DohProvider.entries[i])) }
            }
        }

        SettingsGroup(stringResource(R.string.settings_section_data)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                BrutalButton(
                    text = stringResource(R.string.settings_backup_short),
                    onClick = onExportBackup,
                    modifier = Modifier.weight(1f),
                    background = LocalExtraColors.current.blue,
                    contentColor = LocalExtraColors.current.onAccent
                )
                BrutalButton(
                    text = stringResource(R.string.settings_restore_short),
                    onClick = onImportBackup,
                    modifier = Modifier.weight(1f),
                    background = LocalExtraColors.current.blue,
                    contentColor = LocalExtraColors.current.onAccent
                )
            }
            SettingAction(
                title = stringResource(R.string.settings_manage_title),
                description = stringResource(
                    if (manageGranted) R.string.settings_manage_on else R.string.settings_manage_off_desc
                ),
                actionLabel = stringResource(R.string.settings_manage_action),
                onClick = onRequestManage,
                enabled = !manageGranted
            )
        }

        SettingsGroup("Userscript Jjaptoon") {
            val scriptLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri ->
                if (uri != null) {
                    try {
                        val text = ctx.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).readText()
                        }
                        if (text != null) onImportUserScript(text)
                    } catch (e: Exception) {
                        // Biarkan state VM yang menampilkan pesan validasi.
                        onImportUserScript("")
                    }
                }
            }
            SettingNote(
                "Sumber: $userScriptSource · versi $userScriptVersion" +
                    if (userScriptHash.isNotBlank()) "\nSHA-256: ${userScriptHash.take(16)}…" else ""
            )
            SettingAction(
                title = "Perbarui dari GitHub",
                description = "Ambil shim + core v3.8 otomatis dari repo tamvanpr.",
                actionLabel = if (userScriptBusy) "Muat…" else "Perbarui",
                onClick = onRefreshUserScript,
                enabled = !userScriptBusy
            )
            SettingAction(
                title = "Mode sumber",
                description = if (userScriptSource == "manual") "Sedang memakai file impor." else "Sedang memakai unduhan GitHub.",
                actionLabel = if (userScriptSource == "manual") "Pakai GitHub" else "Pakai manual",
                onClick = { if (userScriptSource == "manual") onSetAutoUserScript() else scriptLauncher.launch("*/*") }
            )
            SettingAction(
                title = "Impor file .user.js",
                description = "Pakai shim + core dari file lokal bila GitHub berubah.",
                actionLabel = "Impor",
                onClick = { scriptLauncher.launch("*/*") }
            )
            SettingAction(
                title = "Hapus userscript",
                description = "Kembali ke perlindungan bawaan aplikasi.",
                actionLabel = "Hapus",
                onClick = onClearUserScript
            )
        }

        SettingsGroup(stringResource(R.string.settings_section_about)) {
            SettingAction(
                title = stringResource(R.string.settings_run),
                description = stringResource(R.string.settings_diagnostics_hint),
                actionLabel = stringResource(R.string.settings_run),
                onClick = onRunDiagnostics
            )
            if (diagResult.isNotBlank()) {
                SettingNote(diagResult)
                SettingAction(
                    title = stringResource(R.string.settings_copy),
                    description = stringResource(R.string.settings_copy_desc),
                    actionLabel = stringResource(R.string.settings_copy),
                    onClick = {
                        val clip = android.content.ClipData.newPlainText("diagnostik", diagResult)
                        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        cm.setPrimaryClip(clip)
                    }
                )
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                stringResource(R.string.settings_build, BuildConfig.VERSION_CODE),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(Space.lg))
        OutlinedButton(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth().heightIn(min = Space.touch),
            shape = SettingShape
        ) { Text(stringResource(R.string.settings_reset)) }
        Spacer(Modifier.height(Space.xl))
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column {
        // Signature: garis aksen pendek di atas label grup (lihat DESIGN.md).
        Box(
            Modifier
                .size(8.dp)
                .background(LocalExtraColors.current.pink, RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(Space.sm))
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = SettingShape,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(Space.md)) { content() }
        }
        Spacer(Modifier.height(Space.lg))
    }
}

@Composable
private fun SettingChoice(
    title: String,
    description: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    var dialogOpen by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Space.touch)
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Teks judul/deskripsi sengaja TIDAK clickable: hanya kontrol nilai
        // di kanan yang membuka dialog, supaya tidak terasa seperti tombol.
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(Space.xs))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.widthCompat())
        Row(
            Modifier
                .clickable { dialogOpen = true }
                .background(MaterialTheme.colorScheme.surface, SettingShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, SettingShape)
                .heightIn(min = Space.touch)
                .padding(horizontal = Space.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                options.getOrNull(selectedIndex).orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = stringResource(R.string.settings_choose, title),
                modifier = Modifier.size(20.dp)
            )
        }
    }
    if (dialogOpen) {
        AlertDialog(
            onDismissRequest = { dialogOpen = false },
            title = { Text(stringResource(R.string.settings_choose, title)) },
            text = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    options.forEachIndexed { index, option ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(index)
                                    dialogOpen = false
                                }
                                .padding(vertical = Space.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = index == selectedIndex,
                                onClick = {
                                    onSelect(index)
                                    dialogOpen = false
                                }
                            )
                            Spacer(Modifier.widthCompat())
                            Text(option, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun Modifier.widthCompat(): Modifier = this.padding(start = Space.sm)

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Space.touch)
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(Space.xs))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.widthCompat())
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = LocalExtraColors.current.blue,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

@Composable
private fun SettingAction(
    title: String,
    description: String,
    actionLabel: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Column(Modifier.fillMaxWidth().padding(vertical = Space.sm)) {
        // Judul & deskripsi memakai lebar penuh. Label aksi tidak boleh
        // berbagi baris: dulu menyebabkan judul terpotong per kata.
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (enabled) {
            Spacer(Modifier.height(Space.sm))
            Row(
                Modifier
                    .align(Alignment.End)
                    .clickable(onClick = onClick)
                    .background(MaterialTheme.colorScheme.surface, SettingShape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, SettingShape)
                    .heightIn(min = Space.touch)
                    .padding(horizontal = Space.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = Space.sm)
    )
}
