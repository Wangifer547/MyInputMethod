package com.myinputmethod.ime.ime.model

/**
 * Unified actions available in the expandable Keyboard Menu drawer (Figure 3-6 style)
 * and selectable for the 4 customizable slots on the top Keyboard Toolbar.
 */
enum class ToolbarAction(
    val id: String,
    val icon: String,
    val label: String,
    val shortLabel: String,
    val isImplemented: Boolean,
    val plannedHint: String? = null
) {
    // Implemented live features
    VOICE("voice", "🎤", "语音输入", "语音", false, "Phase 3 · 离线中英混合 SenseVoice 语音识别"),
    EMOJI("emoji", "☺", "Emoji", "Emoji", true),
    SYMBOLS("symbols", "★", "分类符号", "符号", true),
    SCHEME_SWITCH("scheme_switch", "双", "方案切换", "方案", true),
    CYCLE_THEME("cycle_theme", "🎨", "快速换肤", "换肤", true),
    TOGGLE_DARK_FOLLOW("toggle_dark_follow", "◐", "跟随深浅", "深浅", true),
    KEYBOARD_SIZE("keyboard_size", "📐", "键盘调节", "尺寸", true),
    TOGGLE_HAPTIC("toggle_haptic", "📳", "按键震动", "震动", true),
    TOGGLE_SWIPE_UP("toggle_swipe_up", "↑", "上滑符号", "上滑", true),
    TOGGLE_SP_HINTS("toggle_sp_hints", "拼", "双拼提示", "提示", true),
    DICT_MANAGER("dict_manager", "词", "词库管理", "词库", true),
    CUSTOMIZE_TOOLBAR("customize_toolbar", "⊞", "定制工具栏", "定制", true),
    MORE_SETTINGS("more_settings", "⚙", "更多设置", "设置", true),

    // Planned Phase 4/5 features shown in the menu grid for preview & roadmap clarity
    CLIPBOARD("clipboard", "📋", "剪贴板", "剪贴", false, "Phase 5 · 剪贴板历史即将上线"),
    QUICK_PHRASES("quick_phrases", "💬", "快捷短语", "短语", false, "Phase 5 · 常用短语即将上线"),
    ONE_HANDED("one_handed", "✋", "单手模式", "单手", false, "Phase 5 · 左右单手键盘即将上线"),
    CLOUD_SYNC("cloud_sync", "☁", "词库同步", "同步", false, "Phase 5 · WebDAV 备份同步即将上线"),
    TRADITIONAL_CN("traditional_cn", "繁", "简繁切换", "简繁", false, "待规划 · OpenCC 简繁转换");

    companion object {
        const val MAX_TOOLBAR_SLOTS = 4

        val DEFAULT_TOOLBAR_IDS: List<String> = listOf(
            VOICE.id,
            EMOJI.id,
            CYCLE_THEME.id,
            SCHEME_SWITCH.id
        )

        fun findById(id: String): ToolbarAction? = entries.firstOrNull { it.id == id }
    }
}
