package com.tingjian.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

data class SpeakerIdentity(
    val id: String,
    val displayName: String,
    val isSelf: Boolean,
    val colorIndex: Int
) {
    companion object {
        const val ID_SELF = "self"
        const val ID_OTHER_DEFAULT = "speaker_1"

        val SELF = SpeakerIdentity(
            id = ID_SELF,
            displayName = "我自己",
            isSelf = true,
            colorIndex = 0
        )

        val OTHER_DEFAULT = SpeakerIdentity(
            id = ID_OTHER_DEFAULT,
            displayName = "对方 1",
            isSelf = false,
            colorIndex = 1
        )
    }
}

data class ChatMessage(
    val id: Long,
    val text: String,
    val speakerId: String,
    val speakerName: String,
    val isSelf: Boolean,
    val colorIndex: Int,
    val timestampMs: Long = System.currentTimeMillis(),
    val sourceTag: String = "",
    val embedding: FloatArray? = null
)

data class LivePartialUtterance(
    val text: String,
    val speaker: SpeakerIdentity,
    val amplitude: Float = 0f
)

class ConversationStore {
    private val nextId = AtomicLong(1L)

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _partial = MutableStateFlow<LivePartialUtterance?>(null)
    val partial: StateFlow<LivePartialUtterance?> = _partial.asStateFlow()

    fun updatePartial(text: String, speaker: SpeakerIdentity, amplitude: Float) {
        if (text.isBlank()) {
            _partial.value = null
        } else {
            _partial.value = LivePartialUtterance(text = text, speaker = speaker, amplitude = amplitude)
        }
    }

    fun clearPartial() {
        _partial.value = null
    }

    fun addMessage(
        text: String,
        speaker: SpeakerIdentity,
        sourceTag: String = "",
        embedding: FloatArray? = null
    ): ChatMessage? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val msg = ChatMessage(
            id = nextId.getAndIncrement(),
            text = clean,
            speakerId = speaker.id,
            speakerName = speaker.displayName,
            isSelf = speaker.isSelf,
            colorIndex = speaker.colorIndex,
            timestampMs = System.currentTimeMillis(),
            sourceTag = sourceTag,
            embedding = embedding
        )
        _messages.update { current ->
            // Keep up to 500 recent utterances to prevent unbounded RAM growth in long sessions
            val updated = current + msg
            if (updated.size > 500) updated.drop(updated.size - 500) else updated
        }
        _partial.value = null
        return msg
    }

    fun relabelSpeakerMessages(
        fromSpeakerId: String,
        newSpeaker: SpeakerIdentity
    ) {
        _messages.update { list ->
            list.map { msg ->
                if (msg.speakerId == fromSpeakerId) {
                    msg.copy(
                        speakerId = newSpeaker.id,
                        speakerName = newSpeaker.displayName,
                        isSelf = newSpeaker.isSelf,
                        colorIndex = newSpeaker.colorIndex
                    )
                } else {
                    msg
                }
            }
        }
    }

    fun relabelSingleMessage(messageId: Long, newSpeaker: SpeakerIdentity) {
        _messages.update { list ->
            list.map { msg ->
                if (msg.id == messageId) {
                    msg.copy(
                        speakerId = newSpeaker.id,
                        speakerName = newSpeaker.displayName,
                        isSelf = newSpeaker.isSelf,
                        colorIndex = newSpeaker.colorIndex
                    )
                } else {
                    msg
                }
            }
        }
    }

    fun renameSpeaker(speakerId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        _messages.update { list ->
            list.map { msg ->
                if (msg.speakerId == speakerId) msg.copy(speakerName = trimmed) else msg
            }
        }
    }

    fun clearAll() {
        _messages.value = emptyList()
        _partial.value = null
    }
}
