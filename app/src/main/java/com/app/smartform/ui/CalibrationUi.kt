package com.app.smartform.ui

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.smartform.calibration.CalibrationHint
import com.app.smartform.calibration.CalibrationProgress
import com.app.smartform.calibration.CalibrationStep
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.ui.theme.NeonLime
import com.app.smartform.ui.theme.QualityColors
import com.app.smartform.ui.workout.BigNumber
import com.app.smartform.ui.workout.OnCamera
import com.app.smartform.ui.workout.PillButton
import kotlinx.coroutines.delay

/** Explains calibration, and starts or undoes it. */
@Composable
fun CalibrationDialog(
    modeName: String,
    isCalibrated: Boolean,
    sounds: Boolean,
    onStart: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Calibrate ${modeName.lowercase()}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Sets full depth to how far you go, instead of the default.")
                Text(
                    "Put your phone where you'll train and tap Start. You'll have a few seconds to get " +
                        "into position, then hold two poses." +
                        if (sounds) " A beep means the pose is saved." else ""
                )
                Text(
                    if (isCalibrated) "Now using: your calibration" else "Now using: the default",
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isCalibrated) TextButton(onClick = onReset) { Text("Go back to the default") }
            }
        },
        confirmButton = { TextButton(onClick = onStart) { Text("Start") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Which pose to hold, and the countdown. Large, because it is read from a few steps away. */
@Composable
fun CalibrationPrompt(progress: CalibrationProgress, compact: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            if (progress.step == CalibrationStep.STRAIGHT) "Pose 1 of 2" else "Pose 2 of 2",
            style = OnCamera,
            color = NeonLime,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            poseText(progress.mode, progress.step),
            style = OnCamera,
            fontSize = 30.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp).widthIn(max = 420.dp)
        )
        if (progress.secondsLeft > 0) {
            BigNumber(progress.secondsLeft.toString(), compact, Modifier.padding(top = 20.dp), NeonLime)
        } else {
            Text(
                hintText(progress),
                style = OnCamera,
                color = QualityColors.Shallow,
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 12.dp).widthIn(max = 420.dp)
            )
        }
    }
}

@Composable
fun CalibrationControls(onCancel: () -> Unit) {
    PillButton("Cancel", onCancel, primary = false)
}

private fun poseText(mode: ExerciseMode, step: CalibrationStep): String {
    val straight = step == CalibrationStep.STRAIGHT
    return when (mode) {
        ExerciseMode.SQUAT -> if (straight) "Stand up straight" else "Squat to your lowest point and hold"
        ExerciseMode.PUSHUP -> if (straight) "Hold the top of a push-up" else "Lower to the bottom and hold"
        ExerciseMode.CURL -> if (straight) "Let your arms hang straight" else "Curl all the way up and hold"
    }
}

private fun hintText(progress: CalibrationProgress): String = when (progress.hint) {
    CalibrationHint.NOT_IN_POSITION -> progress.formIssue ?: "Step back so your whole body is in view"
    CalibrationHint.NOT_STRAIGHT ->
        if (progress.mode == ExerciseMode.SQUAT) "Straighten your legs" else "Straighten your arms"
    CalibrationHint.NOT_FAR_ENOUGH ->
        if (progress.mode == ExerciseMode.CURL) "Curl further up" else "Go lower"
    CalibrationHint.HOLD_STILL, null -> "Hold still"
}

/** Beeps, for when the screen is hard to see, such as during a push-up. */
suspend fun beep(times: Int) {
    // Throws if the phone has no free audio channel. Calibration works without sound too.
    val tones = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull() ?: return
    try {
        repeat(times) {
            tones.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
            delay(260)
        }
    } finally {
        tones.release()
    }
}
