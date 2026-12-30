package com.tingjian.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CaptionDisplayMode {
    BUBBLES,   // 对话气泡：左右分栏、彩色卡片
    SUBTITLES  // 大字幕模式：全宽超大提词字幕，适合放 iPhone/电视旁
}

data class SavedVoiceProfile(
    val id: String,
    val name: String,
    val colorIndex: Int,
    val embedding: FloatArray
)

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("tingjian_prefs", Context.MODE_PRIVATE)

    private val _fontSizeSp = MutableStateFlow(prefs.getInt(KEY_FONT_SIZE, 36))
    val fontSizeSp: StateFlow<Int> = _fontSizeSp.asStateFlow()

    private val _floatingFontSizeSp = MutableStateFlow(prefs.getInt(KEY_FLOATING_FONT_SIZE, 30))
    val floatingFontSizeSp: StateFlow<Int> = _floatingFontSizeSp.asStateFlow()

    private val _displayMode = MutableStateFlow(loadDisplayMode())
    val displayMode: StateFlow<CaptionDisplayMode> = _displayMode.asStateFlow()

    private val _highContrastDark = MutableStateFlow(prefs.getBoolean(KEY_HIGH_CONTRAST_DARK, false))
    val highContrastDark: StateFlow<Boolean> = _highContrastDark.asStateFlow()

    private val _keepScreenOn = MutableStateFlow(prefs.getBoolean(KEY_KEEP_SCREEN_ON, true))
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _autoStartListening =
        MutableStateFlow(prefs.getBoolean(KEY_AUTO_START_LISTENING, false))
    val autoStartListening: StateFlow<Boolean> = _autoStartListening.asStateFlow()

    private val _audioBoostEnabled =
        MutableStateFlow(prefs.getBoolean(KEY_AUDIO_BOOST, true))
    val audioBoostEnabled: StateFlow<Boolean> = _audioBoostEnabled.asStateFlow()

    private val _autoSpeakerDistinction =
        MutableStateFlow(prefs.getBoolean(KEY_AUTO_SPEAKER, true))
    val autoSpeakerDistinction: StateFlow<Boolean> = _autoSpeakerDistinction.asStateFlow()

    private val _onlyShowOthers =
        MutableStateFlow(prefs.getBoolean(KEY_ONLY_SHOW_OTHERS, false))
    val onlyShowOthers: StateFlow<Boolean> = _onlyShowOthers.asStateFlow()

    private val _momThreshold = MutableStateFlow(prefs.getFloat(KEY_MOM_THRESHOLD, 0.42f))
    val momThreshold: StateFlow<Float> = _momThreshold.asStateFlow()

    private val _floatingOnlyShowOthers =
        MutableStateFlow(prefs.getBoolean(KEY_FLOATING_ONLY_OTHERS, false))
    val floatingOnlyShowOthers: StateFlow<Boolean> = _floatingOnlyShowOthers.asStateFlow()

    private val _hasMomVoiceprint = MutableStateFlow(loadMomEmbedding() != null)
    val hasMomVoiceprint: StateFlow<Boolean> = _hasMomVoiceprint.asStateFlow()

    private val _familyVoiceProfiles = MutableStateFlow(loadFamilyVoiceProfiles())
    val familyVoiceProfiles: StateFlow<List<SavedVoiceProfile>> = _familyVoiceProfiles.asStateFlow()

    private val _quickPhrases = MutableStateFlow(loadQuickPhrases())
    val quickPhrases: StateFlow<List<String>> = _quickPhrases.asStateFlow()

    fun setFontSizeSp(size: Int) {
        val clamped = size.coerceIn(22, 72)
        prefs.edit().putInt(KEY_FONT_SIZE, clamped).apply()
        _fontSizeSp.value = clamped
    }

    fun increaseFontSize() = setFontSizeSp(_fontSizeSp.value + 4)
    fun decreaseFontSize() = setFontSizeSp(_fontSizeSp.value - 4)

    fun setFloatingFontSizeSp(size: Int) {
        val clamped = size.coerceIn(18, 56)
        prefs.edit().putInt(KEY_FLOATING_FONT_SIZE, clamped).apply()
        _floatingFontSizeSp.value = clamped
    }

    fun increaseFloatingFontSize() = setFloatingFontSizeSp(_floatingFontSizeSp.value + 4)
    fun decreaseFloatingFontSize() = setFloatingFontSizeSp(_floatingFontSizeSp.value - 4)

    fun setDisplayMode(mode: CaptionDisplayMode) {
        prefs.edit().putString(KEY_DISPLAY_MODE, mode.name).apply()
        _displayMode.value = mode
    }

    fun setHighContrastDark(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIGH_CONTRAST_DARK, enabled).apply()
        _highContrastDark.value = enabled
    }

    fun setKeepScreenOn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
        _keepScreenOn.value = enabled
    }

    fun setAutoStartListening(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_START_LISTENING, enabled).apply()
        _autoStartListening.value = enabled
    }

    fun setAudioBoostEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUDIO_BOOST, enabled).apply()
        _audioBoostEnabled.value = enabled
    }

    fun setAutoSpeakerDistinction(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SPEAKER, enabled).apply()
        _autoSpeakerDistinction.value = enabled
    }

    fun setOnlyShowOthers(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ONLY_SHOW_OTHERS, enabled).apply()
        _onlyShowOthers.value = enabled
    }

    fun setMomThreshold(threshold: Float) {
        val clamped = threshold.coerceIn(0.25f, 0.65f)
        prefs.edit().putFloat(KEY_MOM_THRESHOLD, clamped).apply()
        _momThreshold.value = clamped
    }

    fun setFloatingOnlyShowOthers(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLOATING_ONLY_OTHERS, enabled).apply()
        _floatingOnlyShowOthers.value = enabled
    }

    fun saveMomEmbedding(embedding: FloatArray) {
        val serialized = embedding.joinToString(",")
        prefs.edit().putString(KEY_MOM_EMBEDDING, serialized).apply()
        _hasMomVoiceprint.value = true
    }

    fun loadMomEmbedding(): FloatArray? {
        val raw = prefs.getString(KEY_MOM_EMBEDDING, null) ?: return null
        if (raw.isBlank()) return null
        return try {
            raw.split(",").map { it.toFloat() }.toFloatArray()
        } catch (_: Exception) {
            null
        }
    }

    fun clearMomEmbedding() {
        prefs.edit().remove(KEY_MOM_EMBEDDING).apply()
        _hasMomVoiceprint.value = false
        if (_onlyShowOthers.value) {
            setOnlyShowOthers(false)
        }
    }

    fun saveFamilyVoiceProfile(profile: SavedVoiceProfile) {
        val current = _familyVoiceProfiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == profile.id || it.name == profile.name }
        if (idx >= 0) {
            current[idx] = profile
        } else {
            current.add(profile)
        }
        persistFamilyProfiles(current)
    }

    fun removeFamilyVoiceProfile(profileId: String) {
        val updated = _familyVoiceProfiles.value.filterNot { it.id == profileId }
        persistFamilyProfiles(updated)
    }

    private fun persistFamilyProfiles(list: List<SavedVoiceProfile>) {
        val encoded = list.joinToString(PROFILE_RECORD_SEP) { p ->
            "${p.id}$PROFILE_FIELD_SEP${p.name}$PROFILE_FIELD_SEP${p.colorIndex}$PROFILE_FIELD_SEP${p.embedding.joinToString(",")}"
        }
        prefs.edit().putString(KEY_FAMILY_PROFILES, encoded).apply()
        _familyVoiceProfiles.value = list
    }

    fun loadFamilyVoiceProfiles(): List<SavedVoiceProfile> {
        val raw = prefs.getString(KEY_FAMILY_PROFILES, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.split(PROFILE_RECORD_SEP).mapNotNull { rec ->
            val parts = rec.split(PROFILE_FIELD_SEP)
            if (parts.size != 4) return@mapNotNull null
            try {
                SavedVoiceProfile(
                    id = parts[0],
                    name = parts[1],
                    colorIndex = parts[2].toInt(),
                    embedding = parts[3].split(",").map { it.toFloat() }.toFloatArray()
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun loadDisplayMode(): CaptionDisplayMode {
        val raw = prefs.getString(KEY_DISPLAY_MODE, CaptionDisplayMode.BUBBLES.name)
        return try {
            CaptionDisplayMode.valueOf(raw ?: CaptionDisplayMode.BUBBLES.name)
        } catch (_: Exception) {
            CaptionDisplayMode.BUBBLES
        }
    }

    private fun loadQuickPhrases(): List<String> {
        val saved = prefs.getString(KEY_QUICK_PHRASES, null)
        if (saved.isNullOrBlank()) return DEFAULT_PHRASES
        return saved.split(PHRASE_DELIMITER).filter { it.isNotBlank() }.ifEmpty { DEFAULT_PHRASES }
    }

    companion object {
        private const val KEY_FONT_SIZE = "font_size_sp"
        private const val KEY_FLOATING_FONT_SIZE = "floating_font_size_sp"
        private const val KEY_DISPLAY_MODE = "display_mode_v1"
        private const val KEY_HIGH_CONTRAST_DARK = "high_contrast_dark"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_AUTO_START_LISTENING = "auto_start_listening"
        private const val KEY_AUDIO_BOOST = "audio_boost_enabled"
        private const val KEY_AUTO_SPEAKER = "auto_speaker_distinction"
        private const val KEY_ONLY_SHOW_OTHERS = "only_show_others"
        private const val KEY_MOM_THRESHOLD = "mom_threshold"
        private const val KEY_FLOATING_ONLY_OTHERS = "floating_only_others"
        private const val KEY_MOM_EMBEDDING = "mom_embedding_v1"
        private const val KEY_FAMILY_PROFILES = "family_profiles_v1"
        private const val KEY_QUICK_PHRASES = "quick_phrases_v1"
        private const val PHRASE_DELIMITER = "\u001F"
        private const val PROFILE_RECORD_SEP = "\u001E"
        private const val PROFILE_FIELD_SEP = "\u001D"

        val DEFAULT_PHRASES = listOf(
            "我听不见，请给我打字，不要发语音",
            "我现在有空，可以打微信视频",
            "请慢点说，我看一下平板字幕",
            "请再说一遍，刚才没看清"
        )
    }
}
