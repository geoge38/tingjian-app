package com.tingjian.app.ui

import android.app.Application
import android.media.AudioRecord
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tingjian.app.TingJianApp
import com.tingjian.app.data.CaptionDisplayMode
import com.tingjian.app.data.ChatMessage
import com.tingjian.app.data.SpeakerIdentity
import com.tingjian.app.engine.AudioRecorderHelper
import com.tingjian.app.engine.SpeechEngineManager
import com.tingjian.app.engine.StreamingAsrSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

data class EnrollmentUiState(
    val isRecording: Boolean = false,
    val targetLabel: String = "我自己",
    val isForMom: Boolean = true,
    val progressSeconds: Float = 0f,
    val amplitude: Float = 0f,
    val statusMessage: String = "",
    val isSuccess: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app: TingJianApp = application as TingJianApp
    val prefs = app.prefs
    val speechEngine = app.speechEngine
    val conversationStore = app.conversationStore

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    // Live caption listening state
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _manualSpeakerIsSelf = MutableStateFlow(false)
    val manualSpeakerIsSelf: StateFlow<Boolean> = _manualSpeakerIsSelf.asStateFlow()

    private val _listenError = MutableStateFlow<String?>(null)
    val listenError: StateFlow<String?> = _listenError.asStateFlow()

    // Voiceprint enrollment state (supports Mom AND named family members)
    private val _enrollmentState = MutableStateFlow(EnrollmentUiState())
    val enrollmentState: StateFlow<EnrollmentUiState> = _enrollmentState.asStateFlow()

    private var listenJob: Job? = null
    private var activeSession: StreamingAsrSession? = null
    private var enrollJob: Job? = null

    fun openSettings() {
        stopListening()
        _showSettings.value = true
    }

    fun closeSettings() {
        stopEnrollment()
        _showSettings.value = false
    }

    fun setDisplayMode(mode: CaptionDisplayMode) {
        prefs.setDisplayMode(mode)
    }

    fun toggleHighContrastDark() {
        prefs.setHighContrastDark(!prefs.highContrastDark.value)
    }

    fun toggleOnlyShowOthers() {
        prefs.setOnlyShowOthers(!prefs.onlyShowOthers.value)
    }

    fun setManualSpeaker(isSelf: Boolean) {
        if (_manualSpeakerIsSelf.value != isSelf) {
            viewModelScope.launch(Dispatchers.IO) {
                activeSession?.flushAndReset()
            }
            _manualSpeakerIsSelf.value = isSelf
        }
    }

    fun toggleAutoSpeaker(enabled: Boolean) {
        prefs.setAutoSpeakerDistinction(enabled)
    }

    fun startListening() {
        if (_isListening.value) return
        _listenError.value = null
        stopEnrollment()

        speechEngine.claimAudioOwner(OWNER_MAIN) {
            stopListening()
        }

        _isListening.value = true
        listenJob = viewModelScope.launch(Dispatchers.IO) {
            if (!speechEngine.initializeBlocking()) {
                _listenError.value = "离线语音模型加载失败，请重启应用"
                _isListening.value = false
                speechEngine.releaseAudioOwner(OWNER_MAIN)
                return@launch
            }

            var recorder: AudioRecord? = null
            var session: StreamingAsrSession? = null
            try {
                recorder = AudioRecorderHelper.createMicrophoneRecorder(preferVoiceRecognition = true)
                if (recorder == null) {
                    _listenError.value = "无法打开麦克风，请检查麦克风权限"
                    return@launch
                }

                session = speechEngine.createStreamingSession(
                    autoIdentifySpeaker = { prefs.autoSpeakerDistinction.value },
                    manualSpeakerProvider = {
                        if (_manualSpeakerIsSelf.value) SpeakerIdentity.SELF else SpeakerIdentity.OTHER_DEFAULT
                    },
                    audioBoostProvider = { prefs.audioBoostEnabled.value },
                    onPartial = { text, speaker, amp ->
                        _amplitude.value = amp
                        conversationStore.updatePartial(text, speaker, amp)
                    },
                    onFinal = { text, speaker, embedding ->
                        conversationStore.addMessage(
                            text = text,
                            speaker = speaker,
                            embedding = embedding
                        )
                    }
                )
                activeSession = session
                if (session == null) {
                    _listenError.value = "语音引擎未就绪"
                    return@launch
                }

                val buffer = ShortArray(1600) // 100ms at 16kHz
                recorder.startRecording()

                while (isActive && _isListening.value) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        session.acceptPcm16(buffer, read)
                    }
                }
            } catch (e: Exception) {
                _listenError.value = "收音中断：${e.localizedMessage ?: "请重试"}"
            } finally {
                activeSession = null
                try {
                    session?.close()
                } catch (_: Exception) {
                }
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                try {
                    recorder?.release()
                } catch (_: Exception) {
                }
                _amplitude.value = 0f
                _isListening.value = false
                conversationStore.clearPartial()
                speechEngine.releaseAudioOwner(OWNER_MAIN)
            }
        }
    }

    fun stopListening() {
        _isListening.value = false
        listenJob?.cancel()
        listenJob = null
        speechEngine.releaseAudioOwner(OWNER_MAIN)
    }

    fun clearConversation() {
        conversationStore.clearAll()
        speechEngine.speakerIdentifier.resetSessionSpeakers()
    }

    /**
     * Marks a bubble (and that speaker's bubbles) as Mom ("我自己") and learns her voiceprint.
     */
    fun markMessageAsSelfAndLearn(message: ChatMessage) {
        val prevId = message.speakerId
        message.embedding?.let { emb ->
            speechEngine.speakerIdentifier.learnMomFromEmbedding(
                embedding = emb,
                speakerIdToRemove = prevId
            )
        }
        if (prevId != SpeakerIdentity.ID_SELF) {
            conversationStore.relabelSpeakerMessages(prevId, SpeakerIdentity.SELF)
        } else {
            conversationStore.relabelSingleMessage(message.id, SpeakerIdentity.SELF)
        }
    }

    fun markMessageAsOther(message: ChatMessage) {
        conversationStore.relabelSingleMessage(message.id, SpeakerIdentity.OTHER_DEFAULT)
    }

    /**
     * Renames a speaker and optionally persists their voiceprint permanently under that family name
     * (works directly from a live face-to-face chat OR an iPhone WeChat video call!).
     */
    fun renameAndRememberSpeaker(message: ChatMessage, newName: String, rememberVoiceprint: Boolean) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return

        if (rememberVoiceprint && message.embedding != null) {
            val savedIdentity = speechEngine.speakerIdentifier.learnFamilyMemberFromEmbedding(
                name = trimmed,
                embedding = message.embedding,
                speakerIdToRemove = message.speakerId
            )
            conversationStore.relabelSpeakerMessages(message.speakerId, savedIdentity)
        } else {
            speechEngine.speakerIdentifier.renameSpeaker(message.speakerId, trimmed)
            conversationStore.renameSpeaker(message.speakerId, trimmed)
        }
    }

    // --- Voiceprint Enrollment (6 seconds for Mom or any named family member) ---

    fun startMomVoiceprintEnrollment() {
        startVoiceprintEnrollment(targetLabel = "我自己（妈妈）", isForMom = true)
    }

    fun startFamilyVoiceprintEnrollment(memberName: String) {
        val clean = memberName.trim()
        if (clean.isEmpty()) return
        startVoiceprintEnrollment(targetLabel = clean, isForMom = false)
    }

    private fun startVoiceprintEnrollment(targetLabel: String, isForMom: Boolean) {
        if (_enrollmentState.value.isRecording) return
        stopListening()

        speechEngine.claimAudioOwner(OWNER_ENROLL) {
            stopEnrollment()
        }

        _enrollmentState.value = EnrollmentUiState(
            isRecording = true,
            targetLabel = targetLabel,
            isForMom = isForMom,
            progressSeconds = 0f,
            statusMessage = if (isForMom) {
                "请妈妈用平时说话的音量，朗读下方文字（约 6 秒）"
            } else {
                "请「$targetLabel」正常说话或打开 iPhone 视频外放说话（约 6 秒）"
            }
        )

        enrollJob = viewModelScope.launch(Dispatchers.IO) {
            if (!speechEngine.initializeBlocking()) {
                _enrollmentState.value = EnrollmentUiState(
                    targetLabel = targetLabel,
                    isForMom = isForMom,
                    statusMessage = "模型未就绪，请稍后再试"
                )
                speechEngine.releaseAudioOwner(OWNER_ENROLL)
                return@launch
            }

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecorderHelper.createMicrophoneRecorder(preferVoiceRecognition = true)
                if (recorder == null) {
                    _enrollmentState.value = EnrollmentUiState(
                        targetLabel = targetLabel,
                        isForMom = isForMom,
                        statusMessage = "无法打开麦克风"
                    )
                    return@launch
                }

                val targetSamples = SpeechEngineManager.SAMPLE_RATE * 6
                val collected = FloatArray(targetSamples)
                var collectedCount = 0
                val buffer = ShortArray(1600)

                recorder.startRecording()

                while (isActive && _enrollmentState.value.isRecording && collectedCount < targetSamples) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) continue

                    var sumSq = 0.0
                    val toCopy = minOf(read, targetSamples - collectedCount)
                    for (i in 0 until toCopy) {
                        val f = buffer[i] / 32768.0f
                        collected[collectedCount + i] = f
                        sumSq += f * f
                    }
                    collectedCount += toCopy
                    val rms = sqrt(sumSq / toCopy.coerceAtLeast(1)).toFloat()
                    val amp = (rms * 6.5f).coerceIn(0f, 1f)
                    _enrollmentState.value = _enrollmentState.value.copy(
                        progressSeconds = collectedCount.toFloat() / SpeechEngineManager.SAMPLE_RATE,
                        amplitude = amp
                    )
                }

                if (collectedCount >= SpeechEngineManager.SAMPLE_RATE * 2) {
                    val slice = collected.copyOf(collectedCount)
                    val success = if (isForMom) {
                        speechEngine.speakerIdentifier.enrollMomFromAudio(slice)
                    } else {
                        speechEngine.speakerIdentifier.enrollFamilyMemberFromAudio(targetLabel, slice) != null
                    }
                    _enrollmentState.value = if (success) {
                        EnrollmentUiState(
                            isRecording = false,
                            targetLabel = targetLabel,
                            isForMom = isForMom,
                            progressSeconds = 6f,
                            isSuccess = true,
                            statusMessage = if (isForMom) {
                                "已记住妈妈的声音！妈妈说话将固定显示在右侧蓝色卡片。"
                            } else {
                                "已记住「$targetLabel」的声音！以后TA说话或打微信视频都会自动标出名字。"
                            }
                        )
                    } else {
                        EnrollmentUiState(
                            isRecording = false,
                            targetLabel = targetLabel,
                            isForMom = isForMom,
                            statusMessage = "声音太小，请靠近平板再读一遍试试"
                        )
                    }
                } else {
                    _enrollmentState.value = EnrollmentUiState(
                        isRecording = false,
                        targetLabel = targetLabel,
                        isForMom = isForMom,
                        statusMessage = "录音时间太短，请重新录入"
                    )
                }
            } finally {
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                try {
                    recorder?.release()
                } catch (_: Exception) {
                }
                speechEngine.releaseAudioOwner(OWNER_ENROLL)
            }
        }
    }

    fun stopEnrollment() {
        if (_enrollmentState.value.isRecording) {
            _enrollmentState.value = _enrollmentState.value.copy(isRecording = false)
        }
        enrollJob?.cancel()
        enrollJob = null
        speechEngine.releaseAudioOwner(OWNER_ENROLL)
    }

    fun clearMomVoiceprint() {
        speechEngine.speakerIdentifier.clearMomVoiceprint()
        _enrollmentState.value = EnrollmentUiState(statusMessage = "已清除妈妈声纹，可随时重新录入")
    }

    fun removeFamilyVoiceprint(profileId: String) {
        speechEngine.speakerIdentifier.removeFamilyVoiceprint(profileId)
    }

    override fun onCleared() {
        stopListening()
        stopEnrollment()
        super.onCleared()
    }

    companion object {
        private const val OWNER_MAIN = "main_caption"
        private const val OWNER_ENROLL = "enroll"
    }
}
