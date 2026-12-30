package com.tingjian.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tingjian.app.engine.EngineState
import com.tingjian.app.service.FloatingSubtitleService
import com.tingjian.app.ui.MainViewModel
import com.tingjian.app.ui.screens.ConversationScreen
import com.tingjian.app.ui.screens.FamilySettingsScreen
import com.tingjian.app.ui.theme.TingJianTheme
import com.tingjian.app.util.PermissionHelper

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var hasMicPermission by mutableStateOf(false)
    private var hasOverlayPermission by mutableStateOf(false)
    private var pendingMicAction: (() -> Unit)? = null
    private var autoStartAttempted = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPermission = results[Manifest.permission.RECORD_AUDIO] == true ||
            PermissionHelper.hasRecordAudio(this)
        if (hasMicPermission) {
            pendingMicAction?.invoke()
        } else {
            Toast.makeText(this, "需要麦克风权限才能把声音转成大字", Toast.LENGTH_LONG).show()
        }
        pendingMicAction = null
    }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.stopListening()
            FloatingSubtitleService.startVideoSubtitles(this, result.resultCode, result.data)
            Toast.makeText(this, "本机看视频悬浮字幕已开启", Toast.LENGTH_LONG).show()
        } else {
            viewModel.stopListening()
            FloatingSubtitleService.startWeChatCallSubtitles(this)
            Toast.makeText(this, "已切到外放收音模式开启悬浮字幕", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshPermissions()

        setContent {
            val highContrastDark by viewModel.prefs.highContrastDark.collectAsState()
            val keepScreenOn by viewModel.prefs.keepScreenOn.collectAsState()
            val autoStartListening by viewModel.prefs.autoStartListening.collectAsState()
            val engineState by viewModel.speechEngine.engineState.collectAsState()
            val showSettings by viewModel.showSettings.collectAsState()

            LaunchedEffect(keepScreenOn) {
                if (keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Optional zero-click auto-start when enabled in Family Settings
            LaunchedEffect(autoStartListening, engineState, hasMicPermission) {
                if (autoStartListening &&
                    !autoStartAttempted &&
                    engineState is EngineState.Ready &&
                    hasMicPermission &&
                    !showSettings
                ) {
                    autoStartAttempted = true
                    viewModel.startListening()
                }
            }

            TingJianTheme(highContrastDark = highContrastDark) {
                if (showSettings) {
                    FamilySettingsScreen(
                        viewModel = viewModel,
                        hasMicPermission = hasMicPermission,
                        hasOverlayPermission = hasOverlayPermission,
                        onRequestMicPermission = { ensureMicPermission {} },
                        onRequestMicAndEnrollMom = {
                            ensureMicPermission { viewModel.startMomVoiceprintEnrollment() }
                        },
                        onRequestMicAndEnrollFamily = { name ->
                            ensureMicPermission { viewModel.startFamilyVoiceprintEnrollment(name) }
                        },
                        onStartPadVideoFloating = { startVideoFloatingFlow() },
                        onStopFloatingSubtitles = { FloatingSubtitleService.stop(this) },
                        onBack = { viewModel.closeSettings() }
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isTablet = maxWidth >= 600.dp
                        ConversationScreen(
                            viewModel = viewModel,
                            isTablet = isTablet,
                            onRequestMicAndStart = {
                                ensureMicPermission { viewModel.startListening() }
                            },
                            onOpenSettings = { viewModel.openSettings() }
                        )
                    }
                }
            }
        }
    }

    private fun startVideoFloatingFlow() {
        if (!PermissionHelper.hasOverlayPermission(this)) {
            Toast.makeText(this, "请先授予「听见」悬浮窗权限", Toast.LENGTH_LONG).show()
            PermissionHelper.openOverlaySettings(this)
            return
        }
        ensureMicPermission {
            if (PermissionHelper.supportsInternalVideoAudio()) {
                val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
            } else {
                viewModel.stopListening()
                FloatingSubtitleService.startWeChatCallSubtitles(this)
            }
        }
    }

    private fun ensureMicPermission(onGranted: () -> Unit) {
        if (PermissionHelper.hasRecordAudio(this)) {
            hasMicPermission = true
            onGranted()
            return
        }
        pendingMicAction = onGranted
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        hasMicPermission = PermissionHelper.hasRecordAudio(this)
        hasOverlayPermission = PermissionHelper.hasOverlayPermission(this)
    }
}
