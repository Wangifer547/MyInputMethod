package com.myinputmethod.ime.core.engine

/**
 * Rich candidate item supporting partial selection, auxiliary code hints, and user-word management.
 */
data class CandidateItem(
    val text: String,
    /** How many characters of the remaining raw composing buffer this candidate consumes. */
    val consumedChars: Int,
    /** Space-separated canonical pinyin of this candidate (for user frequency learning / deletion). */
    val pinyinKey: String = "",
    /** Optional short shape-aux hint (e.g. "pk" for 形) shown on single-character candidates. */
    val auxHint: String? = null,
    val isUserWord: Boolean = false
)

/**
 * Output of processing a single keystroke or candidate selection in the input engine.
 */
data class EngineResult(
    val composingRaw: String = "",
    val composingDisplay: String = "",
    val candidates: List<CandidateItem> = emptyList(),
    val committedText: String? = null
)

/**
 * Core Chinese input engine contract.
 */
interface InputEngine {
    val activeScheme: ShuangpinScheme

    fun setScheme(scheme: ShuangpinScheme)

    fun onKey(ch: Char): EngineResult

    fun onBackspace(): EngineResult

    /** Moves the cursor within the active composing buffer, clamped strictly to [0, length] without wrapping. */
    fun onMoveCursor(delta: Int): EngineResult

    fun onSpace(): EngineResult

    fun onEnter(): EngineResult

    fun onSelectCandidate(index: Int): EngineResult

    fun onDeleteCandidate(index: Int): EngineResult

    fun reset(): EngineResult
}
