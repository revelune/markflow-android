package com.markflow.app

import android.Manifest
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.markflow.app.data.AppearancePreferences
import com.markflow.app.domain.engine.OverlaySessionBus
import com.markflow.app.domain.model.PaperThemeMode
import com.markflow.app.overlay.PermissionHelper
import com.markflow.app.ui.home.StudioScreen
import com.markflow.app.ui.home.StudioViewModel
import com.markflow.app.ui.splash.SplashOverlay
import com.markflow.app.ui.theme.MarkFlowTheme

class MainActivity : ComponentActivity() {

    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppearancePreferences.load(this)

        setContent {
            val appearance by OverlaySessionBus.appearance.collectAsState()
            val darkBars = appearance.paperTheme != PaperThemeMode.DAY

            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (darkBars) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkBars) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
            }

            MarkFlowTheme(appearance = appearance) {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                var showOverlayPermissionDialog by remember { mutableStateOf(false) }
                var pendingLaunchAfterPermission by remember { mutableStateOf(false) }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        studioViewModel.loadBackdropImage(this@MainActivity, uri)
                    }
                }

                val notificationLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {
                    launchOverlayAndMinimize()
                }

                fun attemptLaunchOverlay() {
                    if (!PermissionHelper.canDrawOverlays(this@MainActivity)) {
                        showOverlayPermissionDialog = true
                        return
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !PermissionHelper.hasNotificationPermission(this@MainActivity)
                    ) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        launchOverlayAndMinimize()
                    }
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME && pendingLaunchAfterPermission) {
                            pendingLaunchAfterPermission = false
                            if (PermissionHelper.canDrawOverlays(this@MainActivity)) {
                                attemptLaunchOverlay()
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    StudioScreen(
                        viewModel = studioViewModel,
                        appearance = appearance,
                        onUpdateAppearance = { updated ->
                            AppearancePreferences.save(this@MainActivity, updated)
                        },
                        onPickBackdropImage = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRequestLaunchOverlay = { attemptLaunchOverlay() },
                        onStopOverlay = { PermissionHelper.stopOverlayService(this@MainActivity) },
                        showOverlayPermissionDialog = showOverlayPermissionDialog,
                        onDismissOverlayPermissionDialog = {
                            showOverlayPermissionDialog = false
                            pendingLaunchAfterPermission = false
                        },
                        onConfirmOverlayPermissionSettings = {
                            showOverlayPermissionDialog = false
                            pendingLaunchAfterPermission = true
                            startActivity(PermissionHelper.createOverlayPermissionIntent(this@MainActivity))
                        }
                    )

                    if (showSplash) {
                        SplashOverlay(
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }

    private fun launchOverlayAndMinimize() {
        PermissionHelper.startOverlayService(this)
        moveTaskToBack(true)
    }
}
