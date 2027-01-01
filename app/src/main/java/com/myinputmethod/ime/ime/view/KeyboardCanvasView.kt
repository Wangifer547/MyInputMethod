package com.myinputmethod.ime.ime.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes
import com.myinputmethod.ime.ime.model.KeyAction
import com.myinputmethod.ime.ime.model.KeySpec
import com.myinputmethod.ime.ime.model.KeyStyle
import com.myinputmethod.ime.ime.model.KeyboardRow
import kotlin.math.abs

/**
 * High-performance native Canvas keyboard renderer.
 *
 * Designed for ultra-fast cold start (<16ms frame) and 120Hz fluidity on modern phones (e.g. Redmi K80):
 * - Single View hierarchy (zero ViewGroup inflation overhead for 30+ keys).
 * - Fast multi-touch roll-over: pressing the next key immediately commits the previous key.
 * - Long-press Backspace repeats deletion smoothly.
 * - Horizontal drag on the Spacebar moves the text cursor left/right.
 */
class KeyboardCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onKeyAction(action: KeyAction)
        fun onCursorMove(delta: Int)
    }

    private data class LaidOutKey(
        val spec: KeySpec,
        val rect: RectF
    )

    var listener: Listener? = null

    private var theme: KeyboardTheme = PresetThemes.MOQI_CELADON
    private var rows: List<KeyboardRow> = emptyList()
    private var heightScale: Float = 1.0f
    private var hapticEnabled: Boolean = true

    private val laidOutKeys = mutableListOf<LaidOutKey>()
    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var pressedKey: LaidOutKey? = null
    private var pressedDownY: Float = 0f
    private var swipeUpTriggered: Boolean = false

    // Spacebar horizontal swipe-to-move-cursor tracking
    private var spaceSwipeActive: Boolean = false
    private var spaceSwipeConsumed: Boolean = false
    private var spaceLastX: Float = 0f

    private val handler = Handler(Looper.getMainLooper())
    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (pressedKey?.spec?.action == KeyAction.Backspace) {
                triggerHaptic()
                listener?.onKeyAction(KeyAction.Backspace)
                handler.postDelayed(this, BACKSPACE_REPEAT_INTERVAL_MS)
            }
        }
    }

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val primaryTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    private val emphasizedMainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val emphasizedSecondaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }

    private val shadowRect = RectF()

    fun updateState(
        rows: List<KeyboardRow>,
        theme: KeyboardTheme,
        heightScale: Float,
        hapticEnabled: Boolean
    ) {
        val heightChanged = abs(this.heightScale - heightScale) > 0.001f ||
            this.theme.baseKeyboardHeightDp != theme.baseKeyboardHeightDp
        this.rows = rows
        this.theme = theme
        this.heightScale = heightScale
        this.hapticEnabled = hapticEnabled
        setBackgroundColor(theme.backgroundColor)
        if (heightChanged) {
            requestLayout()
        }
        rebuildKeyGeometry(width, height)
        invalidate()
    }

    fun cancelActiveTouches() {
        handler.removeCallbacks(backspaceRepeatRunnable)
        activePointerId = MotionEvent.INVALID_POINTER_ID
        pressedKey = null
        swipeUpTriggered = false
        spaceSwipeActive = false
        spaceSwipeConsumed = false
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val desiredHeight = dpToPx(theme.baseKeyboardHeightDp * heightScale).toInt()
        setMeasuredDimension(width, desiredHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildKeyGeometry(w, h)
    }

    private fun rebuildKeyGeometry(viewWidth: Int, viewHeight: Int) {
        laidOutKeys.clear()
        if (viewWidth <= 0 || viewHeight <= 0 || rows.isEmpty()) return

        val sidePadding = dpToPx(4f)
        val topPadding = dpToPx(6f)
        val bottomPadding = dpToPx(6f)
        val hGap = dpToPx(theme.keyHorizontalGapDp)
        val vGap = dpToPx(theme.keyVerticalGapDp)

        val usableWidth = viewWidth - sidePadding * 2f
        val usableHeight = viewHeight - topPadding - bottomPadding
        val rowCount = rows.size
        val rowHeight = (usableHeight - vGap * (rowCount - 1)) / rowCount

        rows.forEachIndexed { rowIndex, row ->
            if (row.keys.isEmpty()) return@forEachIndexed
            val totalWeight = row.keys.sumOf { it.weight.toDouble() }.toFloat() +
                row.horizontalPaddingWeight * 2f
            val totalGapWidth = hGap * (row.keys.size - 1)
            val unitWidth = (usableWidth - totalGapWidth) / totalWeight

            var cursorX = sidePadding + row.horizontalPaddingWeight * unitWidth
            val top = topPadding + rowIndex * (rowHeight + vGap)
            val bottom = top + rowHeight

            row.keys.forEach { key ->
                val keyWidth = key.weight * unitWidth
                laidOutKeys.add(
                    LaidOutKey(
                        spec = key,
                        rect = RectF(cursorX, top, cursorX + keyWidth, bottom)
                    )
                )
                cursorX += keyWidth + hGap
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cornerRadius = dpToPx(theme.keyCornerRadiusDp)
        val shadowOffset = dpToPx(1.5f)
        val letterTextSize = spToPx(20f)
        val iconKeyTextSize = spToPx(23f)
        val functionTextSize = spToPx(14f)
        val subTextSize = spToPx(9.5f)

        shadowPaint.color = theme.keyShadowColor

        for (item in laidOutKeys) {
            val isPressed = item === pressedKey
            val isSwipeUpActive = isPressed && swipeUpTriggered && item.spec.swipeUpText != null
            val rect = item.rect

            // Subtle bottom elevation shadow
            if (!isPressed) {
                shadowRect.set(rect.left, rect.top + shadowOffset, rect.right, rect.bottom + shadowOffset)
                canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, shadowPaint)
            }

            keyPaint.color = when {
                isSwipeUpActive -> theme.accentKeyColor
                isPressed -> theme.keyPressedColor
                item.spec.style == KeyStyle.ACCENT -> theme.accentKeyColor
                item.spec.style == KeyStyle.FUNCTION -> theme.functionKeyColor
                else -> theme.keyNormalColor
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, keyPaint)

            if (isSwipeUpActive) {
                // Live visual confirmation: show the swipe-up digit/symbol large & bold!
                primaryTextPaint.textSize = letterTextSize
                primaryTextPaint.color = theme.accentTextColor
                val centerY = rect.centerY() - (primaryTextPaint.descent() + primaryTextPaint.ascent()) / 2f
                canvas.drawText(item.spec.swipeUpText!!, rect.centerX(), centerY, primaryTextPaint)
                continue
            }

            val isSingleChar = item.spec.label.length == 1
            val isLargeIconKey = item.spec.action == KeyAction.Backspace || item.spec.action == KeyAction.Shift
            primaryTextPaint.textSize = when {
                isLargeIconKey -> iconKeyTextSize
                isSingleChar && item.spec.style == KeyStyle.NORMAL -> letterTextSize
                else -> functionTextSize
            }
            primaryTextPaint.color = if (item.spec.style == KeyStyle.ACCENT && !isPressed) {
                theme.accentTextColor
            } else {
                theme.primaryTextColor
            }

            val emphasizedPair = item.spec.emphasizedPair
            val subLabel = item.spec.subLabel
            val swipeUpText = item.spec.swipeUpText
            val centerX = rect.centerX()
            if (emphasizedPair != null) {
                // Draw active language larger & bold, inactive language smaller & muted on shared baseline
                val (bigText, smallText) = emphasizedPair
                emphasizedMainPaint.textSize = spToPx(16.5f)
                emphasizedMainPaint.color = theme.primaryTextColor
                emphasizedSecondaryPaint.textSize = spToPx(10.5f)
                emphasizedSecondaryPaint.color = theme.subLabelTextColor

                val bigW = emphasizedMainPaint.measureText(bigText)
                val smallW = emphasizedSecondaryPaint.measureText(smallText)
                val startX = centerX - (bigW + smallW) / 2f
                val baselineY = rect.centerY() - (emphasizedMainPaint.descent() + emphasizedMainPaint.ascent()) / 2f

                canvas.drawText(bigText, startX, baselineY, emphasizedMainPaint)
                canvas.drawText(smallText, startX + bigW, baselineY, emphasizedSecondaryPaint)
            } else if (subLabel != null && swipeUpText != null) {
                // Both Shuangpin hint (top-left) and swipe-up digit/symbol (top-right)
                subTextPaint.textSize = spToPx(8.8f)
                subTextPaint.color = theme.subLabelTextColor
                val topY = rect.top + rect.height() * 0.26f - (subTextPaint.descent() + subTextPaint.ascent()) / 2f
                subTextPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(subLabel, rect.left + dpToPx(3.5f), topY, subTextPaint)
                subTextPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(swipeUpText, rect.right - dpToPx(3.5f), topY, subTextPaint)
                subTextPaint.textAlign = Paint.Align.CENTER

                val mainY = rect.top + rect.height() * 0.67f - (primaryTextPaint.descent() + primaryTextPaint.ascent()) / 2f
                canvas.drawText(item.spec.label, centerX, mainY, primaryTextPaint)
            } else if (subLabel != null || swipeUpText != null) {
                // Single top hint (either Shuangpin hint or swipe-up digit/symbol)
                subTextPaint.textSize = subTextSize
                subTextPaint.color = theme.subLabelTextColor
                subTextPaint.textAlign = Paint.Align.CENTER
                val subY = rect.top + rect.height() * 0.27f - (subTextPaint.descent() + subTextPaint.ascent()) / 2f
                canvas.drawText(subLabel ?: swipeUpText!!, centerX, subY, subTextPaint)

                val mainY = rect.top + rect.height() * 0.66f - (primaryTextPaint.descent() + primaryTextPaint.ascent()) / 2f
                canvas.drawText(item.spec.label, centerX, mainY, primaryTextPaint)
            } else {
                val centerY = rect.centerY() - (primaryTextPaint.descent() + primaryTextPaint.ascent()) / 2f
                canvas.drawText(item.spec.label, centerX, centerY, primaryTextPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val pointerId = event.getPointerId(0)
                handlePointerDown(pointerId, event.x, event.y)
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // Fast multi-touch rollover: commit previous pressed key immediately and switch to new finger
                commitAndClearPressedKey()
                val index = event.actionIndex
                val pointerId = event.getPointerId(index)
                handlePointerDown(pointerId, event.getX(index), event.getY(index))
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(activePointerId)
                if (index >= 0) {
                    val x = event.getX(index)
                    val y = event.getY(index)
                    if (spaceSwipeActive) {
                        val stepPx = dpToPx(18f)
                        val dx = x - spaceLastX
                        if (abs(dx) >= stepPx) {
                            val steps = (dx / stepPx).toInt()
                            spaceLastX += steps * stepPx
                            spaceSwipeConsumed = true
                            triggerHaptic()
                            listener?.onCursorMove(steps)
                        }
                    } else if (pressedKey?.spec?.swipeUpText != null) {
                        val thresholdPx = dpToPx(SWIPE_UP_THRESHOLD_DP)
                        val dyUp = pressedDownY - y
                        val nowSwipeUp = dyUp >= thresholdPx
                        if (nowSwipeUp != swipeUpTriggered) {
                            swipeUpTriggered = nowSwipeUp
                            if (nowSwipeUp) triggerHaptic()
                            invalidate()
                        } else if (!nowSwipeUp && dyUp < dpToPx(10f)) {
                            val hovered = findKeyAt(x, y)
                            if (hovered !== pressedKey && hovered != null) {
                                pressedKey = hovered
                                pressedDownY = y
                                invalidate()
                            }
                        }
                    } else {
                        val hovered = findKeyAt(x, y)
                        if (hovered !== pressedKey && hovered != null) {
                            if (pressedKey?.spec?.action == KeyAction.Backspace) {
                                handler.removeCallbacks(backspaceRepeatRunnable)
                            }
                            pressedKey = hovered
                            pressedDownY = y
                            invalidate()
                        }
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                val pointerId = event.getPointerId(index)
                if (pointerId == activePointerId) {
                    commitAndClearPressedKey()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                commitAndClearPressedKey()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelActiveTouches()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handlePointerDown(pointerId: Int, x: Float, y: Float) {
        handler.removeCallbacks(backspaceRepeatRunnable)
        activePointerId = pointerId
        pressedKey = findKeyAt(x, y)
        pressedDownY = y
        swipeUpTriggered = false
        spaceSwipeActive = pressedKey?.spec?.action == KeyAction.Space
        spaceSwipeConsumed = false
        spaceLastX = x

        if (pressedKey != null) {
            triggerHaptic()
            if (pressedKey?.spec?.action == KeyAction.Backspace) {
                // Trigger immediately on press and schedule repeat while held
                listener?.onKeyAction(KeyAction.Backspace)
                handler.postDelayed(backspaceRepeatRunnable, BACKSPACE_INITIAL_DELAY_MS)
            }
        }
        invalidate()
    }

    private fun commitAndClearPressedKey() {
        handler.removeCallbacks(backspaceRepeatRunnable)
        val key = pressedKey
        val didSwipeUp = swipeUpTriggered
        val shouldSuppressSpace = spaceSwipeActive && spaceSwipeConsumed
        activePointerId = MotionEvent.INVALID_POINTER_ID
        pressedKey = null
        swipeUpTriggered = false
        spaceSwipeActive = false
        spaceSwipeConsumed = false
        invalidate()

        if (key != null && key.spec.action != KeyAction.Backspace && !shouldSuppressSpace) {
            val swipeText = key.spec.swipeUpText
            if (didSwipeUp && swipeText != null) {
                listener?.onKeyAction(KeyAction.Symbol(swipeText))
            } else {
                listener?.onKeyAction(key.spec.action)
            }
        }
    }

    private fun findKeyAt(x: Float, y: Float): LaidOutKey? {
        // Exact hit first
        laidOutKeys.firstOrNull { it.rect.contains(x, y) }?.let { return it }
        // Nearest key fallback (handles taps falling in the thin gap between keys)
        var best: LaidOutKey? = null
        var bestDistSq = Float.MAX_VALUE
        for (item in laidOutKeys) {
            val dx = x - item.rect.centerX()
            val dy = y - item.rect.centerY()
            val distSq = dx * dx + dy * dy
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                best = item
            }
        }
        return best
    }

    private fun triggerHaptic() {
        if (hapticEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    private fun dpToPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    private fun spToPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)

    companion object {
        private const val BACKSPACE_INITIAL_DELAY_MS = 380L
        private const val BACKSPACE_REPEAT_INTERVAL_MS = 65L
        private const val SWIPE_UP_THRESHOLD_DP = 24f
    }
}
