package com.tingjian.app.engine

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.tingjian.app.data.AppPreferences
import com.tingjian.app.data.SpeakerIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sqrt
import kotlin.math.tanh

sealed class EngineState {
    data object Loading : EngineState()
    data object Ready : EngineState()
    data class Error(val message: String) : EngineState()
}

/**
 * Singleton offline speech recognition & speaker diarization manager.
 * Tuned for dedicated bedside/tabletop Pad captioning (iPhone speakerphone, TV, and face-to-face).
 */
class SpeechEngineManager(
    private val appContext: Context,
    val prefs: AppPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _engineState = MutableStateFlow<EngineState>(EngineState.Loading)
    val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    private val _activeOwner = MutableStateFlow<String?>(null)
    val activeOwner: StateFlow<String?> = _activeOwner.asStateFlow()

    private val _ownerStopCallbacks = mutableMapOf<String, () -> Unit>()

    @Volatile
    private var recognizer: OnlineRecognizer? = null

    val speakerIdentifier = SpeakerIdentifier(prefs)

    private val initLock = Any()

    fun ensureInitialized() {
        if (_engineState.value is EngineState.Ready) return
        scope.launch {
            initializeBlocking()
        }
    }

    fun initializeBlocking(): Boolean {
        synchronized(initLock) {
            if (recognizer != null) {
                _engineState.value = EngineState.Ready
                return true
            }
            _engineState.value = EngineState.Loading
            return try {
                val assetManager = appContext.assets
                val config = OnlineRecognizerConfig(
                    featConfig = FeatureConfig(
                        sampleRate = SAMPLE_RATE,
                        featureDim = 80
                    ),
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = "models/asr/encoder.int8.onnx",
                            decoder = "models/asr/decoder.onnx",
                            joiner = "models/asr/joiner.int8.onnx"
                        ),
                        tokens = "models/asr/tokens.txt",
                        numThreads = 2,
                        debug = false,
                        provider = "cpu",
                        modelType = "zipformer2"
                    ),
                    // Crisp segmentation for iPhone video calls, TV, and lively family chats
                    endpointConfig = EndpointConfig(
                        rule1 = EndpointRule(
                            mustContainNonSilence = false,
                            minTrailingSilence = 2.0f,
                            minUtteranceLength = 0f
                        ),
                        rule2 = EndpointRule(
                            mustContainNonSilence = true,
                            minTrailingSilence = 0.65f,
                            minUtteranceLength = 0f
                        ),
                        rule3 = EndpointRule(
                            mustContainNonSilence = false,
                            minTrailingSilence = 0f,
                            minUtteranceLength = 9.5f
                        )
                    ),
                    enableEndpoint = true,
                    decodingMethod = "greedy_search"
                )
                recognizer = OnlineRecognizer(assetManager = assetManager, config = config)
                speakerIdentifier.initialize(assetManager)
                _engineState.value = EngineState.Ready
                Log.i(TAG, "Offline Sherpa-ONNX Zipformer2 + Speaker engine ready.")
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize speech engine", e)
                _engineState.value = EngineState.Error("离线语音模型加载失败：${e.localizedMessage ?: "未知错误"}")
                false
            }
        }
    }

    fun claimAudioOwner(owner: String, onForceStop: () -> Unit) {
        val previousToStop: (() -> Unit)?
        synchronized(_ownerStopCallbacks) {
            val prevOwner = _activeOwner.value
            previousToStop = if (prevOwner != null && prevOwner != owner) {
                _ownerStopCallbacks.remove(prevOwner)
            } else {
                null
            }
            _ownerStopCallbacks[owner] = onForceStop
            _activeOwner.value = owner
        }
        previousToStop?.invoke()
    }

    fun releaseAudioOwner(owner: String) {
        synchronized(_ownerStopCallbacks) {
            _ownerStopCallbacks.remove(owner)
            if (_activeOwner.value == owner) {
                _activeOwner.value = null
            }
        }
    }

    fun createStreamingSession(
        autoIdentifySpeaker: () -> Boolean,
        manualSpeakerProvider: () -> SpeakerIdentity,
        audioBoostProvider: () -> Boolean = { prefs.audioBoostEnabled.value },
        onPartial: (text: String, speaker: SpeakerIdentity, amplitude: Float) -> Unit,
        onFinal: (text: String, speaker: SpeakerIdentity, embedding: FloatArray?) -> Unit
    ): StreamingAsrSession? {
        val rec = recognizer ?: return null
        return StreamingAsrSession(
            recognizer = rec,
            speakerIdentifier = speakerIdentifier,
            autoIdentifySpeaker = autoIdentifySpeaker,
            manualSpeakerProvider = manualSpeakerProvider,
            audioBoostProvider = audioBoostProvider,
            onPartial = onPartial,
            onFinal = onFinal
        )
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val TAG = "SpeechEngineManager"
    }
}

