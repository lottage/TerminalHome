package com.example.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class AiVoiceEngine(context: Context) {

    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady: Boolean = false

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    private var activeLines: List<PodcastLine> = emptyList()
    private var activeMsgId: String? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val id = utteranceId ?: return
                        if (id.startsWith("pod_")) {
                            val idx = id.removePrefix("pod_").toIntOrNull() ?: return
                            val line = activeLines.getOrNull(idx)
                            _playbackState.value = VoicePlaybackState(
                                isPlaying = true,
                                activeMessageId = activeMsgId,
                                currentSpeaker = line?.speaker ?: "Host",
                                currentLineIndex = idx,
                                totalLines = activeLines.size
                            )
                        } else {
                            _playbackState.value = VoicePlaybackState(
                                isPlaying = true,
                                activeMessageId = activeMsgId,
                                currentSpeaker = "Gemini Voice",
                                currentLineIndex = 0,
                                totalLines = 1
                            )
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        val id = utteranceId ?: return
                        if (id.startsWith("pod_")) {
                            val idx = id.removePrefix("pod_").toIntOrNull() ?: return
                            if (idx >= activeLines.lastIndex) {
                                _playbackState.value = VoicePlaybackState()
                            }
                        } else {
                            _playbackState.value = VoicePlaybackState()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _playbackState.value = VoicePlaybackState()
                    }
                })
                isReady = true
            }
        }
    }

    fun speakText(messageId: String, text: String, speechRate: Float = 1.05f) {
        val engine = tts ?: return
        if (!isReady) return
        val cleaned = sanitizeForSpeech(text)
        if (cleaned.isBlank()) return
        stop()
        activeMsgId = messageId
        activeLines = emptyList()
        engine.setPitch(1.0f)
        engine.setSpeechRate(speechRate.coerceIn(0.7f, 1.6f))
        engine.speak(cleaned.take(3800), TextToSpeech.QUEUE_FLUSH, Bundle(), "msg_$messageId")
    }

    fun speakPodcast(messageId: String, lines: List<PodcastLine>, baseRate: Float = 1.05f) {
        val engine = tts ?: return
        if (!isReady || lines.isEmpty()) return
        stop()
        activeMsgId = messageId
        activeLines = lines
        val safeRate = baseRate.coerceIn(0.75f, 1.5f)
        lines.forEachIndexed { idx, line ->
            val spoken = sanitizeForSpeech(line.text)
            if (spoken.isNotBlank()) {
                val isHostA = line.speaker.contains("Alex", ignoreCase = true) || idx % 2 == 0
                engine.setPitch(if (isHostA) 1.06f else 0.88f)
                engine.setSpeechRate(if (isHostA) safeRate else (safeRate * 0.96f))
                val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                engine.speak(spoken.take(1600), mode, Bundle(), "pod_$idx")
            }
        }
    }

    fun stop() {
        tts?.stop()
        activeLines = emptyList()
        activeMsgId = null
        _playbackState.value = VoicePlaybackState()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }

    private fun sanitizeForSpeech(raw: String): String {
        return raw
            .replace(Regex("```[\\s\\S]*?```"), " code block omitted. ")
            .replace(Regex("[#*_`>]"), " ")
            .replace(Regex("\\[Source\\s*\\d+]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
