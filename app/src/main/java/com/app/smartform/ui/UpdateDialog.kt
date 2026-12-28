package com.app.smartform.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.app.smartform.BuildConfig
import com.app.smartform.update.Release
import com.app.smartform.update.UpdateState
import java.io.File

/** Everything from "there is a new version" to handing it to Android. */
@Composable
fun UpdateDialog(
    state: UpdateState.Prompt,
    onDownload: () -> Unit,
    onInstallerOpened: () -> Unit,
    onLater: () -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val release = state.release

    if (state is UpdateState.Ready && !state.opened) {
        LaunchedEffect(state) {
            // Android doesn't let an app open anything while another one is in front.
            lifecycle.withResumed { openInstaller(context, state.file) }
            onInstallerOpened()
        }
    }

    val downloading = state is UpdateState.Downloading
    AlertDialog(
        onDismissRequest = onLater,
        // A stray tap next to the dialog shouldn't throw away half a download.
        properties = DialogProperties(dismissOnClickOutside = !downloading),
        title = {
            Text(
                when (state) {
                    is UpdateState.Available -> "SmartForm ${release.version} is here"
                    is UpdateState.Downloading -> "Downloading ${release.version}"
                    is UpdateState.DownloadFailed -> "The download didn't work"
                    is UpdateState.Ready -> "Ready to install"
                }
            )
        },
        text = {
            when (state) {
                is UpdateState.Available -> Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    release.notes.forEach { note ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("•")
                            Text(note)
                        }
                    }
                    val firstTime = !context.packageManager.canRequestPackageInstalls()
                    Text(
                        "You have ${BuildConfig.VERSION_NAME}. The download is ${release.megabytes} MB, and your calibration stays." +
                            if (firstTime) " Android will ask you to allow updates from SmartForm first." else "",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is UpdateState.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                    Text("${(state.progress * release.megabytes).toInt()} of ${release.megabytes} MB")
                }
                is UpdateState.DownloadFailed ->
                    Text("Check your connection and that there are ${release.megabytes} MB free, then try again.")
                is UpdateState.Ready -> Text("SmartForm closes while Android installs the update. Then just open it again.")
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> TextButton(onClick = onDownload) { Text("Update") }
                is UpdateState.Downloading -> Unit
                is UpdateState.DownloadFailed -> TextButton(onClick = onDownload) { Text("Try again") }
                is UpdateState.Ready -> TextButton(onClick = { openInstaller(context, state.file) }) { Text("Install") }
            }
        },
        dismissButton = { TextButton(onClick = onLater) { Text(if (downloading) "Cancel" else "Later") } }
    )
}

/**
 * Android asks before it installs anything. It only accepts a file that is signed with the same
 * key as this app, so nobody else's file can take its place.
 */
private fun openInstaller(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
    val install = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(install)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("${Release.RELEASES}/latest")))
        } catch (_: ActivityNotFoundException) {
            // Neither an installer nor a browser on this phone.
        }
    }
}
