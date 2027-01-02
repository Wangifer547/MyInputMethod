package com.myinputmethod.ime.ime.model

import com.myinputmethod.ime.core.engine.ShuangpinScheme
import com.myinputmethod.ime.core.state.EnterAction
import com.myinputmethod.ime.core.state.ImeSessionState
import com.myinputmethod.ime.core.state.InputLanguage
import com.myinputmethod.ime.core.state.KeyboardMode
import com.myinputmethod.ime.core.state.ShiftState

object KeyboardLayouts {

    private val row1Letters = listOf('q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p')
    private val row2Letters = listOf('a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l')
    private val row3Letters = listOf('z', 'x', 'c', 'v', 'b', 'n', 'm')

    private val swipeUpCnMap = mapOf(
        'q' to "1", 'w' to "2", 'e' to "3", 'r' to "4", 't' to "5",
        'y' to "6", 'u' to "7", 'i' to "8", 'o' to "9", 'p' to "0",
        'a' to "@", 's' to "#", 'd' to "¥", 'f' to "%", 'g' to "&",
        'h' to "-", 'j' to "+", 'k' to "（", 'l' to "）",
        'z' to "！", 'x' to "“”", 'c' to "‘’", 'v' to "：", 'b' to "；", 'n' to "/", 'm' to "？"
    )

    private val swipeUpEnMap = mapOf(
        'q' to "1", 'w' to "2", 'e' to "3", 'r' to "4", 't' to "5",
        'y' to "6", 'u' to "7", 'i' to "8", 'o' to "9", 'p' to "0",
        'a' to "@", 's' to "#", 'd' to "$", 'f' to "%", 'g' to "&",
        'h' to "-", 'j' to "+", 'k' to "(", 'l' to ")",
        'z' to "!", 'x' to "\"", 'c' to "'", 'v' to ":", 'b' to ";", 'n' to "/", 'm' to "?"
    )

    fun buildRows(
        state: ImeSessionState,
        scheme: ShuangpinScheme,
        showShuangpinHints: Boolean,
        enableSwipeUpSymbols: Boolean = true
    ): List<KeyboardRow> {
        return when (state.keyboardMode) {
            KeyboardMode.QWERTY -> buildQwertyRows(state, scheme, showShuangpinHints, enableSwipeUpSymbols)
            KeyboardMode.NUMBER -> buildNumberRows(state)
            KeyboardMode.SYMBOL -> buildSymbolRows(state)
        }
    }

    private fun buildQwertyRows(
        state: ImeSessionState,
        scheme: ShuangpinScheme,
        showShuangpinHints: Boolean,
        enableSwipeUpSymbols: Boolean
    ): List<KeyboardRow> {
        val isChinese = state.effectiveLanguage == InputLanguage.CHINESE
        val uppercase = !isChinese && state.isShiftActive
        val showHints = isChinese && showShuangpinHints
        val swipeMap = if (isChinese) swipeUpCnMap else swipeUpEnMap

        fun letterKey(ch: Char): KeySpec {
            val label = if (uppercase) ch.uppercaseChar().toString() else ch.toString()
            val hint = if (showHints) scheme.keyHints[ch.toString()] else null
            val swipeUp = if (enableSwipeUpSymbols) swipeMap[ch] else null
            return KeySpec(
                label = label,
                subLabel = hint,
                swipeUpText = swipeUp,
                weight = 1f,
                style = KeyStyle.NORMAL,
                action = KeyAction.Letter(ch)
            )
        }

        // When actively composing Chinese, repurpose the unused Shift key into a quick 分词 (') key!
        val leftRow3Key = if (isChinese && state.isComposing) {
            KeySpec(
                label = "分词 '",
                weight = 1.45f,
                style = KeyStyle.ACCENT,
                action = KeyAction.SplitSyllable
            )
        } else {
            val shiftLabel = when (state.shiftState) {
                ShiftState.OFF -> "⇧"
                ShiftState.ONCE -> "⬆"
                ShiftState.LOCKED -> "⇪"
            }
            val shiftStyle = if (state.shiftState == ShiftState.OFF) KeyStyle.FUNCTION else KeyStyle.ACCENT
            KeySpec(
                label = shiftLabel,
                weight = 1.45f,
                style = shiftStyle,
                action = KeyAction.Shift
            )
        }

        val langPair = if (isChinese) "中" to "/英" else "En" to "/中"
        val commaSymbol = if (isChinese) "，" else ","
        val periodSymbol = if (isChinese) "。" else "."
        val spaceLabel = if (isChinese) scheme.shortName else "English"

        return listOf(
            KeyboardRow(keys = row1Letters.map(::letterKey)),
            KeyboardRow(keys = row2Letters.map(::letterKey), horizontalPaddingWeight = 0.5f),
            KeyboardRow(
                keys = buildList {
                    add(leftRow3Key)
                    addAll(row3Letters.map(::letterKey))
                    add(
                        KeySpec(
                            label = "⌫",
                            weight = 1.45f,
                            style = KeyStyle.FUNCTION,
                            action = KeyAction.Backspace
                        )
                    )
                }
            ),
            KeyboardRow(
                keys = listOf(
                    KeySpec(
                        label = "符",
                        weight = 1.05f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.SwitchMode(KeyboardMode.SYMBOL)
                    ),
                    KeySpec(
                        label = "123",
                        weight = 1.15f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.SwitchMode(KeyboardMode.NUMBER)
                    ),
                    KeySpec(
                        label = if (isChinese) "中/英" else "En/中",
                        emphasizedPair = langPair,
                        weight = 1.25f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.ToggleLanguage
                    ),
                    KeySpec(
                        label = spaceLabel,
                        weight = 3.15f,
                        style = KeyStyle.NORMAL,
                        action = KeyAction.Space
                    ),
                    KeySpec(
                        label = commaSymbol,
                        weight = 0.8f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.Symbol(commaSymbol)
                    ),
                    KeySpec(
                        label = periodSymbol,
                        weight = 0.8f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.Symbol(periodSymbol)
                    ),
                    KeySpec(
                        label = enterLabel(state.enterAction),
                        weight = 1.8f,
                        style = KeyStyle.ACCENT,
                        action = KeyAction.Enter
                    )
                )
            )
        )
    }

