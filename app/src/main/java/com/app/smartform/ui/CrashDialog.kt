package com.app.smartform.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

private const val ISSUES = "https://github.com/atikulmunna/SmartForm/issues"

/** Shown on the first start after a crash. */
@Composable
fun CrashDialog(onShare: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SmartForm stopped working last time") },
        text = {
            Text(
                "Sorry about that. You can help fix it by sharing a short report. It says what failed, " +
                    "your phone model and Android version, and nothing about you or your workouts."
            )
        },
        confirmButton = { TextButton(onClick = onShare) { Text("Share report") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } }
    )
}

/** Lets the person pick an app to send [report] with. */
fun shareReport(context: Context, report: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "SmartForm crash report")
        .putExtra(Intent.EXTRA_TEXT, "Please post this at $ISSUES\n\n$report")
    try {
        context.startActivity(Intent.createChooser(send, "Share report"))
    } catch (_: ActivityNotFoundException) {
        // Nothing on this phone can share text.
    }
}
