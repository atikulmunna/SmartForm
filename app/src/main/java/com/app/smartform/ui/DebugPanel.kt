package com.app.smartform.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.RepThresholds

@Composable
fun DebugPanel(
    modeName: String,
    isRunning: Boolean,
    formOk: Boolean,
    effectiveRunning: Boolean,
    reps: Int,
    phase: String,
    angle: Double?,
    thresholds: RepThresholds,
    avgScore: Int,
    sessionGood: Int,
    sessionShallow: Int,
    sessionFast: Int,
    feedbackStatus: String,
    feedbackScore: Int,
    feedbackDetails: String,
    repDebug: String,
    lastQuality: RepQuality?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.BugReport,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Developer Debug", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Live rep-engine internals",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DebugPill(
                if (isRunning) "RUNNING" else "PAUSED",
                if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            DebugPill(
                if (formOk) "FORM OK" else "FORM ADJUST",
                if (formOk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
            )
            DebugPill(
                if (effectiveRunning) "COUNTING" else "IDLE",
                if (effectiveRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        DebugCard("Rep engine") {
            DebugRow("Mode", modeName)
            DebugRow("Reps", reps.toString())
            DebugRow("Phase", phase)
            DebugRow("Angle", angle?.let { "${it.toInt()}°" } ?: "none")
            DebugRow("Thresholds", "DOWN ${thresholds.downThresh.toInt()}° · UP ${thresholds.upThresh.toInt()}°")
        }

        lastQuality?.let {
            DebugCard("Last rep") {
                DebugRow("Verdict", it.verdict)
                DebugRow("Score", it.score.toString())
                DebugRow("Depth", "${it.depthPct}%")
                DebugRow("Tension", "${it.tempoMs} ms")
                if (it.tips.isNotBlank()) DebugRow("Tip", it.tips)
            }
        }

        DebugCard("Session") {
            DebugRow("Avg score", avgScore.toString())
            DebugRow("Good", sessionGood.toString())
            DebugRow("Shallow", sessionShallow.toString())
            DebugRow("Too fast", sessionFast.toString())
        }

        DebugCard("Posture") {
            DebugRow("Status", "$feedbackStatus ($feedbackScore)")
            DebugRow("Details", feedbackDetails)
        }

        DebugCard("Raw") {
            Text(
                repDebug.ifBlank { "none" },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DebugPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
private fun DebugCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun DebugRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.width(104.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
