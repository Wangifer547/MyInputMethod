package com.myinputmethod.ime.core.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface VoiceState {
    data object Idle : VoiceState
    data class Listening(val partialText: String = "", val amplitude: Float = 0f) : VoiceState
    data object Processing : VoiceState
    data class Result(val text: String) : VoiceState
    data class Notice(val message: String) : VoiceState
}

/**
 * Unified bilingual (ZH + EN code-switching) voice input contract.
 * Phase 3 will provide SherpaOnnxSenseVoiceRecognizer (offline) + CloudAsrRecognizer (optional API).
 */
interface VoiceRecognizer {
    val state: StateFlow<VoiceState>
    fun startListening()
    fun stopListening()
    fun cancel()
}

class StubVoiceRecognizer : VoiceRecognizer {
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    override fun startListening() {
        _state.value = VoiceState.Notice("语音入口已就位 · Phase 3 将接入离线 SenseVoice 中英识别")
    }

    override fun stopListening() {
        _state.value = VoiceState.Idle
    }

    override fun cancel() {
        _state.value = VoiceState.Idle
    }
}
