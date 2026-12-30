package com.tingjian.app.service

import android.accessibilityservice.AccessibilityService
import android.media.AudioRecord
import android.view.accessibility.AccessibilityEvent
import com.tingjian.app.engine.AudioRecorderHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Privacy-preserving accessibility service (canRetrieveWindowContent=false) used solely
 * to enable Android 10+ concurrent microphone capture for real-time captions while a deaf user
 * is on a WeChat video/voice call.
 */
class CallAudioAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _runningFlow.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: we never inspect or collect any screen content.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _runningFlow.value = false
        super.onDestroy()
    }

    fun openCallCompatibleRecorder(): AudioRecord? {
        return AudioRecorderHelper.createMicrophoneRecorder(preferVoiceRecognition = true)
    }

    companion object {
        @Volatile
        var instance: CallAudioAccessibilityService? = null
            private set

        private val _runningFlow = MutableStateFlow(false)
        val runningFlow: StateFlow<Boolean> = _runningFlow.asStateFlow()

        val isRunning: Boolean
            get() = instance != null
    }
}
