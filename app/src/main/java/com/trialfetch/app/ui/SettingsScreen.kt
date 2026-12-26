package com.trialfetch.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trialfetch.app.BuildConfig
import com.trialfetch.app.R
import com.trialfetch.app.core.DohProvider
import com.trialfetch.app.data.DownloadSettings
import com.trialfetch.app.data.NamingRule
import com.trialfetch.app.data.OutputMode
import com.trialfetch.app.data.ReaderMode
import com.trialfetch.app.data.ThemeMode
import com.trialfetch.app.ui.theme.LocalExtraColors
import com.trialfetch.app.ui.theme.Space

private val SettingShape = RoundedCornerShape(Space.sm)

/**
 * Pengaturan sebagai pusat kendali: tiap kelompok punya ikon berwarna
 * pastel, kartu bertepi 1dp, segmented control untuk pilihan singkat,
 * tile aksi berwarna untuk Data, dan panel hasil untuk Diagnostik.
 */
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
    onRequestManage: () -> Unit = {}
) {
    val extra = LocalExtraColors.current
    val namingIndex = remember(settings.naming) {
        NamingRule.PRESETS.indexOfFirst { it.first == settings.naming }.takeIf { it >= 0 } ?: 0
    }
    val namingValue = NamingRule.PRESETS[namingIndex].second
    val namingExample = listOf(1, 12, 121).joinToString("  ") {
        settings.naming.fileName(it, "jpg")
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg)
    ) {
        Spacer(Modifier.height(Space.md))

        SettingsSection(
            icon = Icons.Default.Palette,
            tint = extra.pink,
            title = stringResource(R.string.settings_section_display)
        ) {
            SettingSegmented(
                title = stringResource(R.string.settings_theme),
                description = stringResource(R.string.settings_theme_desc),
                options = ThemeMode.entries.map { it.label },
                selectedIndex = ThemeMode.entries.indexOf(settings.themeMode)
            ) { i -> onChange(settings.copy(themeMode = ThemeMode.entries[i])) }
        }

        SettingsSection(
            icon = Icons.Default.MenuBook,
            tint = extra.purple,
            title = stringResource(R.string.settings_section_reader)
        ) {
            SettingSegmented(
                title = stringResource(R.string.settings_reader_mode),
                description = stringResource(R.string.settings_reader_mode_desc),
                options = ReaderMode.entries.map { it.label },
                selectedIndex = ReaderMode.entries.indexOf(settings.readerMode)
            ) { i -> onChange(settings.copy(readerMode = ReaderMode.entries[i])) }
            SettingsHint(stringResource(R.string.settings_reader_hint))
        }

        SettingsSection(
            icon = Icons.Default.Download,
            tint = extra.blue,
            title = stringResource(R.string.settings_section_download)
        ) {
            SettingSegmented(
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
            SettingsHint(stringResource(R.string.settings_download_path), mono = true)
            SettingsDivider()
            SettingPicker(
                title = stringResource(R.string.settings_naming),
                description = stringResource(R.string.settings_naming_desc),
                value = namingValue,
                dialogTitle = stringResource(R.string.settings_choose, stringResource(R.string.settings_naming)),
                options = NamingRule.PRESETS.map { it.second },
                selectedIndex = namingIndex
            ) { i -> onChange(settings.copy(naming = NamingRule.PRESETS[i].first)) }
            SettingsHint(
                stringResource(R.string.settings_naming_example, namingExample),
                mono = true
            )
            SettingsDivider()
            SettingSwitch(
                title = stringResource(R.string.settings_crop_banner),
                description = stringResource(R.string.settings_crop_banner_hint),
                checked = settings.cropBanner
            ) { v -> onChange(settings.copy(cropBanner = v)) }
        }

        SettingsSection(
            icon = Icons.Default.Public,
            tint = extra.green,
            title = stringResource(R.string.settings_section_network)
        ) {
            SettingSwitch(
                title = stringResource(R.string.settings_doh),
                description = stringResource(R.string.settings_doh_hint),
                checked = settings.dohEnabled
            ) { v -> onChange(settings.copy(dohEnabled = v)) }
            if (settings.dohEnabled) {
                SettingsDivider()
                SettingPicker(
                    title = stringResource(R.string.settings_doh_provider),
                    description = stringResource(R.string.settings_doh_provider_desc),
                    value = settings.dohProvider.label,
                    dialogTitle = stringResource(
                        R.string.settings_choose,
                        stringResource(R.string.settings_doh_provider)
                    ),
                    options = DohProvider.entries.map { it.label },
                    selectedIndex = DohProvider.entries.indexOf(settings.dohProvider)
                ) { i -> onChange(settings.copy(dohProvider = DohProvider.entries[i])) }
            }
        }

        SettingsSection(
            icon = Icons.Default.Backup,
            tint = extra.yellow,
            title = stringResource(R.string.settings_section_data)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(Space.md),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                SettingsActionTile(
                    icon = Icons.Default.Backup,
                    title = stringResource(R.string.settings_backup_short),
                    description = stringResource(R.string.settings_backup_desc),
                    background = extra.blue,
                    modifier = Modifier.weight(1f),
                    onClick = onExportBackup
                )
                SettingsActionTile(
                    icon = Icons.Default.Restore,
                    title = stringResource(R.string.settings_restore_short),
                    description = stringResource(R.string.settings_restore_desc),
                    background = extra.green,
                    modifier = Modifier.weight(1f),
                    onClick = onImportBackup
                )
            }
            SettingsDivider()
            SettingsManageFiles(
                manageGranted = manageGranted,
                onRequestManage = onRequestManage
            )
        }

        SettingsSection(
            icon = Icons.Default.BugReport,
            tint = MaterialTheme.colorScheme.primary,
            iconTint = MaterialTheme.colorScheme.onPrimary,
            title = stringResource(R.string.settings_section_diagnostics)
        ) {
            SettingsDiagnostics(
                diagResult = diagResult,
                onRunDiagnostics = onRunDiagnostics
            )
        }

        Spacer(Modifier.height(Space.xs))
        OutlinedButton(
            onClick = onReset,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Space.touch),
            shape = SettingShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            )
        ) { Text(stringResource(R.string.settings_reset)) }
        Spacer(Modifier.height(Space.md))
        Text(
            stringResource(R.string.settings_build, BuildConfig.VERSION_CODE),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(Space.xl))
    }
}

