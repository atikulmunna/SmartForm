package com.app.smartform.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.app.smartform.record.CameraAngle

/** Development only: asks what really happened in a recorded set. Closes only by a choice, so no set is lost. */
@Composable
fun SaveSetDialog(onSave: (reps: Int, angle: CameraAngle) -> Unit, onDiscard: () -> Unit) {
    // Starts at the usual set rather than at the app's own count, which is what's being tested.
    var reps by rememberSaveable { mutableIntStateOf(10) }
    var angle by rememberSaveable { mutableStateOf<CameraAngle?>(null) }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Save this set?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("How many reps did you really do?")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { reps-- }, enabled = reps > 0) { Icon(Icons.Rounded.Remove, "One less") }
                    Text(
                        "$reps",
                        Modifier.widthIn(min = 64.dp),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    IconButton(onClick = { reps++ }) { Icon(Icons.Rounded.Add, "One more") }
                }
                Text("Which side of you did the camera see?")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (choice in CameraAngle.entries) {
                        FilterChip(selected = angle == choice, onClick = { angle = choice }, label = { Text(choice.label) })
                    }
                }
                Text("Saves joints only, never video.")
            }
        },
        confirmButton = {
            TextButton(onClick = { angle?.let { onSave(reps, it) } }, enabled = angle != null) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDiscard) { Text("Don't save") } }
    )
}

private val CameraAngle.label: String
    get() = when (this) {
        CameraAngle.FRONT -> "Front"
        CameraAngle.ANGLED -> "Angled"
        CameraAngle.SIDE -> "Side"
    }
