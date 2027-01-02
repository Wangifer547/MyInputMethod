package com.myinputmethod.ime.core.theme

object PresetThemes {
    val MINIMAL_LIGHT = KeyboardTheme(
        id = "minimal_light",
        name = "极简纯白",
        isDark = false,
        backgroundColor = 0xFFECEFF4.toInt(),
        candidateBarColor = 0xFFF5F7FA.toInt(),
        keyNormalColor = 0xFFFFFFFF.toInt(),
        keyPressedColor = 0xFFDDE3EC.toInt(),
        functionKeyColor = 0xFFDCE2EC.toInt(),
        accentKeyColor = 0xFF2563EB.toInt(),
        keyShadowColor = 0x260F172A,
        primaryTextColor = 0xFF111827.toInt(),
        subLabelTextColor = 0xFF64748B.toInt(),
        accentTextColor = 0xFFFFFFFF.toInt(),
        candidateTextColor = 0xFF1F2937.toInt(),
        candidateHighlightColor = 0xFF2563EB.toInt(),
        dividerColor = 0xFFD5DCE6.toInt(),
        keyCornerRadiusDp = 8f
    )

    val OBSIDIAN_DARK = KeyboardTheme(
        id = "obsidian_dark",
        name = "暗夜磨砂",
        isDark = true,
        backgroundColor = 0xFF12151C.toInt(),
        candidateBarColor = 0xFF171B24.toInt(),
        keyNormalColor = 0xFF242A36.toInt(),
        keyPressedColor = 0xFF394254.toInt(),
        functionKeyColor = 0xFF1B202A.toInt(),
        accentKeyColor = 0xFF3B82F6.toInt(),
        keyShadowColor = 0x55000000,
        primaryTextColor = 0xFFF1F5F9.toInt(),
        subLabelTextColor = 0xFF8B9AB2.toInt(),
        accentTextColor = 0xFFFFFFFF.toInt(),
        candidateTextColor = 0xFFE2E8F0.toInt(),
        candidateHighlightColor = 0xFF60A5FA.toInt(),
        dividerColor = 0xFF272E3D.toInt(),
        keyCornerRadiusDp = 8f
    )

    val MOQI_CELADON = KeyboardTheme(
        id = "moqi_celadon",
        name = "墨韵青瓷",
        isDark = false,
        backgroundColor = 0xFFE5EEEB.toInt(),
        candidateBarColor = 0xFFF0F6F4.toInt(),
        keyNormalColor = 0xFFFAFCFB.toInt(),
        keyPressedColor = 0xFFCCE0D9.toInt(),
        functionKeyColor = 0xFFD2E3DD.toInt(),
        accentKeyColor = 0xFF1F5F5B.toInt(),
        keyShadowColor = 0x24123633,
        primaryTextColor = 0xFF142E2C.toInt(),
        subLabelTextColor = 0xFF4D736F.toInt(),
        accentTextColor = 0xFFFFFFFF.toInt(),
        candidateTextColor = 0xFF183634.toInt(),
        candidateHighlightColor = 0xFF1F5F5B.toInt(),
        dividerColor = 0xFFC5DBD4.toInt(),
        keyCornerRadiusDp = 10f
    )

    val INK_GOLD_DARK = KeyboardTheme(
        id = "ink_gold_dark",
        name = "松烟鎏金",
        isDark = true,
        backgroundColor = 0xFF161513.toInt(),
        candidateBarColor = 0xFF1E1C19.toInt(),
        keyNormalColor = 0xFF2A2723.toInt(),
        keyPressedColor = 0xFF403B34.toInt(),
        functionKeyColor = 0xFF22201C.toInt(),
        accentKeyColor = 0xFFC89B3C.toInt(),
        keyShadowColor = 0x66000000,
        primaryTextColor = 0xFFF5EFE6.toInt(),
        subLabelTextColor = 0xFFB0A391.toInt(),
        accentTextColor = 0xFF161513.toInt(),
        candidateTextColor = 0xFFEDE4D7.toInt(),
        candidateHighlightColor = 0xFFE0B85A.toInt(),
        dividerColor = 0xFF332F29.toInt(),
        keyCornerRadiusDp = 9f
    )

    val ALL: List<KeyboardTheme> = listOf(
        MOQI_CELADON,
        MINIMAL_LIGHT,
        OBSIDIAN_DARK,
        INK_GOLD_DARK
    )

    val LIGHT_THEMES: List<KeyboardTheme> = ALL.filter { !it.isDark }
    val DARK_THEMES: List<KeyboardTheme> = ALL.filter { it.isDark }

    fun findById(id: String): KeyboardTheme =
        ALL.firstOrNull { it.id == id } ?: MOQI_CELADON

    fun findLightById(id: String): KeyboardTheme =
        LIGHT_THEMES.firstOrNull { it.id == id } ?: MOQI_CELADON

    fun findDarkById(id: String): KeyboardTheme =
        DARK_THEMES.firstOrNull { it.id == id } ?: OBSIDIAN_DARK
}
