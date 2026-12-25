package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stream
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SourceSiteEntity
import com.example.data.UrlSecurity
import com.example.data.UserSettings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaCoral
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.SkyBangla
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.parseHexColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ACCENT_CHOICES = listOf("#FF4D5A", "#FFB020", "#38BDF8", "#34D399", "#F472B6", "#818CF8")

@Composable
fun SourcesScreen(
    sources: List<SourceSiteEntity>,
    settings: UserSettings,
    isSyncingAll: Boolean,
    onSyncAll: () -> Unit,
    onSyncSource: (String) -> Unit,
    onOpenSource: (SourceSiteEntity) -> Unit,
    onToggleEnabled: (SourceSiteEntity) -> Unit,
    onDeleteSource: (SourceSiteEntity) -> Unit,
    onSaveSource: (id: String?, name: String, url: String, category: String, languages: String, accentHex: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    onResetDefaults: () -> Unit,
    onToggleAdShield: (Boolean) -> Unit,
    onToggleStreamDetector: (Boolean) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    contentPadding: PaddingValues,
) {
    var editingSource by remember { mutableStateOf<SourceSiteEntity?>(null) }
    var showSourceDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("sources_screen"),
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding() + 14.dp,
                bottom = contentPadding.calculateBottomPadding() + 92.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Connected Sources",
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Update domains anytime or add new movie/anime sites",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    IconButton(
                        onClick = onSyncAll,
                        enabled = !isSyncingAll,
                        modifier = Modifier.testTag("sources_sync_all_button"),
                    ) {
                        if (isSyncingAll) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = CinemaCoral,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_sync_all),
                                tint = CinemaCoral,
                            )
                        }
                    }
                }
            }

            items(sources, key = { it.id }) { source ->
                SourceManagerCard(
                    source = source,
                    onOpen = { onOpenSource(source) },
                    onSync = { onSyncSource(source.id) },
                    onToggleEnabled = { onToggleEnabled(source) },
                    onEdit = {
                        editingSource = source
                        showSourceDialog = true
                    },
                    onDelete = { onDeleteSource(source) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            item(key = "reset_defaults") {
                OutlinedButton(
                    onClick = onResetDefaults,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("reset_defaults_button"),
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_reset_defaults))
                }
            }

            // Player & Browser Settings
            item(key = "settings_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.section_settings),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Surface(
                        color = ObsidianSurfaceContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianOutline.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
                    ) {
                        Column {
                            SettingToggleRow(
                                icon = Icons.Rounded.Shield,
                                iconTint = EmeraldLive,
                                title = "Ad & Popup Shield",
                                subtitle = "Blocks popups, redirect ads, and external app jumps",
                                checked = settings.adShieldEnabled,
                                onCheckedChange = onToggleAdShield,
                                testTag = "setting_ad_shield",
                            )
                            HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.4f))
                            SettingToggleRow(
                                icon = Icons.Rounded.Stream,
                                iconTint = CinemaCoral,
                                title = "Direct Stream Detector",
                                subtitle = "Auto-detects .m3u8 & .mp4 videos for native HD player",
                                checked = settings.streamDetectorEnabled,
                                onCheckedChange = onToggleStreamDetector,
                                testTag = "setting_stream_detector",
                            )
                            HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.4f))
                            SettingToggleRow(
                                icon = Icons.Rounded.Sync,
                                iconTint = AmberGold,
                                title = "Auto-Sync New Releases",
                                subtitle = "Checks all enabled websites periodically in background",
                                checked = settings.autoSyncEnabled,
                                onCheckedChange = onToggleAutoSync,
                                testTag = "setting_auto_sync",
                            )
                            HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.4f))
                            SettingToggleRow(
                                icon = Icons.Rounded.DesktopWindows,
                                iconTint = SkyBangla,
                                title = "Default Desktop Mode",
                                subtitle = "Load desktop layout in the built-in browser",
                                checked = settings.defaultDesktopMode,
                                onCheckedChange = onToggleDesktopMode,
                                testTag = "setting_desktop_mode",
                            )
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingSource = null
                showSourceDialog = true
            },
            containerColor = CinemaCoral,
            contentColor = TextPrimary,
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.action_add_source)) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 20.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                )
                .testTag("add_source_fab"),
        )
    }

    if (showSourceDialog) {
        SourceEditDialog(
            initial = editingSource,
            onDismiss = { showSourceDialog = false },
            onSave = { name, url, category, languages, accent, onError ->
                onSaveSource(editingSource?.id, name, url, category, languages, accent) { ok, err ->
                    if (ok) showSourceDialog = false else onError(err ?: "Invalid URL")
                }
            },
        )
    }
}

