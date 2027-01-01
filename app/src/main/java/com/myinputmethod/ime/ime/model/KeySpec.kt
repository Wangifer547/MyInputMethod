package com.myinputmethod.ime.ime.model

import com.myinputmethod.ime.core.state.KeyboardMode

sealed interface KeyAction {
    data class Letter(val lowerChar: Char) : KeyAction
    data class Symbol(val text: String) : KeyAction
    data object Backspace : KeyAction
    data object Space : KeyAction
    data object Enter : KeyAction
    data object Shift : KeyAction
    /** Inserts an explicit `'` syllable delimiter while composing Chinese. */
    data object SplitSyllable : KeyAction
    data object ToggleLanguage : KeyAction
    data class SwitchMode(val mode: KeyboardMode) : KeyAction
}

enum class KeyStyle {
    NORMAL,
    FUNCTION,
    ACCENT
}

data class KeySpec(
    val label: String,
    val subLabel: String? = null,
    /** Optional symbol/digit emitted when swiping UP on this key (also shown on the key cap). */
    val swipeUpText: String? = null,
    /**
     * Optional dual-size inline label where [Pair.first] is rendered larger & bold (active language)
     * and [Pair.second] is rendered smaller & muted (inactive language), e.g. "中" to "/英".
     */
    val emphasizedPair: Pair<String, String>? = null,
    val weight: Float = 1f,
    val style: KeyStyle = KeyStyle.NORMAL,
    val action: KeyAction
)

data class KeyboardRow(
    val keys: List<KeySpec>,
    val horizontalPaddingWeight: Float = 0f
)
