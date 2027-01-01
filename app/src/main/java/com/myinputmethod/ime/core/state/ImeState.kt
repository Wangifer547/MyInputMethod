package com.myinputmethod.ime.core.state

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.myinputmethod.ime.core.engine.CandidateItem

enum class InputLanguage {
    CHINESE,
    ENGLISH
}

enum class KeyboardMode {
    QWERTY,
    NUMBER,
    SYMBOL
}

enum class ShiftState {
    OFF,
    ONCE,
    LOCKED
}

enum class EditorMode {
    NORMAL,
    FORCED_ASCII_PASSWORD,
    FORCED_ASCII_URI_EMAIL,
    FORCED_NUMERIC
}

enum class EnterAction {
    NEWLINE,
    DONE,
    GO,
    SEARCH,
    SEND,
    NEXT
}

/**
 * Single Source of Truth for the active IME session.
 *
 * Key stability design (prevents "UI says Chinese, output is English"):
 * - [userPreferredLanguage] only changes when the user explicitly taps the language switch key.
 * - [editorMode] is derived strictly from Android's [EditorInfo.inputType] on every [onStartInput].
 * - [effectiveLanguage] automatically yields ENGLISH inside password/URL/email fields, and
 *   cleanly restores [userPreferredLanguage] as soon as focus returns to a normal text box.
 */
data class ImeSessionState(
    val userPreferredLanguage: InputLanguage = InputLanguage.CHINESE,
    val editorMode: EditorMode = EditorMode.NORMAL,
    val keyboardMode: KeyboardMode = KeyboardMode.QWERTY,
    val shiftState: ShiftState = ShiftState.OFF,
    val enterAction: EnterAction = EnterAction.NEWLINE,
    val composingRaw: String = "",
    val composingDisplay: String = "",
    val candidates: List<CandidateItem> = emptyList(),
    val statusBanner: String? = null
) {
    val effectiveLanguage: InputLanguage
        get() = when (editorMode) {
            EditorMode.NORMAL -> userPreferredLanguage
            EditorMode.FORCED_ASCII_PASSWORD,
            EditorMode.FORCED_ASCII_URI_EMAIL,
            EditorMode.FORCED_NUMERIC -> InputLanguage.ENGLISH
        }

    val isComposing: Boolean
        get() = composingRaw.isNotEmpty()

    val isShiftActive: Boolean
        get() = shiftState != ShiftState.OFF
}

object EditorInfoResolver {
    fun resolveEditorMode(inputType: Int): EditorMode {
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        return when (inputClass) {
            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_PHONE,
            InputType.TYPE_CLASS_DATETIME -> EditorMode.FORCED_NUMERIC

            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> EditorMode.FORCED_ASCII_PASSWORD

                InputType.TYPE_TEXT_VARIATION_URI,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> EditorMode.FORCED_ASCII_URI_EMAIL

                else -> EditorMode.NORMAL
            }

            else -> EditorMode.NORMAL
        }
    }

    fun resolveEnterAction(imeOptions: Int): EnterAction {
        if ((imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
            return EnterAction.NEWLINE
        }
        return when (imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> EnterAction.GO
            EditorInfo.IME_ACTION_SEARCH -> EnterAction.SEARCH
            EditorInfo.IME_ACTION_SEND -> EnterAction.SEND
            EditorInfo.IME_ACTION_NEXT -> EnterAction.NEXT
            EditorInfo.IME_ACTION_DONE -> EnterAction.DONE
            else -> EnterAction.NEWLINE
        }
    }
}

class ImeStateMachine(
    initialState: ImeSessionState = ImeSessionState()
) {
    var state: ImeSessionState = initialState
        private set

    fun onStartEditor(inputType: Int, imeOptions: Int): ImeSessionState {
        val editorMode = EditorInfoResolver.resolveEditorMode(inputType)
        val enterAction = EditorInfoResolver.resolveEnterAction(imeOptions)
        val nextKeyboardMode = when (editorMode) {
            EditorMode.FORCED_NUMERIC -> KeyboardMode.NUMBER
            else -> KeyboardMode.QWERTY
        }
        state = state.copy(
            editorMode = editorMode,
            keyboardMode = nextKeyboardMode,
            shiftState = ShiftState.OFF,
            enterAction = enterAction,
            composingRaw = "",
            composingDisplay = "",
            candidates = emptyList(),
            statusBanner = null
        )
        return state
    }

    fun toggleLanguage(): ImeSessionState {
        val nextLang = if (state.userPreferredLanguage == InputLanguage.CHINESE) {
            InputLanguage.ENGLISH
        } else {
            InputLanguage.CHINESE
        }
        // Preserve current keyboardMode (e.g. stay on SYMBOL when switching between CN/EN symbols!)
        val preservedMode = if (state.keyboardMode == KeyboardMode.NUMBER) {
            KeyboardMode.QWERTY
        } else {
            state.keyboardMode
        }
        state = state.copy(
            userPreferredLanguage = nextLang,
            keyboardMode = preservedMode,
            shiftState = ShiftState.OFF,
            composingRaw = "",
            composingDisplay = "",
            candidates = emptyList()
        )
        return state
    }

    fun switchKeyboardMode(mode: KeyboardMode): ImeSessionState {
        state = state.copy(
            keyboardMode = mode,
            shiftState = ShiftState.OFF,
            composingRaw = "",
            composingDisplay = "",
            candidates = emptyList()
        )
        return state
    }

    fun tapShift(): ImeSessionState {
        val nextShift = when (state.shiftState) {
            ShiftState.OFF -> ShiftState.ONCE
            ShiftState.ONCE -> ShiftState.LOCKED
            ShiftState.LOCKED -> ShiftState.OFF
        }
        state = state.copy(shiftState = nextShift)
        return state
    }

    fun consumeOneShotShift(): ImeSessionState {
        if (state.shiftState == ShiftState.ONCE) {
            state = state.copy(shiftState = ShiftState.OFF)
        }
        return state
    }

    fun updateComposing(raw: String, display: String, candidates: List<CandidateItem>): ImeSessionState {
        state = state.copy(
            composingRaw = raw,
            composingDisplay = display,
            candidates = candidates
        )
        return state
    }

    fun clearComposing(): ImeSessionState {
        state = state.copy(
            composingRaw = "",
            composingDisplay = "",
            candidates = emptyList()
        )
        return state
    }

    fun showStatusBanner(message: String?): ImeSessionState {
        state = state.copy(statusBanner = message)
        return state
    }
}