/**
 * Stateful real-time streaming ASR session with smooth soft-AGC gain boost
 * so quieter speech from an iPhone speakerphone or TV is recognized accurately
 * without distorting closer live speech.
 */
class StreamingAsrSession(
    private val recognizer: OnlineRecognizer,
    private val speakerIdentifier: SpeakerIdentifier,
    private val autoIdentifySpeaker: () -> Boolean,
    private val manualSpeakerProvider: () -> SpeakerIdentity,
    private val audioBoostProvider: () -> Boolean,
    private val onPartial: (text: String, speaker: SpeakerIdentity, amplitude: Float) -> Unit,
    private val onFinal: (text: String, speaker: SpeakerIdentity, embedding: FloatArray?) -> Unit
) {
    private val stream: OnlineStream = recognizer.createStream()
    private val audioBuffer = FloatChunkBuffer(maxSamples = SpeechEngineManager.SAMPLE_RATE * 14)

    private var lastText = ""
    private var tentativeSpeaker: SpeakerIdentity = manualSpeakerProvider()
    private var lastPreviewCheckSamples = 0
    private var smoothedGain = 1.0f
    private var closed = false

    fun acceptPcm16(pcm: ShortArray, count: Int) {
        if (closed || count <= 0) return
        val floats = FloatArray(count)
        var sumSq = 0.0
        for (i in 0 until count) {
            val f = pcm[i] / 32768.0f
            floats[i] = f
            sumSq += f * f
        }
        val rms = sqrt(sumSq / count).toFloat()

        // Smooth soft-AGC boost for distant iPhone speakerphone / TV audio
        if (audioBoostProvider()) {
            val targetGain = when {
                rms < 0.005f -> 1.0f // Don't amplify background room hiss
                rms < 0.14f -> (0.14f / rms).coerceIn(1.0f, 3.2f)
                else -> 1.0f
            }
            // Fast attack, smooth release
            val alpha = if (targetGain < smoothedGain) 0.45f else 0.18f
            smoothedGain = smoothedGain + alpha * (targetGain - smoothedGain)

            if (smoothedGain > 1.02f) {
                for (i in 0 until count) {
                    val boosted = floats[i] * smoothedGain
                    // Gentle soft limiter prevents harsh clipping on sudden loud voices
                    floats[i] = if (boosted > 0.85f || boosted < -0.85f) {
                        tanh(boosted.toDouble()).toFloat()
                    } else {
                        boosted
                    }
                }
            }
        } else {
            smoothedGain = 1.0f
        }

        val effectiveRms = rms * smoothedGain
        val amplitude = (effectiveRms * 5.8f).coerceIn(0f, 1f)
        acceptFloat(floats, amplitude)
    }

    fun acceptFloat(samples: FloatArray, amplitude: Float) {
        if (closed || samples.isEmpty()) return

        stream.acceptWaveform(samples, SpeechEngineManager.SAMPLE_RATE)
        audioBuffer.append(samples)

        while (recognizer.isReady(stream)) {
            recognizer.decode(stream)
        }

        val text = cleanChineseText(recognizer.getResult(stream).text)
        val isEndpoint = recognizer.isEndpoint(stream)

        if (text.isNotEmpty() && autoIdentifySpeaker() && speakerIdentifier.isReady()) {
            if (audioBuffer.size >= SpeechEngineManager.SAMPLE_RATE * 1.1 &&
                audioBuffer.size - lastPreviewCheckSamples >= SpeechEngineManager.SAMPLE_RATE * 1.3
            ) {
                lastPreviewCheckSamples = audioBuffer.size
                val preview = speakerIdentifier.identify(
                    samples = audioBuffer.toFloatArray(),
                    updateClusters = false,
                    fallbackSpeaker = tentativeSpeaker
                )
                tentativeSpeaker = preview.speaker
            }
        } else if (!autoIdentifySpeaker()) {
            tentativeSpeaker = manualSpeakerProvider()
        }

        if (isEndpoint) {
            if (text.isNotEmpty()) {
                val finalResult = if (autoIdentifySpeaker() && speakerIdentifier.isReady()) {
                    speakerIdentifier.identify(
                        samples = audioBuffer.toFloatArray(),
                        updateClusters = true,
                        fallbackSpeaker = tentativeSpeaker
                    )
                } else {
                    SpeakerIdentifier.IdentificationResult(
                        speaker = manualSpeakerProvider(),
                        embedding = null,
                        momSimilarity = 0f
                    )
                }
                tentativeSpeaker = finalResult.speaker
                onFinal(text, finalResult.speaker, finalResult.embedding)
            }
            recognizer.reset(stream)
            audioBuffer.clear()
            lastText = ""
            lastPreviewCheckSamples = 0
        } else {
            if (text != lastText || amplitude > 0.05f) {
                lastText = text
                onPartial(text, tentativeSpeaker, amplitude)
            }
        }
    }

    fun flushAndReset() {
        if (closed) return
        val text = cleanChineseText(recognizer.getResult(stream).text)
        if (text.isNotEmpty()) {
            val finalResult = if (autoIdentifySpeaker() && speakerIdentifier.isReady()) {
                speakerIdentifier.identify(
                    samples = audioBuffer.toFloatArray(),
                    updateClusters = true,
                    fallbackSpeaker = tentativeSpeaker
                )
            } else {
                SpeakerIdentifier.IdentificationResult(
                    speaker = manualSpeakerProvider(),
                    embedding = null,
                    momSimilarity = 0f
                )
            }
            onFinal(text, finalResult.speaker, finalResult.embedding)
        }
        recognizer.reset(stream)
        audioBuffer.clear()
        lastText = ""
        lastPreviewCheckSamples = 0
    }

    fun close() {
        if (closed) return
        flushAndReset()
        closed = true
        stream.release()
    }

    private fun cleanChineseText(raw: String): String {
        return raw.trim()
            .replace(Regex("(?<=[\\u4E00-\\u9FFF])\\s+(?=[\\u4E00-\\u9FFF])"), "")
            .replace(Regex("\\s{2,}"), " ")
    }
}

private class FloatChunkBuffer(private val maxSamples: Int) {
    private val chunks = ArrayDeque<FloatArray>()
    var size: Int = 0
        private set

    fun append(data: FloatArray) {
        chunks.addLast(data)
        size += data.size
        while (size > maxSamples && chunks.isNotEmpty()) {
            val removed = chunks.removeFirst()
            size -= removed.size
        }
    }

    fun toFloatArray(): FloatArray {
        val out = FloatArray(size)
        var offset = 0
        for (c in chunks) {
            System.arraycopy(c, 0, out, offset, c.size)
            offset += c.size
        }
        return out
    }

    fun clear() {
        chunks.clear()
        size = 0
    }
}