    /**
     * Right-side 3x4 numpad grid paired with [NumpadSymbolRailView] on the left
     * (scrollable customizable symbols: + - * / = : % @ # ...).
     */
    private fun buildNumberRows(state: ImeSessionState): List<KeyboardRow> {
        fun sym(text: String, weight: Float = 1f, style: KeyStyle = KeyStyle.NORMAL) = KeySpec(
            label = text,
            weight = weight,
            style = style,
            action = KeyAction.Symbol(text)
        )

        return listOf(
            KeyboardRow(
                keys = listOf(
                    sym("1", 1.8f),
                    sym("2", 1.8f),
                    sym("3", 1.8f),
                    KeySpec("⌫", weight = 1.5f, style = KeyStyle.FUNCTION, action = KeyAction.Backspace)
                )
            ),
            KeyboardRow(
                keys = listOf(
                    sym("4", 1.8f),
                    sym("5", 1.8f),
                    sym("6", 1.8f),
                    sym(".", 1.5f, KeyStyle.FUNCTION)
                )
            ),
            KeyboardRow(
                keys = listOf(
                    sym("7", 1.8f),
                    sym("8", 1.8f),
                    sym("9", 1.8f),
                    KeySpec(
                        label = "符号",
                        weight = 1.5f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.SwitchMode(KeyboardMode.SYMBOL)
                    )
                )
            ),
            KeyboardRow(
                keys = listOf(
                    KeySpec(
                        label = "返回",
                        weight = 1.8f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.SwitchMode(KeyboardMode.QWERTY)
                    ),
                    sym("0", 1.8f),
                    KeySpec("空格", weight = 1.8f, style = KeyStyle.FUNCTION, action = KeyAction.Space),
                    KeySpec(
                        label = enterLabel(state.enterAction),
                        weight = 1.5f,
                        style = KeyStyle.ACCENT,
                        action = KeyAction.Enter
                    )
                )
            )
        )
    }

    private fun buildSymbolRows(state: ImeSessionState): List<KeyboardRow> {
        val isChinese = state.effectiveLanguage == InputLanguage.CHINESE
        val row1 = if (isChinese) {
            listOf("，", "。", "？", "！", "：", "；", "、", "“", "”", "…")
        } else {
            listOf(",", ".", "?", "!", ":", ";", "'", "\"", "(", ")")
        }
        val row2 = if (isChinese) {
            listOf("（", "）", "【", "】", "《", "》", "—", "～", "@", "#")
        } else {
            listOf("[", "]", "{", "}", "<", ">", "-", "_", "@", "#")
        }
        val row3 = listOf("/", "\\", "|", "&", "%", "$", "=")

        fun sym(text: String) = KeySpec(
            label = text,
            weight = 1f,
            style = KeyStyle.NORMAL,
            action = KeyAction.Symbol(text)
        )

        return listOf(
            KeyboardRow(keys = row1.map(::sym)),
            KeyboardRow(keys = row2.map(::sym)),
            KeyboardRow(
                keys = buildList {
                    add(
                        KeySpec(
                            label = "123",
                            weight = 1.45f,
                            style = KeyStyle.FUNCTION,
                            action = KeyAction.SwitchMode(KeyboardMode.NUMBER)
                        )
                    )
                    addAll(row3.map(::sym))
                    add(
                        KeySpec(
                            label = "⌫",
                            weight = 1.45f,
                            style = KeyStyle.FUNCTION,
                            action = KeyAction.Backspace
                        )
                    )
                }
            ),
            KeyboardRow(
                keys = listOf(
                    KeySpec(
                        label = "返回",
                        weight = 1.6f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.SwitchMode(KeyboardMode.QWERTY)
                    ),
                    KeySpec(
                        label = if (isChinese) "中文符号" else "EN Sym",
                        emphasizedPair = if (isChinese) "中符" to "/En" else "En符" to "/中",
                        weight = 1.8f,
                        style = KeyStyle.FUNCTION,
                        action = KeyAction.ToggleLanguage
                    ),
                    KeySpec(
                        label = "空格",
                        weight = 3.6f,
                        style = KeyStyle.NORMAL,
                        action = KeyAction.Space
                    ),
                    KeySpec(
                        label = enterLabel(state.enterAction),
                        weight = 2.0f,
                        style = KeyStyle.ACCENT,
                        action = KeyAction.Enter
                    )
                )
            )
        )
    }

    private fun enterLabel(action: EnterAction): String = when (action) {
        EnterAction.NEWLINE -> "换行"
        EnterAction.DONE -> "完成"
        EnterAction.GO -> "前往"
        EnterAction.SEARCH -> "搜索"
        EnterAction.SEND -> "发送"
        EnterAction.NEXT -> "下一项"
    }
}
