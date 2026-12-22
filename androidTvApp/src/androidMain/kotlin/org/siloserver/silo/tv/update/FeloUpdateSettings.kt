package org.siloserver.silo.tv.update

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.siloserver.silo.tv.R
import org.siloserver.silo.tv.SiloTvApplication
import org.siloserver.silo.tv.ui.components.TvDialogDefaults
import org.siloserver.silo.tv.ui.components.tvDialogSurface
import org.siloserver.silo.tv.ui.screens.player.TvPlayerType
import org.siloserver.silo.tv.ui.screens.settings.SettingsActionRow
import org.siloserver.silo.tv.ui.screens.settings.SettingsGroup
import org.siloserver.silo.tv.ui.screens.settings.SettingsToggleRow

@Composable
internal fun FeloUpdateSettings() {
    val activity = LocalActivity.current ?: return
    val updater = (activity.application as SiloTvApplication).updater
    val scope = rememberCoroutineScope()
    var automatic by remember { mutableStateOf(updater.automatic) }
    var checking by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf<FeloRelease?>(null) }
    SettingsGroup(title = stringResource(R.string.felo_updates)) {
        SettingsActionRow(
            label = stringResource(if (checking) R.string.felo_update_checking else R.string.felo_update_check),
            onClick = {
                if (!checking) scope.launch {
                    checking = true
                    try {
                        available = updater.check()
                        if (available == null) Toast.makeText(activity, R.string.felo_update_current, Toast.LENGTH_SHORT).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(activity, R.string.felo_update_check_error, Toast.LENGTH_LONG).show()
                    } finally {
                        checking = false
                    }
                }
            },
        )
        SettingsToggleRow(
            label = stringResource(R.string.felo_update_auto),
            checked = automatic,
            onCheckedChange = { automatic = it; updater.automatic = it },
            caption = stringResource(R.string.felo_update_auto_hint),
        )
    }
    available?.let { release ->
        UpdateDialog(updater, release) { available = null }
    }
}

@Composable
private fun UpdateDialog(updater: FeloUpdater, release: FeloRelease, dismiss: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var progress by remember { mutableIntStateOf(-1) }
    var message by remember { mutableIntStateOf(0) }
    val notes = remember(release) {
        release.notes.replace(Regex("""\[([^]]+)]\([^)]+\)"""), "$1")
            .replace("**", "").replace("`", "").lines()
            .map { it.trimStart('#', ' ') }.filter { it.isNotBlank() }
    }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(TvDialogDefaults.Scrim), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.width(540.dp).heightIn(max = 450.dp).tvDialogSurface().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.felo_update_title, release.name), style = TvPlayerType.DialogTitle)
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(notes) { Text(it, modifier = Modifier.focusable(), color = Color.White) }
                }
                if (message != 0) Text(stringResource(message), color = Color.White)
                SettingsActionRow(
                    label = when (progress) {
                        -1 -> stringResource(R.string.felo_update_download)
                        100 -> stringResource(R.string.felo_update_verifying)
                        else -> stringResource(R.string.felo_update_progress, progress)
                    },
                    focusRequester = focus,
                    onClick = {
                        if (progress < 0) scope.launch {
                            message = 0
                            try {
                                if (!updater.canInstall()) {
                                    message = R.string.felo_update_permission
                                    updater.requestPermission(activity)
                                    return@launch
                                }
                                progress = 0
                                val file = updater.download(release) { progress = it }
                                updater.install(activity, file)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: IllegalArgumentException) {
                                message = R.string.felo_update_verify_error
                            } catch (_: java.io.IOException) {
                                message = R.string.felo_update_download_error
                            } catch (_: Exception) {
                                message = R.string.felo_update_install_error
                            } finally {
                                progress = -1
                            }
                        }
                    },
                )
                SettingsActionRow(label = stringResource(R.string.felo_update_cancel), onClick = dismiss)
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
