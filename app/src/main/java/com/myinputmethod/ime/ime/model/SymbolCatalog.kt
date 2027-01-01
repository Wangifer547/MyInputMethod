package com.myinputmethod.ime.ime.model

import kotlinx.serialization.Serializable

@Serializable
data class SymbolCategory(
    val id: String,
    val title: String,
    val columns: Int = 6,
    val items: List<String>
)

/**
 * Comprehensive categorized symbol, punctuation, math, numbered list, emoji, and kaomoji library.
 *
 * - The first tab ("常用") is maintained dynamically via LRU (up to [COMMON_LRU_CAPACITY] entries):
 *   every tapped symbol/emoji from any category moves to the front, evicting least-recently-used tail items.
 * - Optional user-downloaded extension packs (Hiragana, Katakana, Russian, Food/Animal/Flag Emojis, etc.)
 *   append seamlessly after the built-in categories.
 */
object SymbolCatalog {

    const val COMMON_ID = "common"
    const val CHINESE_ID = "chinese"
    const val ENGLISH_ID = "english"
    const val EMOJI_ID = "emoji"
    const val COMMON_LRU_CAPACITY = 48

    val DEFAULT_COMMON_SYMBOLS: List<String> = listOf(
        "，", "。", "？", "！", "：", "；",
        "、", "“", "”", "（", "）", "…",
        "《", "》", "【", "】", "—", "～",
        ",", ".", "?", "!", ":", ";",
        "/", "@", "#", "%", "&", "*",
        "+", "-", "=", "_", "~", "|",
        "¥", "$", "°", "·", "✓", "✕",
        "★", "☆", "♥", "→", "←", "↓"
    )

