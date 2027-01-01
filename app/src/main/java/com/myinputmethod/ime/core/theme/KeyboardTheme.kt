package com.myinputmethod.ime.core.theme

import kotlinx.serialization.Serializable

/**
 * JSON-serializable keyboard skin specification.
 * Phase 1 uses built-in presets; Phase 4 adds background photo blur, custom fonts, and .zip skin packs.
 */
@Serializable
data class KeyboardTheme(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val backgroundColor: Int,
    val candidateBarColor: Int,
    val keyNormalColor: Int,
    val keyPressedColor: Int,
    val functionKeyColor: Int,
    val accentKeyColor: Int,
    val keyShadowColor: Int,
    val primaryTextColor: Int,
    val subLabelTextColor: Int,
    val accentTextColor: Int,
    val candidateTextColor: Int,
    val candidateHighlightColor: Int,
    val dividerColor: Int,
    val keyCornerRadiusDp: Float = 8f,
    val keyHorizontalGapDp: Float = 4f,
    val keyVerticalGapDp: Float = 8f,
    val baseKeyboardHeightDp: Float = 236f
)
