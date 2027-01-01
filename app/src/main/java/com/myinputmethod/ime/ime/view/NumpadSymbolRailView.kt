package com.myinputmethod.ime.ime.view

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes

/**
 * Vertically scrollable left-side customizable symbol rail shown alongside the Number keyboard.
 *
 * Includes unmistakably clear visual scroll cues:
 * - Subtle framed rail surface distinguishing it from fixed keys.
 * - Always-visible scrollbar when content exceeds 4 slots.
 * - Dynamic top (▲) and bottom (▼) scroll-more hint badges that update as you scroll!
 */
class NumpadSymbolRailView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    var onSymbolClick: ((String) -> Unit)? = null

    private val scrollView: ScrollView
    private val columnContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private val topCueView: TextView
    private val bottomCueView: TextView

    private var currentSymbols: List<String> = emptyList()
    private var currentTheme: KeyboardTheme = PresetThemes.MOQI_CELADON
    private var currentHeightScale: Float = 1.0f
    private var hapticEnabled: Boolean = true

    init {
        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            overScrollMode = OVER_SCROLL_ALWAYS
            addView(
                columnContainer,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            )
            setOnScrollChangeListener { _, _, _, _, _ -> updateScrollCues() }
        }
        addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        topCueView = createCueBadge("▲").apply { visibility = GONE }
        bottomCueView = createCueBadge("▼ 滑动").apply { visibility = GONE }

        addView(
            topCueView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP)
        )
        addView(
            bottomCueView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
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
        styleCueBadge(topCueView)
        styleCueBadge(bottomCueView)

        if (needsRebuild) {
            rebuildItems(totalHeightPx)
            post { updateScrollCues() }
        }
    }

    private fun rebuildItems(totalHeightPx: Int) {
        columnContainer.removeAllViews()
        val topBottomPad = dpToPx(6f).toInt()
        val sidePad = dpToPx(4f).toInt()
        val vGap = dpToPx(currentTheme.keyVerticalGapDp).toInt()
        // Slightly compact height when >4 symbols so the 5th item peeks at the bottom edge as a natural scroll cue!
        val visibleSlots = if (currentSymbols.size > 4) 4.35f else 4f
        val usableHeight = (totalHeightPx - topBottomPad * 2).coerceAtLeast(dpToPx(120f).toInt())
        val itemHeight = ((usableHeight - vGap * 3) / visibleSlots).toInt().coerceAtLeast(dpToPx(34f).toInt())
        val cornerRadius = dpToPx(currentTheme.keyCornerRadiusDp)

        columnContainer.setPadding(sidePad, topBottomPad, dpToPx(2f).toInt(), topBottomPad + dpToPx(14f).toInt())

        currentSymbols.forEachIndexed { idx, symbol ->
            val normalBg = GradientDrawable().apply {
                this.cornerRadius = cornerRadius
                setColor(currentTheme.functionKeyColor)
                setStroke(dpToPx(0.8f).toInt().coerceAtLeast(1), currentTheme.dividerColor)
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
                textSize = 17.5f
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
        scrollView.scrollTo(0, 0)
    }

    private fun updateScrollCues() {
        val canScrollUp = scrollView.canScrollVertically(-1)
        val canScrollDown = scrollView.canScrollVertically(1)
        topCueView.visibility = if (canScrollUp) VISIBLE else GONE
        bottomCueView.visibility = if (canScrollDown) VISIBLE else GONE
    }

    private fun createCueBadge(label: String): TextView {
        return TextView(context).apply {
            text = label
            textSize = 9.5f
            gravity = Gravity.CENTER
            setPadding(dpToPx(2f).toInt(), dpToPx(1f).toInt(), dpToPx(2f).toInt(), dpToPx(1f).toInt())
            isClickable = false
            isFocusable = false
        }
    }

    private fun styleCueBadge(badge: TextView) {
        val bg = GradientDrawable().apply {
            cornerRadius = dpToPx(6f)
            // Subtle translucent pill using candidateBarColor so it blends naturally with any skin
            setColor((currentTheme.candidateBarColor and 0x00FFFFFF) or (0xDD shl 24))
        }
        badge.background = bg
        badge.setTextColor(currentTheme.candidateHighlightColor)
    }

    private fun dpToPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)
}