    val BUILTIN_STATIC_CATEGORIES: List<SymbolCategory> = listOf(
        SymbolCategory(
            id = CHINESE_ID,
            title = "中文",
            columns = 6,
            items = listOf(
                "，", "。", "、", "；", "：", "？",
                "！", "“", "”", "‘", "’", "…",
                "（", "）", "【", "】", "《", "》",
                "「", "」", "『", "』", "〈", "〉",
                "〔", "〕", "〖", "〗", "—", "——",
                "……", "～", "·", "￥", "〇", "々",
                "〃", "‖", "§", "※", "‰", "№",
                "℃", "℉", "㎡", "㎏", "㎞", "㎜"
            )
        ),
        SymbolCategory(
            id = ENGLISH_ID,
            title = "英文",
            columns = 6,
            items = listOf(
                ",", ".", "?", "!", ":", ";",
                "'", "\"", "(", ")", "[", "]",
                "{", "}", "<", ">", "/", "\\",
                "|", "-", "_", "+", "=", "*",
                "&", "^", "%", "$", "#", "@",
                "~", "`", "§", "©", "®", "™",
                "€", "£", "¢", "¥", "±", "×",
                "÷", "≠", "≤", "≥", "°", "…"
            )
        ),
        SymbolCategory(
            id = EMOJI_ID,
            title = "Emoji",
            columns = 6,
            items = listOf(
                "😀", "😁", "😂", "🤣", "😊", "😇",
                "🙂", "😉", "😍", "🥰", "😘", "😋",
                "😜", "🤪", "😎", "🤩", "🥳", "😏",
                "😒", "🙄", "😬", "😌", "😔", "😪",
                "😴", "😷", "🤒", "🤕", "🤢", "🤮",
                "🥵", "🥶", "🥴", "😵", "🤯", "🤠",
                "🤔", "🤭", "🤫", "🤥", "😶", "😐",
                "😑", "😮", "😲", "😳", "🥺", "🥹",
                "😢", "😭", "😤", "😠", "😡", "🤬",
                "😱", "😨", "😰", "😓", "🤗", "🫣",
                "🫡", "🫠", "🤡", "👻", "💀", "👽",
                "👍", "👎", "👌", "✌️", "🤞", "🤟",
                "🤙", "👏", "🙌", "🤝", "🙏", "💪",
                "👋", "🫶", "❤️", "🧡", "💛", "💚",
                "💙", "💜", "🖤", "🤍", "💔", "💯",
                "🎉", "🎊", "🎈", "🎁", "🎂", "✨",
                "🔥", "⚡", "💥", "💫", "🌟", "🌈",
                "✅", "❌", "⚠️", "❓", "❗", "💬"
            )
        ),
        SymbolCategory(
            id = "math",
            title = "数学",
            columns = 6,
            items = listOf(
                "+", "-", "×", "÷", "=", "≠",
                "≈", "≡", "<", ">", "≤", "≥",
                "±", "∓", "∞", "√", "∛", "∑",
                "∏", "∫", "∬", "∮", "∂", "∆",
                "∇", "∈", "∉", "⊂", "⊃", "⊆",
                "⊇", "∪", "∩", "∅", "∀", "∃",
                "∴", "∵", "⊥", "∥", "∠", "°",
                "′", "″", "π", "α", "β", "γ",
                "δ", "ε", "θ", "λ", "μ", "σ",
                "φ", "ω", "Ω", "²", "³", "ⁿ",
                "½", "⅓", "¼", "¾", "‰", "‱"
            )
        ),
        SymbolCategory(
            id = "numbers",
            title = "序号",
            columns = 6,
            items = listOf(
                "①", "②", "③", "④", "⑤", "⑥",
                "⑦", "⑧", "⑨", "⑩", "⑪", "⑫",
                "⑬", "⑭", "⑮", "⑯", "⑰", "⑱",
                "⑲", "⑳", "⑴", "⑵", "⑶", "⑷",
                "⑸", "⑹", "⑺", "⑻", "⑼", "⑽",
                "⒈", "⒉", "⒊", "⒋", "⒌", "⒍",
                "Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ", "Ⅴ", "Ⅵ",
                "Ⅶ", "Ⅷ", "Ⅸ", "Ⅹ", "Ⅺ", "Ⅻ",
                "一", "二", "三", "四", "五", "六",
                "七", "八", "九", "十", "甲", "乙"
            )
        ),
        SymbolCategory(
            id = "arrows",
            title = "箭头装饰",
            columns = 6,
            items = listOf(
                "←", "↑", "→", "↓", "↔", "↕",
                "↖", "↗", "↘", "↙", "⇐", "⇑",
                "⇒", "⇓", "⇔", "➔", "➜", "➤",
                "➥", "↩", "↪", "↺", "↻", "⇄",
                "★", "☆", "✦", "✧", "✩", "✪",
                "●", "○", "◉", "◎", "◆", "◇",
                "■", "□", "▪", "▫", "▲", "△",
                "▼", "▽", "◀", "▶", "♥", "♡",
                "♠", "♣", "♦", "♪", "♫", "♬",
                "☀", "☁", "☂", "☃", "❄", "✿"
            )
        ),
        SymbolCategory(
            id = "kaomoji",
            title = "颜文字",
            columns = 3,
            items = listOf(
                "(｡･ω･｡)", "(≧▽≦)", "(๑•̀ㅂ•́)و✧",
                "(つд⊂)", "(´･_･`)", "(*^▽^*)",
                "(•̀ᴗ•́)و", "(￣▽￣\")", "( T_T )",
                "(o_o)", "(¬_¬)", "(´▽｀)",
                "¯\\_(ツ)_/¯", "(╯°□°）╯︵ ┻━┻", "┬─┬ノ( º _ ºノ)",
                "(｡ì _ í｡)", "✧(≖ ◡ ≖✿)", "(✿◠‿◠)",
                "(●'◡'●)", "ヾ(≧▽≦*)o", "(ಥ﹏ಥ)",
                "(๑>؂<๑）", "(づ￣ 3￣)づ", "o(￣▽￣)ｄ"
            )
        )
    )

    /**
     * Pure LRU update helper: moves [symbol] to index 0, deduplicates, and caps at [COMMON_LRU_CAPACITY].
     */
    fun promoteLru(current: List<String>, symbol: String): List<String> {
        if (symbol.isEmpty()) return current
        val base = current.ifEmpty { DEFAULT_COMMON_SYMBOLS }
        return (listOf(symbol) + base.filter { it != symbol }).take(COMMON_LRU_CAPACITY)
    }

    fun buildCategories(
        commonLruSymbols: List<String>,
        extraCategories: List<SymbolCategory> = emptyList()
    ): List<SymbolCategory> {
        val commonCat = SymbolCategory(
            id = COMMON_ID,
            title = "常用",
            columns = 6,
            items = commonLruSymbols.ifEmpty { DEFAULT_COMMON_SYMBOLS }
        )
        return listOf(commonCat) + BUILTIN_STATIC_CATEGORIES + extraCategories
    }
}
