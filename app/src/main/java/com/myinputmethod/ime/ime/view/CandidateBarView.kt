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
import com.myinputmethod.ime.core.state.ImeSessionState
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes
import com.myinputmethod.ime.ime.model.ToolbarAction

/**
 * Dual-purpose top bar above the keyboard:
 * - Idle mode: `[☰ 菜单]` + up to 4 user-customizable shortcut buttons + `[⌄ 收起]`.
 *   (Temporarily displays status banners cleanly in the middle slot when triggered.)
 * - Composing mode: Preedit preview + scrollable candidate chips + `[⌄ 展开]` + `[✕]`.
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
        fun onToggleMenuClicked()
        fun onToolbarActionClicked(action: ToolbarAction)
        fun onHideKeyboardClicked()
    }

    var listener: Listener? = null

    private var theme: KeyboardTheme = PresetThemes.MOQI_CELADON

    private val composingPreviewView: TextView
    private val bottomRow: LinearLayout

    // Idle toolbar views
    private val toolbarContainer: LinearLayout
    private val menuButton: TextView
    private val toolbarActionsRow: LinearLayout
    private val bannerLabel: TextView
    private val hideButton: TextView

    // Composing views
    private val candidateScrollView: HorizontalScrollView
    private val candidateContainer: LinearLayout
    private val expandButton: TextView
    private val clearButton: TextView
    private val dividerView: View

    private var lastToolbarSig: String = ""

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
            minimumHeight = dp(44)
            setPadding(dp(6), dp(3), dp(6), dp(3))
        }

        // Idle toolbar: [Menu] [Custom Action Slots / Banner] [Hide]
        toolbarContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        menuButton = createToolbarChip("☰") { listener?.onToggleMenuClicked() }.apply {
            textSize = 16f
            minWidth = dp(38)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(4)
            }
        }
        toolbarActionsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bannerLabel = TextView(context).apply {
            textSize = 12.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            visibility = GONE
        }
        hideButton = createToolbarChip("⌄") { listener?.onHideKeyboardClicked() }.apply {
            textSize = 17f
            minWidth = dp(36)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(4)
            }
        }

        toolbarContainer.addView(menuButton)
        toolbarContainer.addView(toolbarActionsRow, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        toolbarContainer.addView(bannerLabel, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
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

        expandButton = createToolbarChip("⌄ 展开") { listener?.onToggleCandidateExpand() }.apply {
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
        toolbarActions: List<ToolbarAction>,
        theme: KeyboardTheme,
        showAuxHints: Boolean,
        isCandidateExpanded: Boolean = false,
        isMenuExpanded: Boolean = false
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

            menuButton.text = if (isMenuExpanded) "✕" else "☰"
            styleToolbarChip(menuButton, highlight = isMenuExpanded)
            styleToolbarChip(hideButton)

            if (state.statusBanner != null) {
                toolbarActionsRow.visibility = GONE
                bannerLabel.visibility = VISIBLE
                bannerLabel.text = state.statusBanner
                bannerLabel.setTextColor(theme.candidateHighlightColor)
            } else {
                bannerLabel.visibility = GONE
                toolbarActionsRow.visibility = VISIBLE
                rebuildToolbarActions(toolbarActions)
            }
        }
    }

    private fun rebuildToolbarActions(actions: List<ToolbarAction>) {
        val sig = "${theme.id}|${actions.joinToString(",") { it.id }}"
        if (sig == lastToolbarSig) return
        lastToolbarSig = sig

        toolbarActionsRow.removeAllViews()
        actions.forEachIndexed { idx, action ->
            val chip = TextView(context).apply {
                text = "${action.icon} ${action.shortLabel}"
                textSize = 12.5f
                maxLines = 1
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(6), dp(4), dp(6))
                setOnClickListener { listener?.onToolbarActionClicked(action) }
            }
            val bg = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(theme.functionKeyColor)
            }
            chip.background = bg
            chip.setTextColor(theme.primaryTextColor)

            val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = dp(4)
            }
            toolbarActionsRow.addView(chip, lp)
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
            setPadding(dp(9), dp(5), dp(9), dp(5))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(5)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun styleToolbarChip(view: TextView, highlight: Boolean = false) {
        val bg = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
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
