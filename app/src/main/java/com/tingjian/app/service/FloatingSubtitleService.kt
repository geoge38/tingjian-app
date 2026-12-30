package com.tingjian.app.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.tingjian.app.MainActivity
import com.tingjian.app.TingJianApp
import com.tingjian.app.data.SpeakerIdentity
import com.tingjian.app.engine.AudioRecorderHelper
import com.tingjian.app.engine.SpeechEngineManager
import com.tingjian.app.engine.StreamingAsrSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class FloatingCaptureMode {
    WECHAT_CALL_MIC,
    VIDEO_INTERNAL_AUDIO
}

data class FloatingServiceState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val mode: FloatingCaptureMode = FloatingCaptureMode.WECHAT_CALL_MIC,
    val usingFallbackMic: Boolean = false,
    val statusHint: String = ""
)

class FloatingSubtitleService : Service() {

    private val app: TingJianApp get() = TingJianApp.instance
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var statusDotView: View? = null
    private var statusLabelView: TextView? = null
    private var modeSwitchButton: TextView? = null
    private var filterOthersButton: TextView? = null
    private var pauseButton: TextView? = null
    private var subtitleTextView: TextView? = null

    private var captureJob: Job? = null
    private var mediaProjection: MediaProjection? = null
    private var activeMode: FloatingCaptureMode = FloatingCaptureMode.WECHAT_CALL_MIC
    private var usingFallbackMic: Boolean = false
    private var isPaused: Boolean = false

    private data class OverlayLine(
        val speaker: SpeakerIdentity,
        val text: String
    )

