/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.content.settings.layouts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.lwjgl.LwjglVersion
import com.movtery.zalithlauncher.game.lwjgl.LwjglVersions
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.components.LittleTextLabel
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.liquidglass.controls.LiquidButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings > Launcher: choose the LWJGL build used to launch the game.
 *
 * Always offers the bundled builds (3.3.3 / 3.4.1) plus any user-imported build.
 * The wrong build can crash the game; changes apply on the next launch.
 */
@Composable
fun LwjglVersionSettingsCard(
    modifier: Modifier = Modifier,
    position: CardPosition
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val selectedId = LauncherSettings.launcherLwjglVersion.state
    var refreshKey by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(true) }
    var importing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<LwjglVersion?>(null) }

    val versions = remember(refreshKey) { LwjglVersions.allVersions() }
    val selected = versions.firstOrNull { it.id == selectedId }
    val selectionText = when {
        selectedId == LwjglVersions.ID_AUTOMATIC -> stringResource(R.string.settings_launcher_lwjgl_automatic)
        selected != null -> selected.displayName
        else -> stringResource(R.string.settings_launcher_lwjgl_automatic)
    }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importing = true
            errorMessage = null
            scope.launch {
                val hint = withContext(Dispatchers.IO) { LwjglVersions.queryDisplayName(context, uri) }
                val result = runCatching { LwjglVersions.importArchive(context, uri, hint) }
                importing = false
                result.onSuccess { version ->
                    LauncherSettings.launcherLwjglVersion.save(version.id)
                    refreshKey++
                }
                result.onFailure { e ->
                    errorMessage = e.message ?: e.javaClass.simpleName
                }
            }
        }
    }

    SettingsCard(
        modifier = modifier,
        position = position
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_launcher_lwjgl_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.settings_launcher_lwjgl_summary),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LittleTextLabel(
                    modifier = Modifier.padding(end = 4.dp),
                    text = selectionText,
                    singleLine = true
                )
                Icon(
                    modifier = Modifier
                        .size(24.dp)
                        .rotate(if (expanded) 0f else -90f),
                    painter = painterResource(R.drawable.ic_arrow_drop_up_rounded),
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    LwjglRadioRow(
                        selected = selectedId == LwjglVersions.ID_AUTOMATIC,
                        title = stringResource(R.string.settings_launcher_lwjgl_automatic),
                        subtitle = null,
                        onSelect = { LauncherSettings.launcherLwjglVersion.save(LwjglVersions.ID_AUTOMATIC) }
                    )
                    versions.forEach { version ->
                        LwjglRadioRow(
                            selected = selectedId == version.id,
                            title = version.displayName,
                            subtitle = stringResource(
                                if (version.isBundled) R.string.settings_launcher_lwjgl_bundled
                                else R.string.settings_launcher_lwjgl_imported
                            ),
                            onSelect = { LauncherSettings.launcherLwjglVersion.save(version.id) },
                            trailing = {
                                if (!version.isBundled) {
                                    IconButton(onClick = { pendingDelete = version }) {
                                        Icon(
                                            modifier = Modifier.size(20.dp),
                                            painter = painterResource(R.drawable.ic_delete_outlined),
                                            contentDescription = stringResource(R.string.generic_delete)
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.settings_launcher_lwjgl_warning),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )

            errorMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (importing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_launcher_lwjgl_importing),
                        style = MaterialTheme.typography.labelMedium
                    )
                } else {
                    LiquidButton(
                        onClick = {
                            importPicker.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-tar",
                                    "application/gzip",
                                    "application/x-xz",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        }
                    ) {
                        Text(text = stringResource(R.string.settings_launcher_lwjgl_import))
                    }
                }
            }
        }
    }

    pendingDelete?.let { version ->
        SimpleAlertDialog(
            title = stringResource(R.string.settings_launcher_lwjgl_delete_title),
            text = stringResource(R.string.settings_launcher_lwjgl_delete_message, version.displayName),
            onConfirm = {
                LwjglVersions.delete(version.id)
                if (LauncherSettings.launcherLwjglVersion.flow.value == version.id) {
                    LauncherSettings.launcherLwjglVersion.save(LwjglVersions.ID_AUTOMATIC)
                }
                refreshKey++
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun LwjglRadioRow(
    selected: Boolean,
    title: String,
    subtitle: String?,
    onSelect: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onSelect
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing()
    }
}
