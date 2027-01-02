package com.myinputmethod.ime.ime.view

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.myinputmethod.ime.core.engine.BuiltinShuangpinSchemes
import com.myinputmethod.ime.core.prefs.ImeSettings
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes
import com.myinputmethod.ime.ime.model.ToolbarAction

/**
 * Expandable 4-column icon grid menu (inspired by Trime / Xiaomi Sogou IME menus),
 * plus an inline quick Shuangpin scheme switcher sub-panel.
 */
class KeyboardMenuView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    interface Listener {
        fun onMenuAction(action: ToolbarAction)
        fun onQuickSelectScheme(schemeId: String)
        fun onCloseMenu()
    }

    var listener: Listener? = null

    private val headerBar: LinearLayout
    private val backBtn: TextView
    private val titleView: TextView
    private val headerRightBtn: TextView
    private val scrollView: ScrollView
    private val gridContainer: LinearLayout

    private var theme: KeyboardTheme = PresetThemes.MOQI_CELADON
    private var hapticEnabled: Boolean = true
    var showingSchemePicker: Boolean = false
        private set

    init {
        orientation = VERTICAL

        headerBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(4))
        }
        backBtn = TextView(context).apply {
            text = "‹ 返回"
            textSize = 13f
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener {
                triggerHaptic()
                if (showingSchemePicker) {
                    showingSchemePicker = false
                    lastSignature = ""
                    lastSettings?.let { render(it, theme, it.keyboardHeightScale, hapticEnabled) }
                } else {
                    listener?.onCloseMenu()
                }
            }
        }
        titleView = TextView(context).apply {
            text = "功能菜单"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        headerRightBtn = TextView(context).apply {
            text = "定制工具栏"
            textSize = 12f
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener {
                triggerHaptic()
                listener?.onMenuAction(ToolbarAction.CUSTOMIZE_TOOLBAR)
            }
        }

        headerBar.addView(backBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        headerBar.addView(titleView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        headerBar.addView(headerRightBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(headerBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        gridContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(gridContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private var lastSignature: String = ""
    private var lastSettings: ImeSettings? = null

    fun openSchemePicker() {
        showingSchemePicker = true
        lastSignature = ""
    }

    fun resetToMainGrid() {
        showingSchemePicker = false
        lastSignature = ""
    }

    fun render(
        settings: ImeSettings,
        theme: KeyboardTheme,
        heightScale: Float,
        hapticEnabled: Boolean
    ) {
        this.theme = theme
        this.hapticEnabled = hapticEnabled
        this.lastSettings = settings

        val targetHeightPx = dpF(theme.baseKeyboardHeightDp * heightScale).toInt()
        if (layoutParams != null && layoutParams.height != targetHeightPx) {
            layoutParams = layoutParams.apply { height = targetHeightPx }
        }
        setBackgroundColor(theme.backgroundColor)

        val sig = "${theme.id}|$showingSchemePicker|${settings.schemeId}|${settings.followSystemDark}|" +
            "${settings.hapticFeedback}|${settings.enableSwipeUpSymbols}|${settings.showShuangpinHints}|$targetHeightPx"
        if (sig == lastSignature) return
        lastSignature = sig

        titleView.text = if (showingSchemePicker) "快捷切换双拼方案" else "功能菜单"
        titleView.setTextColor(theme.primaryTextColor)
        styleHeaderChip(backBtn)
        styleHeaderChip(headerRightBtn)
        headerRightBtn.visibility = if (showingSchemePicker) GONE else VISIBLE

        if (showingSchemePicker) {
            rebuildSchemePicker(settings)
        } else {
            rebuildMainMenuGrid(settings)
        }
        scrollView.scrollTo(0, 0)
    }

    private fun rebuildMainMenuGrid(settings: ImeSettings) {
        gridContainer.removeAllViews()
        val actions = ToolbarAction.entries
        val cols = 4
        val gap = dp(7)
        val corner = dpF(12f)

        var idx = 0
        while (idx < actions.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val itemIdx = idx + c
                if (itemIdx < actions.size) {
                    val action = actions[itemIdx]
                    val isToggleOn = when (action) {
                        ToolbarAction.TOGGLE_DARK_FOLLOW -> settings.followSystemDark
                        ToolbarAction.TOGGLE_HAPTIC -> settings.hapticFeedback
                        ToolbarAction.TOGGLE_SWIPE_UP -> settings.enableSwipeUpSymbols
                        ToolbarAction.TOGGLE_SP_HINTS -> settings.showShuangpinHints
                        else -> false
                    }
                    val tile = buildMenuTile(action, isToggleOn, corner)
                    val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (c < cols - 1) marginEnd = gap
                    }
                    row.addView(tile, lp)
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
    }

    private fun buildMenuTile(action: ToolbarAction, isToggleOn: Boolean, corner: Float): LinearLayout {
        val normalBg = GradientDrawable().apply {
            cornerRadius = corner
            setColor(if (isToggleOn) theme.accentKeyColor else theme.keyNormalColor)
            if (!action.isImplemented) {
                setStroke(dp(1), theme.dividerColor)
            }
        }
        val pressedBg = GradientDrawable().apply {
            cornerRadius = corner
            setColor(theme.keyPressedColor)
        }
        val selector = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressedBg)
            addState(intArrayOf(), normalBg)
        }

        val primaryColor = when {
            isToggleOn -> theme.accentTextColor
            !action.isImplemented -> theme.subLabelTextColor
            else -> theme.primaryTextColor
        }

        return LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            background = selector
            setPadding(dp(4), dp(10), dp(4), dp(8))
            isClickable = true
            setOnClickListener {
                triggerHaptic()
                if (action == ToolbarAction.SCHEME_SWITCH) {
                    showingSchemePicker = true
                    lastSignature = ""
                    lastSettings?.let { render(it, theme, it.keyboardHeightScale, hapticEnabled) }
                } else {
                    listener?.onMenuAction(action)
                }
            }

            addView(
                TextView(context).apply {
                    text = action.icon
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTextColor(primaryColor)
                }
            )
            addView(
                TextView(context).apply {
                    text = action.label
                    textSize = 11.5f
                    maxLines = 1
                    gravity = Gravity.CENTER
                    setPadding(0, dp(3), 0, 0)
                    setTextColor(primaryColor)
                }
            )
            val badgeText = when {
                isToggleOn -> "已开启"
                !action.isImplemented -> "待开发"
                else -> ""
            }
            if (badgeText.isNotEmpty()) {
                addView(
                    TextView(context).apply {
                        text = badgeText
                        textSize = 9f
                        gravity = Gravity.CENTER
                        setTextColor(if (isToggleOn) theme.accentTextColor else theme.subLabelTextColor)
                    }
                )
            }
        }
    }

    private fun rebuildSchemePicker(settings: ImeSettings) {
        gridContainer.removeAllViews()
        val schemes = BuiltinShuangpinSchemes.ALL_BUILTIN + settings.customSchemeOrDefault()
        val cols = 2
        val gap = dp(8)
        val corner = dpF(10f)

        var idx = 0
        while (idx < schemes.size) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (c in 0 until cols) {
                val itemIdx = idx + c
                if (itemIdx < schemes.size) {
                    val scheme = schemes[itemIdx]
                    val isSelected = scheme.id == settings.schemeId
                    val bg = GradientDrawable().apply {
                        cornerRadius = corner
                        setColor(if (isSelected) theme.accentKeyColor else theme.keyNormalColor)
                    }
                    val card = TextView(context).apply {
                        text = if (isSelected) "✓ ${scheme.shortName}" else scheme.shortName
                        textSize = 14f
                        typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                        gravity = Gravity.CENTER
                        setTextColor(if (isSelected) theme.accentTextColor else theme.primaryTextColor)
                        background = bg
                        setPadding(dp(8), dp(12), dp(8), dp(12))
                        setOnClickListener {
                            triggerHaptic()
                            listener?.onQuickSelectScheme(scheme.id)
                        }
                    }
                    val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (c < cols - 1) marginEnd = gap
                    }
                    row.addView(card, lp)
                } else {
                    row.addView(View(context), LayoutParams(0, 1, 1f))
                }
            }
            gridContainer.addView(
                row,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = gap
                }
            )
            idx += cols
        }
    }

    private fun styleHeaderChip(view: TextView) {
        val bg = GradientDrawable().apply {
            cornerRadius = dpF(10f)
            setColor(theme.functionKeyColor)
        }
        view.background = bg
        view.setTextColor(theme.primaryTextColor)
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