    private val recentLines = ArrayDeque<OverlayLine>()
    private var livePartialLine: OverlayLine? = null
    private var warningBanner: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAllAndFinish()
                return START_NOT_STICKY
            }
            ACTION_START_WECHAT_CALL -> {
                activeMode = FloatingCaptureMode.WECHAT_CALL_MIC
                usingFallbackMic = false
                isPaused = false
                warningBanner = ""
                if (!startAsForeground(needsMediaProjection = false)) {
                    stopAllAndFinish()
                    return START_NOT_STICKY
                }
                ensureOverlayAttached()
                startCapturePipeline(projectionResultCode = null, projectionData = null)
            }
            ACTION_START_VIDEO_INTERNAL -> {
                val resultCode = intent.getIntExtra(EXTRA_PROJECTION_RESULT_CODE, Activity.RESULT_CANCELED)
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }
                val canUseProjection =
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        resultCode == Activity.RESULT_OK &&
                        data != null

                activeMode = if (canUseProjection) {
                    FloatingCaptureMode.VIDEO_INTERNAL_AUDIO
                } else {
                    FloatingCaptureMode.WECHAT_CALL_MIC
                }
                usingFallbackMic = !canUseProjection
                isPaused = false
                warningBanner = ""

                if (!startAsForeground(needsMediaProjection = canUseProjection)) {
                    stopAllAndFinish()
                    return START_NOT_STICKY
                }
                ensureOverlayAttached()
                startCapturePipeline(
                    projectionResultCode = if (canUseProjection) resultCode else null,
                    projectionData = if (canUseProjection) data else null
                )
            }
            else -> {
                if (!state.value.isRunning) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground(needsMediaProjection: Boolean): Boolean {
        val notification = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val types = if (needsMediaProjection) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(NOTIFICATION_ID, notification, types)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val types = if (needsMediaProjection) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(NOTIFICATION_ID, notification, types)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
            mainHandler.post {
                Toast.makeText(this, "启动悬浮字幕失败：请先开启麦克风和悬浮窗权限", Toast.LENGTH_LONG).show()
            }
            false
        }
    }

    private fun startCapturePipeline(projectionResultCode: Int?, projectionData: Intent?) {
        stopCaptureOnly()

        app.speechEngine.claimAudioOwner(OWNER_ID) {
            mainHandler.post { stopAllAndFinish() }
        }

        val capturedProjection: MediaProjection? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                projectionResultCode == Activity.RESULT_OK &&
                projectionData != null
            ) {
                try {
                    val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    mpm.getMediaProjection(projectionResultCode, projectionData)?.also { mp ->
                        mp.registerCallback(object : MediaProjection.Callback() {
                            override fun onStop() {
                                Log.i(TAG, "MediaProjection stopped by system")
                                if (activeMode == FloatingCaptureMode.VIDEO_INTERNAL_AUDIO && !usingFallbackMic) {
                                    usingFallbackMic = true
                                    warningBanner = "视频内录已停止，已自动切回外放收音"
                                    mainHandler.post {
                                        updateOverlayControls()
                                        renderSubtitleText()
                                    }
                                    restartWithMicrophoneFallback()
                                }
                            }
                        }, mainHandler)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "getMediaProjection failed", e)
                    null
                }
            } else {
                null
            }

        mediaProjection = capturedProjection
        if (activeMode == FloatingCaptureMode.VIDEO_INTERNAL_AUDIO && capturedProjection == null) {
            usingFallbackMic = true
        }

        publishState()
        mainHandler.post {
            updateOverlayControls()
            renderSubtitleText()
        }

        captureJob = serviceScope.launch {
            if (!app.speechEngine.initializeBlocking()) {
                warningBanner = "离线语音模型加载失败"
                mainHandler.post { renderSubtitleText() }
                return@launch
            }
            runAudioLoop(useInternalPlayback = (activeMode == FloatingCaptureMode.VIDEO_INTERNAL_AUDIO && !usingFallbackMic && mediaProjection != null))
        }
    }

    private fun restartWithMicrophoneFallback() {
        stopCaptureOnly(keepProjection = false)
        publishState()
        captureJob = serviceScope.launch {
            if (app.speechEngine.initializeBlocking()) {
                runAudioLoop(useInternalPlayback = false)
            }
        }
    }

    private fun runAudioLoop(useInternalPlayback: Boolean) {
        var recorder: AudioRecord? = null
        var session: StreamingAsrSession? = null

        try {
            recorder = if (useInternalPlayback && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && mediaProjection != null) {
                AudioRecorderHelper.createPlaybackCaptureRecorder(mediaProjection!!)
            } else {
                CallAudioAccessibilityService.instance?.openCallCompatibleRecorder()
                    ?: AudioRecorderHelper.createMicrophoneRecorder(preferVoiceRecognition = true)
            }

            if (recorder == null) {
                warningBanner = if (useInternalPlayback) {
                    "无法采集视频内音，点「切外放」继续识别"
                } else {
                    "麦克风被占用，请在「家人设置」开启通话收音增强"
                }
                mainHandler.post { renderSubtitleText() }
                return
            }

            val sourceTag = when {
                useInternalPlayback -> "视频字幕"
                activeMode == FloatingCaptureMode.WECHAT_CALL_MIC -> "微信通话"
                else -> "外放字幕"
            }

            session = app.speechEngine.createStreamingSession(
                autoIdentifySpeaker = { app.prefs.autoSpeakerDistinction.value },
                manualSpeakerProvider = { SpeakerIdentity.OTHER_DEFAULT },
                onPartial = { text, speaker, amplitude ->
                    val onlyOthers = app.prefs.floatingOnlyShowOthers.value
                    mainHandler.post {
                        updateLiveDot(amplitude)
                        if (text.isNotEmpty() && !(onlyOthers && speaker.isSelf)) {
                            livePartialLine = OverlayLine(speaker, text)
                            warningBanner = ""
                        } else if (text.isEmpty()) {
                            livePartialLine = null
                        }
                        renderSubtitleText()
                    }
                },
                onFinal = { text, speaker, embedding ->
                    // Save to shared conversation history so Mom can review everything after the call!
                    app.conversationStore.addMessage(
                        text = text,
                        speaker = speaker,
                        sourceTag = sourceTag,
                        embedding = embedding
                    )
                    val onlyOthers = app.prefs.floatingOnlyShowOthers.value
                    mainHandler.post {
                        livePartialLine = null
                        if (!(onlyOthers && speaker.isSelf)) {
                            recentLines.addLast(OverlayLine(speaker, text))
                            while (recentLines.size > 3) {
                                recentLines.removeFirst()
                            }
                        }
                        renderSubtitleText()
                    }
                }
            )

            if (session == null) {
                warningBanner = "语音识别尚未就绪"
                mainHandler.post { renderSubtitleText() }
                return
            }

            val buffer = ShortArray(1600) // 100ms at 16kHz
            recorder.startRecording()

            var consecutiveAllZeroChunks = 0
            var everHeardNonZero = false

            while (serviceScope.isActive && captureJob?.isActive == true) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read <= 0) continue

                if (isPaused) {
                    continue
                }

                var maxAbs = 0
                for (i in 0 until read) {
                    val v = abs(buffer[i].toInt())
                    if (v > maxAbs) maxAbs = v
                }

                if (maxAbs == 0) {
                    consecutiveAllZeroChunks++
                    // 4.5 seconds of pure digital zeros
                    if (consecutiveAllZeroChunks == 45) {
                        if (useInternalPlayback && !everHeardNonZero) {
                            warningBanner = "此视频可能禁止内录，已自动切到外放收音"
                            usingFallbackMic = true
                            mainHandler.post {
                                updateOverlayControls()
                                renderSubtitleText()
                            }
                            break
                        } else if (!useInternalPlayback) {
                            warningBanner = if (CallAudioAccessibilityService.isRunning) {
                                "等待声音输入（请确认通话已打开免提外放）"
                            } else {
                                "未收到声音：如正在微信通话，请开启「通话收音增强」"
                            }
                            mainHandler.post { renderSubtitleText() }
                        }
                    }
                } else {
                    everHeardNonZero = true
                    consecutiveAllZeroChunks = 0
                    if (warningBanner.isNotEmpty()) {
                        warningBanner = ""
                        mainHandler.post { renderSubtitleText() }
                    }
                }

                session.acceptPcm16(buffer, read)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Floating audio loop error", e)
            warningBanner = "收音中断：${e.localizedMessage ?: "请重试"}"
            mainHandler.post { renderSubtitleText() }
        } finally {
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
        }

        // Auto-fallback transition from blocked internal playback capture to microphone
        if (useInternalPlayback && usingFallbackMic && serviceScope.isActive) {
            publishState()
            runAudioLoop(useInternalPlayback = false)
        }
    }

    private fun ensureOverlayAttached() {
        if (overlayView != null) {
            updateOverlayControls()
            renderSubtitleText()
            return
        }

        val dm = resources.displayMetrics
        val density = dm.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EC0F172A"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(2), Color.parseColor("#475569"))
            }
        }

        // Top bar: drag handle + live dot + oversized buttons
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(12), dp(12)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#22C55E"))
            }
        }
        statusDotView = dot

        val statusTv = TextView(this).apply {
            text = "正在听..."
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        statusLabelView = statusTv

        fun makePillButton(label: String, bgColor: String, textColor: String = "#FFFFFF", onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(textColor))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(bgColor))
                    cornerRadius = dp(10).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = dp(6)
                }
                setOnClickListener { onClick() }
            }
        }

        val btnMinus = makePillButton("字-", "#334155") {
            app.prefs.decreaseFloatingFontSize()
            renderSubtitleText()
        }

        val btnPlus = makePillButton("字+", "#334155") {
            app.prefs.increaseFloatingFontSize()
            renderSubtitleText()
        }

        val btnFilterOthers = makePillButton("看双方", "#1E3A8A") {
            val next = !app.prefs.floatingOnlyShowOthers.value
            app.prefs.setFloatingOnlyShowOthers(next)
            updateOverlayControls()
            renderSubtitleText()
        }
        filterOthersButton = btnFilterOthers

        val btnModeSwitch = makePillButton("切外放", "#0F766E") {
            if (activeMode == FloatingCaptureMode.VIDEO_INTERNAL_AUDIO) {
                usingFallbackMic = !usingFallbackMic
                warningBanner = ""
                updateOverlayControls()
                publishState()
                stopCaptureOnly(keepProjection = true)
                captureJob = serviceScope.launch {
                    if (app.speechEngine.initializeBlocking()) {
                        runAudioLoop(useInternalPlayback = (!usingFallbackMic && mediaProjection != null))
                    }
                }
            }
        }
        modeSwitchButton = btnModeSwitch

        val btnPause = makePillButton("暂停", "#475569") {
            isPaused = !isPaused
            publishState()
            updateOverlayControls()
            renderSubtitleText()
        }
        pauseButton = btnPause

        val btnClose = makePillButton("✕ 关闭", "#DC2626") {
            stopAllAndFinish()
        }

        topBar.addView(dot)
        topBar.addView(statusTv)
        topBar.addView(btnMinus)
        topBar.addView(btnPlus)
        topBar.addView(btnFilterOthers)
        topBar.addView(btnModeSwitch)
        topBar.addView(btnPause)
        topBar.addView(btnClose)

        val subtitleTv = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, app.prefs.floatingFontSizeSp.value.toFloat())
            setLineSpacing(dp(4).toFloat(), 1.15f)
            minLines = 2
            maxLines = 4
            text = "等待说话声音…（按住上方可拖动位置）"
        }
        subtitleTextView = subtitleTv

        root.addView(topBar)
        root.addView(subtitleTv)

        val maxOverlayWidth = minOf((dm.widthPixels * 0.94f).toInt(), dp(680))
        val params = WindowManager.LayoutParams(
            maxOverlayWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = (dm.heightPixels * 0.62f).toInt()
        }

        // Smooth drag-to-move on the subtitle bar
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        val dragListener = View.OnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = (initialY + (event.rawY - initialTouchY).toInt())
                        .coerceIn(dp(24), dm.heightPixels - dp(120))
                    try {
                        windowManager?.updateViewLayout(root, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                else -> false
            }
        }
        subtitleTv.setOnTouchListener(dragListener)
        statusTv.setOnTouchListener(dragListener)

        try {
            windowManager?.addView(root, params)
            overlayView = root
            layoutParams = params
            updateOverlayControls()
            renderSubtitleText()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating overlay", e)
            Toast.makeText(this, "请先授予「显示在其他应用上层」悬浮窗权限", Toast.LENGTH_LONG).show()
            stopAllAndFinish()
        }
    }

    private fun updateOverlayControls() {
        val statusText = when {
            isPaused -> "已暂停（拖动移位）"
            activeMode == FloatingCaptureMode.VIDEO_INTERNAL_AUDIO && !usingFallbackMic -> "视频内录字幕"
            activeMode == FloatingCaptureMode.VIDEO_INTERNAL_AUDIO && usingFallbackMic -> "视频外放字幕"
            else -> "通话/外放字幕"
        }
        statusLabelView?.text = statusText
        pauseButton?.text = if (isPaused) "继续" else "暂停"

        val onlyOthers = app.prefs.floatingOnlyShowOthers.value
        filterOthersButton?.apply {
            visibility = if (app.prefs.hasMomVoiceprint.value) View.VISIBLE else View.GONE
            text = if (onlyOthers) "只看对方" else "看双方"
            (background as? GradientDrawable)?.setColor(
                Color.parseColor(if (onlyOthers) "#15803D" else "#1E3A8A")
            )
        }

        modeSwitchButton?.apply {
            visibility = if (activeMode == FloatingCaptureMode.VIDEO_INTERNAL_AUDIO && mediaProjection != null) {
                View.VISIBLE
            } else {
                View.GONE
            }
            text = if (usingFallbackMic) "切内录" else "切外放"
        }
    }

    private fun updateLiveDot(amplitude: Float) {
        val dotBg = statusDotView?.background as? GradientDrawable ?: return
        val color = when {
            isPaused -> Color.parseColor("#94A3B8")
            amplitude > 0.12f -> Color.parseColor("#4ADE80")
            else -> Color.parseColor("#16A34A")
        }
        dotBg.setColor(color)
    }

    private fun renderSubtitleText() {
        val tv = subtitleTextView ?: return
        val fontSize = app.prefs.floatingFontSizeSp.value.toFloat()
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize)

        val builder = SpannableStringBuilder()

        if (warningBanner.isNotEmpty()) {
            val start = builder.length
            builder.append("提示：$warningBanner\n")
            builder.setSpan(
                ForegroundColorSpan(Color.parseColor("#FCA5A5")),
                start,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        val displayItems = ArrayList<OverlayLine>(4)
        displayItems.addAll(recentLines.takeLast(2))
        livePartialLine?.let { displayItems.add(it) }

        if (displayItems.isEmpty() && warningBanner.isEmpty()) {
            val hint = if (isPaused) {
                "字幕已暂停，点上方「继续」恢复"
            } else {
                "正在听声音… 说话后会立即出现大字字幕（按住这里可上下拖动）"
            }
            val start = builder.length
            builder.append(hint)
            builder.setSpan(
                ForegroundColorSpan(Color.parseColor("#CBD5E1")),
                start,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            tv.text = builder
            return
        }

        displayItems.forEachIndexed { idx, line ->
            if (idx > 0) builder.append("\n")
            val tagColor = speakerOverlayColor(line.speaker)
            val textColor = if (line.speaker.isSelf) {
                Color.parseColor("#BAE6FD")
            } else {
                Color.WHITE
            }
            val prefix = "${line.speaker.displayName}："
            val pStart = builder.length
            builder.append(prefix)
            builder.setSpan(
                ForegroundColorSpan(tagColor),
                pStart,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.setSpan(
                StyleSpan(Typeface.BOLD),
                pStart,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )

            val tStart = builder.length
            builder.append(line.text)
            builder.setSpan(
                ForegroundColorSpan(textColor),
                tStart,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        tv.text = builder
    }

    private fun speakerOverlayColor(speaker: SpeakerIdentity): Int {
        if (speaker.isSelf) return Color.parseColor("#38BDF8") // Sky blue for Mom
        return when (speaker.colorIndex % 5) {
            1 -> Color.parseColor("#FDE047") // Bright Gold
            2 -> Color.parseColor("#6EE7B7") // Bright Mint
            3 -> Color.parseColor("#FDBA74") // Warm Orange
            4 -> Color.parseColor("#E9D5FF") // Bright Lavender
            else -> Color.parseColor("#F9A8D4") // Soft Pink
        }
    }

    private fun stopCaptureOnly(keepProjection: Boolean = false) {
        captureJob?.cancel()
        captureJob = null
        if (!keepProjection) {
            try {
                mediaProjection?.stop()
            } catch (_: Exception) {
            }
            mediaProjection = null
        }
    }

    private fun stopAllAndFinish() {
        stopCaptureOnly(keepProjection = false)
        app.speechEngine.releaseAudioOwner(OWNER_ID)
        mainHandler.post {
            overlayView?.let {
                try {
                    windowManager?.removeView(it)
                } catch (_: Exception) {
                }
            }
            overlayView = null
        }
        _state.value = FloatingServiceState(isRunning = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun publishState() {
        _state.value = FloatingServiceState(
            isRunning = true,
            isPaused = isPaused,
            mode = activeMode,
            usingFallbackMic = usingFallbackMic,
            statusHint = warningBanner
        )
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "听见实时悬浮字幕",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "在微信视频通话和看视频时提供实时大字字幕"
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingSubtitleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("听见 · 悬浮字幕运行中")
            .setContentText("正在实时将声音转成大字字幕")
            .setContentIntent(openIntent)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "关闭字幕",
                    stopIntent
                ).build()
            )
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopCaptureOnly(keepProjection = false)
        app.speechEngine.releaseAudioOwner(OWNER_ID)
        overlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        _state.value = FloatingServiceState(isRunning = false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FloatingSubtitleService"
        private const val CHANNEL_ID = "tingjian_floating_subtitles"
        private const val NOTIFICATION_ID = 1001
        private const val OWNER_ID = "floating"

        const val ACTION_START_WECHAT_CALL = "com.tingjian.app.START_WECHAT_CALL"
        const val ACTION_START_VIDEO_INTERNAL = "com.tingjian.app.START_VIDEO_INTERNAL"
        const val ACTION_STOP = "com.tingjian.app.STOP_FLOATING"
        const val EXTRA_PROJECTION_RESULT_CODE = "projection_result_code"
        const val EXTRA_PROJECTION_DATA = "projection_data"

        private val _state = MutableStateFlow(FloatingServiceState())
        val state: StateFlow<FloatingServiceState> = _state.asStateFlow()

        fun startWeChatCallSubtitles(context: Context) {
            val intent = Intent(context, FloatingSubtitleService::class.java).apply {
                action = ACTION_START_WECHAT_CALL
            }
            context.startForegroundService(intent)
        }

        fun startVideoSubtitles(context: Context, resultCode: Int, data: Intent?) {
            val intent = Intent(context, FloatingSubtitleService::class.java).apply {
                action = ACTION_START_VIDEO_INTERNAL
                putExtra(EXTRA_PROJECTION_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingSubtitleService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