@Composable
private fun SettingsSection(
    icon: ImageVector,
    tint: Color,
    title: String,
    iconTint: Color = LocalExtraColors.current.onAccent,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(bottom = Space.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(Space.xxl)
                    .clip(RoundedCornerShape(Space.sm))
                    .background(tint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(Space.xl)
                )
            }
            Spacer(Modifier.width(Space.sm))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }
        Spacer(Modifier.height(Space.sm))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(SettingShape)
                .background(MaterialTheme.colorScheme.surface, SettingShape)
                .border(1.dp, MaterialTheme.colorScheme.outline, SettingShape)
        ) { content() }
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.md)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun SettingsHint(text: String, mono: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = if (mono) FontFamily.Monospace else null,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Space.lg, end = Space.lg, bottom = Space.md)
    )
}

/**
 * Pilihan 2-3 opsi sebagai segmented control penuh: nyaman disentuh
 * (48dp per segmen), nilai aktif jelas lewat isian pink, tanpa dialog.
 */
@Composable
private fun SettingSegmented(
    title: String,
    description: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val extra = LocalExtraColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.lg, vertical = Space.md)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(Space.xs))
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Space.md))
        val trackShape = RoundedCornerShape(Space.md)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(trackShape)
                .background(MaterialTheme.colorScheme.surfaceVariant, trackShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, trackShape)
                .padding(Space.xs)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs)
        ) {
            options.forEachIndexed { index, option ->
                val selected = index == selectedIndex
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = Space.touch)
                        .clip(RoundedCornerShape(Space.sm))
                        .background(if (selected) extra.pink else Color.Transparent)
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        option,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) extra.onAccent
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.xs)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingPicker(
    title: String,
    description: String,
    value: String,
    dialogTitle: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    var dialogOpen by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.lg, vertical = Space.md)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(Space.xs))
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Space.sm))
        val fieldShape = RoundedCornerShape(Space.sm)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Space.touch)
                .clip(fieldShape)
                .background(MaterialTheme.colorScheme.surfaceVariant, fieldShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, fieldShape)
                .clickable { dialogOpen = true }
                .padding(horizontal = Space.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(Space.xs))
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = dialogTitle,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Space.xl)
            )
        }
    }
    if (dialogOpen) {
        AlertDialog(
            onDismissRequest = { dialogOpen = false },
            title = { Text(dialogTitle) },
            text = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        // 6 baris opsi setinggi area sentuh + ruang napas.
                        .heightIn(max = Space.touch * 6 + Space.xxl)
                        .verticalScroll(rememberScrollState())
                ) {
                    options.forEachIndexed { index, option ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = Space.touch)
                                .clickable {
                                    onSelect(index)
                                    dialogOpen = false
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = index == selectedIndex,
                                onClick = {
                                    onSelect(index)
                                    dialogOpen = false
                                }
                            )
                            Spacer(Modifier.width(Space.sm))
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
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val extra = LocalExtraColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Space.touch)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onChange
            )
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.xs))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(Space.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = extra.onAccent,
                checkedTrackColor = extra.blue,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

@Composable
private fun SettingsActionTile(
    icon: ImageVector,
    title: String,
    description: String,
    background: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val extra = LocalExtraColors.current
    Column(
        modifier
            .heightIn(min = Space.touch + Space.xl)
            .clip(SettingShape)
            .background(background, SettingShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, SettingShape)
            .clickable(onClick = onClick)
            .padding(Space.md)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = extra.onAccent,
            modifier = Modifier.size(Space.xl)
        )
        Spacer(Modifier.height(Space.sm))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = extra.onAccent
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = extra.onAccent,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsPillButton(
    text: String,
    tint: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(Space.sm)
    Row(
        Modifier
            .heightIn(min = Space.touch)
            .clip(shape)
            .background(tint, shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = LocalExtraColors.current.onAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsManageFiles(
    manageGranted: Boolean,
    onRequestManage: () -> Unit
) {
    val extra = LocalExtraColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.lg, vertical = Space.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.settings_manage_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    stringResource(
                        if (manageGranted) R.string.settings_manage_on
                        else R.string.settings_manage_off_desc
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (manageGranted) {
                Spacer(Modifier.width(Space.sm))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(Space.xl))
                        .background(extra.green)
                        .padding(horizontal = Space.sm, vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = extra.onAccent,
                        modifier = Modifier.size(Space.lg)
                    )
                    Spacer(Modifier.width(Space.xs))
                    Text(
                        stringResource(R.string.settings_status_on),
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.onAccent,
                        maxLines = 1
                    )
                }
            }
        }
        if (!manageGranted) {
            Spacer(Modifier.height(Space.sm))
            SettingsPillButton(
                text = stringResource(R.string.settings_manage_action),
                tint = extra.pink,
                onClick = onRequestManage
            )
        }
    }
}

@Composable
private fun SettingsDiagnostics(
    diagResult: String,
    onRunDiagnostics: () -> Unit
) {
    val ctx = LocalContext.current
    val copiedMsg = stringResource(R.string.settings_copied)
    val extra = LocalExtraColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.lg, vertical = Space.md)
    ) {
        Text(
            stringResource(R.string.settings_diagnostics_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Space.md))
        SettingsPillButton(
            text = stringResource(R.string.settings_run),
            tint = extra.pink,
            onClick = onRunDiagnostics
        )
        if (diagResult.isNotBlank()) {
            Spacer(Modifier.height(Space.md))
            SelectionContainer {
                Text(
                    diagResult,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SettingShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant, SettingShape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, SettingShape)
                        .padding(Space.md)
                )
            }
            Spacer(Modifier.height(Space.sm))
            SettingsPillButton(
                text = stringResource(R.string.settings_copy),
                tint = extra.blue,
                onClick = {
                    val cm = ctx.getSystemService(
                        android.content.Context.CLIPBOARD_SERVICE
                    ) as android.content.ClipboardManager
                    cm.setPrimaryClip(
                        android.content.ClipData.newPlainText("diagnostik", diagResult)
                    )
                    android.widget.Toast
                        .makeText(ctx, copiedMsg, android.widget.Toast.LENGTH_SHORT)
                        .show()
                }
            )
        }
    }
}
