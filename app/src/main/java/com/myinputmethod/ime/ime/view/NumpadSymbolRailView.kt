package com.myinputmethod.ime.ime.view

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes

/**
 * Vertically scrollable left-side customizable symbol rail shown alongside the Number keyboard.
 * Default symbols include + - * / = : % @ # , _ ~ ( ) ¥ $ and can be freely customized in Settings.
 */
class NumpadSymbolRailView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ScrollView(context, attrs) {

    var onSymbolClick: ((String) -> Unit)? = null

    private val columnContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private var currentSymbols: List<String> = emptyList()
    private var currentTheme: KeyboardTheme = PresetThemes.MOQI_CELADON
    private var currentHeightScale: Float = 1.0f
    private var hapticEnabled: Boolean = true

    init {
        isVerticalScrollBarEnabled = true
        overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        isFillViewport = false
        addView(
            columnContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
    }

    fun updateState(
        symbols: List<String>,
        theme: KeyboardTheme,
        heightScale: Float,
        hapticEnabled: Boolean
    ) {
        val needsRebuild = symbols != currentSymbols ||
            theme != currentTheme ||
            kotlin.math.abs(heightScale - currentHeightScale) > 0.001f

        this.currentSymbols = symbols
        this.currentTheme = theme
        this.currentHeightScale = heightScale
        this.hapticEnabled = hapticEnabled

        val totalHeightPx = dpToPx(theme.baseKeyboardHeightDp * heightScale).toInt()
        if (layoutParams != null && layoutParams.height != totalHeightPx) {
            layoutParams = layoutParams.apply { height = totalHeightPx }
        }
        setBackgroundColor(theme.backgroundColor)

        if (needsRebuild) {
            rebuildItems(totalHeightPx)
        }
    }

    private fun rebuildItems(totalHeightPx: Int) {
        columnContainer.removeAllViews()
        val topBottomPad = dpToPx(6f).toInt()
        val sidePad = dpToPx(4f).toInt()
        val vGap = dpToPx(currentTheme.keyVerticalGapDp).toInt()
        // Match the exact row height of the 4-row numpad on the right!
        val usableHeight = (totalHeightPx - topBottomPad * 2).coerceAtLeast(dpToPx(120f).toInt())
        val itemHeight = ((usableHeight - vGap * 3) / 4).coerceAtLeast(dpToPx(36f).toInt())
        val cornerRadius = dpToPx(currentTheme.keyCornerRadiusDp)

        columnContainer.setPadding(sidePad, topBottomPad, 0, topBottomPad)

        currentSymbols.forEachIndexed { idx, symbol ->
            val normalBg = GradientDrawable().apply {
                this.cornerRadius = cornerRadius
                setColor(currentTheme.functionKeyColor)
            }
            val pressedBg = GradientDrawable().apply {
                this.cornerRadius = cornerRadius
                setColor(currentTheme.keyPressedColor)
            }
            val selector = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), pressedBg)
                addState(intArrayOf(), normalBg)
            }

            val tv = TextView(context).apply {
                text = symbol
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(currentTheme.primaryTextColor)
                background = selector
                isClickable = true
                isFocusable = false
                setOnClickListener {
                    if (hapticEnabled) {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    onSymbolClick?.invoke(symbol)
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                itemHeight
            ).apply {
                if (idx < currentSymbols.lastIndex) {
                    bottomMargin = vGap
                }
            }
            columnContainer.addView(tv, lp)
        }
    }

    private fun dpToPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)
}
