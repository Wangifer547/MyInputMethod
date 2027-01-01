package com.myinputmethod.ime.core.state

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class ImeStateMachineTest {

    @Test
    fun passwordFieldForcesEnglishWithoutCorruptingUserChinesePreference() {
        val sm = ImeStateMachine()
        assertEquals(InputLanguage.CHINESE, sm.state.effectiveLanguage)

        // Focus moves into password field -> automatically uses English
        sm.onStartEditor(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            imeOptions = EditorInfo.IME_ACTION_DONE
        )
        assertEquals(EditorMode.FORCED_ASCII_PASSWORD, sm.state.editorMode)
        assertEquals(InputLanguage.ENGLISH, sm.state.effectiveLanguage)
        assertEquals(EnterAction.DONE, sm.state.enterAction)

        // Focus returns to normal chat box -> restores Chinese cleanly!
        sm.onStartEditor(
            inputType = InputType.TYPE_CLASS_TEXT,
            imeOptions = EditorInfo.IME_ACTION_SEND
        )
        assertEquals(EditorMode.NORMAL, sm.state.editorMode)
        assertEquals(InputLanguage.CHINESE, sm.state.effectiveLanguage)
        assertEquals(EnterAction.SEND, sm.state.enterAction)
    }

    @Test
    fun manualLanguageToggleAndOneShotShiftBehaveDeterministically() {
        val sm = ImeStateMachine()
        sm.toggleLanguage()
        assertEquals(InputLanguage.ENGLISH, sm.state.effectiveLanguage)

        sm.tapShift()
        assertEquals(ShiftState.ONCE, sm.state.shiftState)
        sm.consumeOneShotShift()
        assertEquals(ShiftState.OFF, sm.state.shiftState)

        sm.tapShift()
        sm.tapShift()
        assertEquals(ShiftState.LOCKED, sm.state.shiftState)
        sm.consumeOneShotShift()
        assertEquals(ShiftState.LOCKED, sm.state.shiftState)
    }

    @Test
    fun togglingLanguageInsideSymbolKeyboardStaysInSymbolMode() {
        val sm = ImeStateMachine()
        sm.switchKeyboardMode(KeyboardMode.SYMBOL)
        assertEquals(KeyboardMode.SYMBOL, sm.state.keyboardMode)
        assertEquals(InputLanguage.CHINESE, sm.state.effectiveLanguage)

        // Toggle Chinese symbols -> English symbols (must NOT kick back to QWERTY!)
        sm.toggleLanguage()
        assertEquals(KeyboardMode.SYMBOL, sm.state.keyboardMode)
        assertEquals(InputLanguage.ENGLISH, sm.state.effectiveLanguage)

        // Toggle English symbols -> Chinese symbols (must stay in SYMBOL!)
        sm.toggleLanguage()
        assertEquals(KeyboardMode.SYMBOL, sm.state.keyboardMode)
        assertEquals(InputLanguage.CHINESE, sm.state.effectiveLanguage)
    }
}
