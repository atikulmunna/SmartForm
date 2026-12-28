package com.app.smartform

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import com.app.smartform.crash.CrashReports
import com.app.smartform.ui.CrashDialog
import com.app.smartform.ui.PermissionScreen
import com.app.smartform.ui.launch.LaunchScreen
import com.app.smartform.ui.launch.launchIsDue
import com.app.smartform.ui.shareReport
import com.app.smartform.ui.theme.SmartFormTheme
import com.app.smartform.ui.workout.WorkoutScreen
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The camera fills the whole screen, with light system icons on top of it.
        val overCamera = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = overCamera, navigationBarStyle = overCamera)
        setContent { AppRoot() }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun AppRoot() {
    val activity = LocalContext.current as Activity

    // Android stops showing its question after a second "Don't allow", and then only its
    // settings can turn the camera on. It doesn't say so, but offers no explanation either.
    var askingFailed by rememberSaveable { mutableStateOf(false) }
    val cameraPermission = rememberPermissionState(Manifest.permission.CAMERA) { granted ->
        askingFailed = !granted &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }

    var launching by remember { mutableStateOf(launchIsDue()) }

    val reports = remember { CrashReports(activity.applicationContext) }
    var crash by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (crash == null) crash = withContext(Dispatchers.IO) { reports.pending() } }
    val closeCrash = {
        crash = null
        reports.clear()
    }

    SmartFormTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            when (cameraPermission.status) {
                is PermissionStatus.Granted -> WorkoutScreen(covered = launching || crash != null)
                else -> PermissionScreen(
                    askingFailed = askingFailed,
                    onGrant = { cameraPermission.launchPermissionRequest() },
                    onOpenSettings = {
                        activity.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", activity.packageName, null)
                            )
                        )
                    }
                )
            }
            if (launching) LaunchScreen(onDone = { launching = false })
            crash?.takeIf { !launching }?.let { report ->
                CrashDialog(
                    onShare = {
                        shareReport(activity, report)
                        closeCrash()
                    },
                    onDismiss = closeCrash
                )
            }
        }
    }
}
