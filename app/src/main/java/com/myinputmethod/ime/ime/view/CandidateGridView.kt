package com.myinputmethod.ime.ime.view

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.myinputmethod.ime.core.engine.CandidateItem
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes

/**
 * Expandable multi-column candidate grid drawer that overlays the keyboard body
 * at the exact same height when the user taps the dropdown arrow in [CandidateBarView].
 */
class CandidateGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ScrollView(context, attrs) {

    interface Listener {
        fun onSelectCandidate(index: Int)
        fun onDeleteCandidate(index: Int)
    }

    var listener: Listener? = null

    private val rowsContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), dp(8), dp(8), dp(8))
    }

    init {
        isVerticalScrollBarEnabled = true
        overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        addView(
            rowsContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
    }

    fun render(
        candidates: List<CandidateItem>,
        theme: KeyboardTheme,
        heightScale: Float,
        showAuxHints: Boolean
    ) {
        val targetHeight = dpF(theme.baseKeyboardHeightDp * heightScale).toInt()
        if (layoutParams != null && layoutParams.height != targetHeight) {
            layoutParams = layoutParams.apply { height = targetHeight }
        }
        setBackgroundColor(theme.backgroundColor)
        rowsContainer.removeAllViews()

        val columns = 4
        val gap = dp(6)
        val cornerRadius = dpF(theme.keyCornerRadiusDp)

        var idx = 0
        while (idx < candidates.size) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for (col in 0 until columns) {
                val candIdx = idx + col
                if (candIdx < candidates.size) {
                    val item = candidates[candIdx]
                    val label = SpannableStringBuilder(item.text)
                    if (showAuxHints && !item.auxHint.isNullOrEmpty() && item.text.length == 1) {
                        val start = label.length
                        label.append(" ")
                        label.append(item.auxHint)
                        label.setSpan(RelativeSizeSpan(0.62f), start, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        label.setSpan(ForegroundColorSpan(theme.subLabelTextColor), start, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }

                    val bg = GradientDrawable().apply {
                        this.cornerRadius = cornerRadius
                        setColor(if (candIdx == 0) theme.functionKeyColor else theme.keyNormalColor)
                    }
                    val cell = TextView(context).apply {
                        text = label
                        textSize = 16f
                        maxLines = 1
                        gravity = Gravity.CENTER
                        typeface = if (candIdx == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                        setTextColor(if (candIdx == 0) theme.candidateHighlightColor else theme.candidateTextColor)
                        background = bg
                        setPadding(dp(6), dp(11), dp(6), dp(11))
                        setOnClickListener { listener?.onSelectCandidate(candIdx) }
                        setOnLongClickListener {
                            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            listener?.onDeleteCandidate(candIdx)
                            true
                        }
                    }
                    val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (col < columns - 1) marginEnd = gap
                    }
                    row.addView(cell, lp)
                } else {
                    row.addView(
                        android.view.View(context),
                        LinearLayout.LayoutParams(0, 1, 1f).apply {
                            if (col < columns - 1) marginEnd = gap
                        }
                    )
                }
            }
            val rowLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = gap
            }
            rowsContainer.addView(row, rowLp)
            idx += columns
        }
        scrollTo(0, 0)
    }

    private fun dp(value: Int): Int = dpF(value.toFloat()).toInt()

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}