@Composable
private fun SourceManagerCard(
    source: SourceSiteEntity,
    onOpen: () -> Unit,
    onSync: () -> Unit,
    onToggleEnabled: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = remember(source.accentColorHex) { parseHexColor(source.accentColorHex) }
    val timeLabel = remember(source.lastSyncedAt) {
        if (source.lastSyncedAt <= 0L) "Not synced yet"
        else SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(source.lastSyncedAt))
    }
    val statusBadge = when (source.lastSyncStatus) {
        SourceSiteEntity.SYNC_OK -> "${source.itemCount} indexed" to EmeraldLive
        SourceSiteEntity.SYNC_RUNNING -> "Syncing…" to AmberGold
        SourceSiteEntity.SYNC_BROWSER_NEEDED -> "Auto-indexing" to SkyBangla
        SourceSiteEntity.SYNC_ERROR -> "Retry sync" to CinemaCoral
        else -> "Ready" to TextSecondary
    }

    Surface(
        color = ObsidianSurfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = if (source.isEnabled) 0.35f else 0.12f), RoundedCornerShape(18.dp))
            .testTag("source_manager_card_${source.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.2f))
                        .clickable(onClick = onOpen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (source.category.contains("Anime", true)) {
                            Icons.Rounded.AutoAwesome
                        } else {
                            Icons.Rounded.Movie
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = UrlSecurity.extractHost(source.url),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = statusBadge.first,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusBadge.second,
                        )
                        Text(text = "•", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
                Switch(
                    checked = source.isEnabled,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = CinemaCoral,
                        checkedThumbColor = TextPrimary,
                    ),
                    modifier = Modifier.testTag("source_switch_${source.id}"),
                )
            }

            // Action strip (all 48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianSurfaceHigh),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("source_open_button_${source.id}"),
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Browse In-App", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onSync,
                        modifier = Modifier.testTag("source_sync_button_${source.id}"),
                    ) {
                        if (source.lastSyncStatus == SourceSiteEntity.SYNC_RUNNING) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_sync), tint = TextSecondary)
                        }
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("source_edit_button_${source.id}"),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.cd_edit), tint = TextSecondary)
                    }
                    if (!source.isDefault) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("source_delete_button_${source.id}"),
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.cd_delete), tint = CinemaCoral)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = CinemaCoral,
                checkedThumbColor = TextPrimary,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun SourceEditDialog(
    initial: SourceSiteEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, url: String, category: String, languages: String, accentHex: String, onError: (String) -> Unit) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember { mutableStateOf(initial?.url.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "Movies & Series") }
    var languages by remember { mutableStateOf(initial?.languages ?: "Hindi,English,Bangla") }
    var accentHex by remember { mutableStateOf(initial?.accentColorHex ?: ACCENT_CHOICES.first()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceContainer,
        title = {
            Text(
                text = if (initial == null) "Add Source Website" else "Edit Source",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Site name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("source_name_input"),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        error = null
                    },
                    label = { Text("Website URL (https://…)") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it, color = CinemaCoral) } },
                    modifier = Modifier.fillMaxWidth().testTag("source_url_input"),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (Movies, Anime, etc.)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = languages,
                    onValueChange = { languages = it },
                    label = { Text("Languages (Hindi, English, Bangla)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    ACCENT_CHOICES.forEach { hex ->
                        val color = parseHexColor(hex)
                        val selected = hex.equals(accentHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) TextPrimary else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { accentHex = hex },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, url, category, languages, accentHex) { error = it } },
                colors = ButtonDefaults.buttonColors(containerColor = CinemaCoral),
                modifier = Modifier.testTag("source_save_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        },
    )
}
