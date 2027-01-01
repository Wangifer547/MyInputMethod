package com.myinputmethod.ime.ime.view

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.myinputmethod.ime.core.engine.CandidateItem
import com.myinputmethod.ime.core.state.EditorMode
import com.myinputmethod.ime.core.state.ImeSessionState
import com.myinputmethod.ime.core.state.InputLanguage
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes

/**
 * Dual-purpose top bar above the keyboard:
 * - Idle mode: quick toolbar (active scheme badge, built-in voice button, quick skin switch, dismiss keyboard).
 * - Composing mode: Shuangpin/aux composing preview + horizontal scrollable candidate chips
 *   (tap to commit/partial-commit, long-press to demote/remove candidate, optional aux hint badge).
 */
class CandidateBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    interface Listener {
        fun onSelectCandidate(index: Int)
        fun onDeleteCandidate(index: Int)
        fun onToggleCandidateExpand()
        fun onClearComposing()
        fun onVoiceClicked()
        fun onCycleThemeClicked()
        fun onHideKeyboardClicked()
    }

    var listener: Listener? = null

    private var theme: KeyboardTheme = PresetThemes.MOQI_CELADON

    private val composingPreviewView: TextView
    private val bottomRow: LinearLayout
    private val toolbarContainer: LinearLayout
    private val statusLabel: TextView
    private val voiceButton: TextView
    private val themeButton: TextView
    private val hideButton: TextView

    private val candidateScrollView: HorizontalScrollView
    private val candidateContainer: LinearLayout
    private val expandButton: TextView
    private val clearButton: TextView
    private val dividerView: View

    init {
        orientation = VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        composingPreviewView = TextView(context).apply {
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            setPadding(dp(12), dp(3), dp(12), dp(1))
            visibility = GONE
        }
        addView(
            composingPreviewView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )

        bottomRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(42)
            setPadding(dp(8), dp(2), dp(8), dp(2))
        }

        // Idle toolbar
        toolbarContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusLabel = TextView(context).apply {
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(6), dp(4), dp(8), dp(4))
        }
        voiceButton = createToolbarChip("语音") { listener?.onVoiceClicked() }
        themeButton = createToolbarChip("换肤") { listener?.onCycleThemeClicked() }
        hideButton = createToolbarChip("收起") { listener?.onHideKeyboardClicked() }

        toolbarContainer.addView(
            statusLabel,
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        toolbarContainer.addView(voiceButton)
        toolbarContainer.addView(themeButton)
        toolbarContainer.addView(hideButton)

        // Composing candidate strip
        candidateScrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            visibility = GONE
        }
        candidateContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        candidateScrollView.addView(
            candidateContainer,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        )

        expandButton = createToolbarChip("⌄") { listener?.onToggleCandidateExpand() }.apply {
            visibility = GONE
        }
        clearButton = createToolbarChip("✕") { listener?.onClearComposing() }.apply {
            visibility = GONE
        }

        bottomRow.addView(
            toolbarContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
        bottomRow.addView(
            candidateScrollView,
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        bottomRow.addView(expandButton)
        bottomRow.addView(clearButton)

        addView(bottomRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        dividerView = View(context)
        addView(dividerView, LayoutParams(LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1)))
    }

    fun render(
        state: ImeSessionState,
        schemeName: String,
        theme: KeyboardTheme,
        showAuxHints: Boolean,
        isCandidateExpanded: Boolean = false
    ) {
        this.theme = theme
        setBackgroundColor(theme.candidateBarColor)
        dividerView.setBackgroundColor(theme.dividerColor)

        if (state.isComposing) {
            toolbarContainer.visibility = GONE
            candidateScrollView.visibility = VISIBLE
            expandButton.visibility = if (state.candidates.size > 1) VISIBLE else GONE
            expandButton.text = if (isCandidateExpanded) "⌃ 收起" else "⌄ 展开"
            clearButton.visibility = VISIBLE

            composingPreviewView.visibility = VISIBLE
            composingPreviewView.text = state.composingDisplay.ifEmpty { state.composingRaw }
            composingPreviewView.setTextColor(theme.subLabelTextColor)

            styleToolbarChip(expandButton, highlight = isCandidateExpanded)
            styleToolbarChip(clearButton)
            populateCandidates(state.candidates, showAuxHints)
        } else {
            composingPreviewView.visibility = GONE
            candidateScrollView.visibility = GONE
            expandButton.visibility = GONE
            clearButton.visibility = GONE
            toolbarContainer.visibility = VISIBLE

            statusLabel.text = state.statusBanner ?: buildIdleStatusLabel(state, schemeName)
            statusLabel.setTextColor(
                if (state.statusBanner != null) theme.candidateHighlightColor else theme.subLabelTextColor
            )
            styleToolbarChip(voiceButton, highlight = true)
            styleToolbarChip(themeButton)
            styleToolbarChip(hideButton)
        }
    }

    private fun buildIdleStatusLabel(state: ImeSessionState, schemeName: String): String {
        return when (state.editorMode) {
            EditorMode.FORCED_ASCII_PASSWORD -> "密码安全模式 · 英文"
            EditorMode.FORCED_ASCII_URI_EMAIL -> "网址/邮箱模式 · 英文"
            EditorMode.FORCED_NUMERIC -> "数字模式"
            EditorMode.NORMAL -> {
                if (state.effectiveLanguage == InputLanguage.CHINESE) {
                    schemeName
                } else {
                    "English · 英文直出"
                }
            }
        }
    }

    private fun populateCandidates(candidates: List<CandidateItem>, showAuxHints: Boolean) {
        candidateContainer.removeAllViews()
        candidates.forEachIndexed { index, item ->
            val label = SpannableStringBuilder(item.text)
            if (showAuxHints && !item.auxHint.isNullOrEmpty() && item.text.length == 1) {
                val start = label.length
                label.append(" ")
                label.append(item.auxHint)
                label.setSpan(
                    RelativeSizeSpan(0.62f),
                    start,
                    label.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                label.setSpan(
                    ForegroundColorSpan(theme.subLabelTextColor),
                    start,
                    label.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }

            val chip = TextView(context).apply {
                text = label
                textSize = 16.5f
                typeface = if (index == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (index == 0) theme.candidateHighlightColor else theme.candidateTextColor)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener { listener?.onSelectCandidate(index) }
                setOnLongClickListener {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    listener?.onDeleteCandidate(index)
                    true
                }
            }
            candidateContainer.addView(chip)
        }
        candidateScrollView.scrollTo(0, 0)
    }

    private fun createToolbarChip(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 12.5f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(5), dp(10), dp(5))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun styleToolbarChip(view: TextView, highlight: Boolean = false) {
        val bg = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(if (highlight) theme.accentKeyColor else theme.functionKeyColor)
        }
        view.background = bg
        view.setTextColor(if (highlight) theme.accentTextColor else theme.primaryTextColor)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
