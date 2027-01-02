package com.myinputmethod.ime.ime.view

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.myinputmethod.ime.core.state.EnterAction
import com.myinputmethod.ime.core.state.ImeSessionState
import com.myinputmethod.ime.core.state.InputLanguage
import com.myinputmethod.ime.core.state.KeyboardMode
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes
import com.myinputmethod.ime.ime.model.KeyAction
import com.myinputmethod.ime.ime.model.SymbolCatalog
import com.myinputmethod.ime.ime.model.SymbolCategory

/**
 * Full categorized Symbol & Emoji panel matching the exact height and theme of [KeyboardCanvasView].
 *
 * Structure:
 * 1. Top horizontal category tab strip (最近 / 常用 / 中文 / 英文 / Emoji / 数学 / 序号 / 箭头装饰 / 颜文字)
 * 2. Scrollable multi-column symbol grid
 * 3. Fixed bottom action bar (返回 | 123 | 中/En | 空格 | ⌫ with hold-repeat | 回车)
 */
class SymbolPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    interface Listener {
        fun onSymbolSelected(symbol: String)
        fun onSymbolPanelKeyAction(action: KeyAction)
    }

    var listener: Listener? = null

    private val tabScrollView: HorizontalScrollView
    private val tabContainer: LinearLayout
    private val gridScrollView: ScrollView
    private val gridContainer: LinearLayout
    private val bottomBar: LinearLayout

    private var theme: KeyboardTheme = PresetThemes.MOQI_CELADON
    private var categories: List<SymbolCategory> = SymbolCatalog.buildCategories(SymbolCatalog.DEFAULT_COMMON_SYMBOLS)
    private var selectedCategoryId: String = SymbolCatalog.COMMON_ID
    private var hapticEnabled: Boolean = true
    private var lastHeightPx: Int = 0
    private var lastRenderedSignature: String = ""

    private val handler = Handler(Looper.getMainLooper())
    private var backspaceHeld = false
    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (backspaceHeld) {
                triggerHaptic()
                listener?.onSymbolPanelKeyAction(KeyAction.Backspace)
                handler.postDelayed(this, 65L)
            }
        }
    }

    init {
        orientation = VERTICAL

        tabContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        tabScrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabContainer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        addView(tabScrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        gridContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(6), dp(2), dp(6), dp(4))
        }
        gridScrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(gridContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(gridScrollView, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(6))
        }
        addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(48)))
    }

    fun openCategory(categoryId: String) {
        selectedCategoryId = categoryId
        lastRenderedSignature = ""
    }

    fun selectCategoryForLanguage(language: InputLanguage) {
        if (selectedCategoryId == SymbolCatalog.CHINESE_ID && language == InputLanguage.ENGLISH) {
            selectedCategoryId = SymbolCatalog.ENGLISH_ID
        } else if (selectedCategoryId == SymbolCatalog.ENGLISH_ID && language == InputLanguage.CHINESE) {
            selectedCategoryId = SymbolCatalog.CHINESE_ID
        }
    }

    fun cancelActiveTouches() {
        backspaceHeld = false
        handler.removeCallbacks(backspaceRepeatRunnable)
    }

    fun render(
        state: ImeSessionState,
        commonSymbolsLru: List<String>,
        extraCategories: List<SymbolCategory>,
        theme: KeyboardTheme,
        heightScale: Float,
        hapticEnabled: Boolean
    ) {
        this.theme = theme
        this.hapticEnabled = hapticEnabled
        this.categories = SymbolCatalog.buildCategories(commonSymbolsLru, extraCategories)

        if (categories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = SymbolCatalog.COMMON_ID
        }

        val targetHeightPx = dpF(theme.baseKeyboardHeightDp * heightScale).toInt()
        if (layoutParams != null && layoutParams.height != targetHeightPx) {
            layoutParams = layoutParams.apply { height = targetHeightPx }
            lastHeightPx = targetHeightPx
        }
        setBackgroundColor(theme.backgroundColor)

        val extraSig = extraCategories.joinToString(",") { "${it.id}:${it.items.size}" }
        val signature = "${theme.id}|$selectedCategoryId|${commonSymbolsLru.hashCode()}|$extraSig|${state.effectiveLanguage}|${state.enterAction}|$targetHeightPx"
        if (signature == lastRenderedSignature) return
        lastRenderedSignature = signature

        rebuildTabs()
        rebuildGrid()
        rebuildBottomBar(state)
    }

    private fun rebuildTabs() {
        tabContainer.removeAllViews()
        val corner = dpF(12f)

        for (cat in categories) {
            val isSelected = cat.id == selectedCategoryId
            val bg = GradientDrawable().apply {
                cornerRadius = corner
                setColor(if (isSelected) theme.accentKeyColor else theme.functionKeyColor)
            }
            val tv = TextView(context).apply {
                text = cat.title
                textSize = 12.5f
                typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (isSelected) theme.accentTextColor else theme.primaryTextColor)
                background = bg
                setPadding(dp(11), dp(5), dp(11), dp(5))
                setOnClickListener {
                    triggerHaptic()
                    if (selectedCategoryId != cat.id) {
                        selectedCategoryId = cat.id
                        lastRenderedSignature = ""
                        rebuildTabs()
                        rebuildGrid()
                    }
                }
            }
            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
            tabContainer.addView(tv, lp)
        }
    }

    private fun rebuildGrid() {
        gridContainer.removeAllViews()
        val activeCategory = categories.firstOrNull { it.id == selectedCategoryId } ?: return
        val cols = activeCategory.columns.coerceAtLeast(1)
        val items = activeCategory.items
        val gap = dp(5)
        val corner = dpF(theme.keyCornerRadiusDp)
        val isWide = cols <= 3

        var idx = 0
        while (idx < items.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val itemIdx = idx + c
                if (itemIdx < items.size) {
                    val sym = items[itemIdx]
                    val tv = TextView(context).apply {
                        text = sym
                        textSize = when {
                            isWide -> 13.5f
                            activeCategory.id.startsWith("emoji") -> 20f
                            else -> 17.5f
                        }
                        maxLines = 1
                        gravity = Gravity.CENTER
                        setTextColor(theme.primaryTextColor)
                        background = createKeySelector(theme.keyNormalColor, theme.keyPressedColor, corner)
                        setPadding(dp(2), dp(8), dp(2), dp(8))
                        setOnClickListener {
                            triggerHaptic()
                            listener?.onSymbolSelected(sym)
                        }
                    }
                    val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (c < cols - 1) marginEnd = gap
                    }
                    row.addView(tv, lp)
                } else {
                    row.addView(
                        View(context),
                        LayoutParams(0, 1, 1f).apply {
                            if (c < cols - 1) marginEnd = gap
                        }
                    )
                }
            }
            val rowLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = gap
            }
            gridContainer.addView(row, rowLp)
            idx += cols
        }
        gridScrollView.scrollTo(0, 0)
    }

    private fun rebuildBottomBar(state: ImeSessionState) {
        bottomBar.removeAllViews()
        val gap = dp(4)
        val corner = dpF(theme.keyCornerRadiusDp)
        val isChinese = state.effectiveLanguage == InputLanguage.CHINESE

        fun addBtn(
            label: String,
            weight: Float,
            isAccent: Boolean = false,
            isBackspace: Boolean = false,
            onClick: () -> Unit
        ) {
            val normalColor = if (isAccent) theme.accentKeyColor else theme.functionKeyColor
            val textColor = if (isAccent) theme.accentTextColor else theme.primaryTextColor
            val tv = TextView(context).apply {
                text = label
                textSize = if (isBackspace) 20f else 13.5f
                gravity = Gravity.CENTER
                typeface = if (isAccent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(textColor)
                background = createKeySelector(normalColor, theme.keyPressedColor, corner)
                if (isBackspace) {
                    setOnTouchListener { _, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                isPressed = true
                                backspaceHeld = true
                                triggerHaptic()
                                onClick()
                                handler.removeCallbacks(backspaceRepeatRunnable)
                                handler.postDelayed(backspaceRepeatRunnable, 380L)
                                true
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                isPressed = false
                                cancelActiveTouches()
                                true
                            }
                            else -> false
                        }
                    }
                } else {
                    setOnClickListener {
                        triggerHaptic()
                        onClick()
                    }
                }
            }
            val lp = LayoutParams(0, LayoutParams.MATCH_PARENT, weight).apply {
                marginEnd = gap
            }
            bottomBar.addView(tv, lp)
        }

        addBtn("返回", 1.45f) {
            listener?.onSymbolPanelKeyAction(KeyAction.SwitchMode(KeyboardMode.QWERTY))
        }
        addBtn("123", 1.15f) {
            listener?.onSymbolPanelKeyAction(KeyAction.SwitchMode(KeyboardMode.NUMBER))
        }
        addBtn(if (isChinese) "中/En" else "En/中", 1.25f) {
            listener?.onSymbolPanelKeyAction(KeyAction.ToggleLanguage)
        }
        addBtn("空格", 2.0f) {
            listener?.onSymbolPanelKeyAction(KeyAction.Space)
        }
        addBtn("⌫", 1.25f, isBackspace = true) {
            listener?.onSymbolPanelKeyAction(KeyAction.Backspace)
        }
        addBtn(enterLabel(state.enterAction), 1.55f, isAccent = true) {
            listener?.onSymbolPanelKeyAction(KeyAction.Enter)
        }
    }

    private fun enterLabel(action: EnterAction): String = when (action) {
        EnterAction.NEWLINE -> "换行"
        EnterAction.DONE -> "完成"
        EnterAction.GO -> "前往"
        EnterAction.SEARCH -> "搜索"
        EnterAction.SEND -> "发送"
        EnterAction.NEXT -> "下一项"
    }

    private fun createKeySelector(normalColor: Int, pressedColor: Int, cornerRadius: Float): StateListDrawable {
        val normalBg = GradientDrawable().apply {
            this.cornerRadius = cornerRadius
            setColor(normalColor)
        }
        val pressedBg = GradientDrawable().apply {
            this.cornerRadius = cornerRadius
            setColor(pressedColor)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressedBg)
            addState(intArrayOf(), normalBg)
        }
    }

    private fun triggerHaptic() {
        if (hapticEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    private fun dp(value: Int): Int = dpF(value.toFloat()).toInt()

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}
