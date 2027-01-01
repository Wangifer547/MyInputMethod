package com.myinputmethod.ime.core.engine

import kotlinx.serialization.Serializable

@Serializable
enum class ZeroInitialRule {
    /** 自然码 / 小鹤: a->aa, o->oo, e->ee, ang->ah, eng->eg; ai/an/ao/ei/en/er/ou stay as-is. */
    DOUBLE_FIRST_VOWEL,
    /** 微软 / 搜狗 / 智能ABC / 紫光: always prefix 'o' + final key (e.g. an->oj, ang->oh). */
    FIXED_O_PREFIX
}

@Serializable
enum class AuxCodeType(val displayName: String) {
    NONE("无形辅"),
    ZRM("自然码形辅"),
    MOQI("墨奇形辅"),
    FLYPY("小鹤形辅")
}

/**
 * Defines a Shuangpin (double-pinyin) scheme and optional auxiliary shape-code behavior.
 * Fully JSON-serializable so user-created custom schemes persist cleanly in DataStore.
 */
@Serializable
data class ShuangpinScheme(
    val id: String,
    val name: String,
    val shortName: String,
    val description: String,
    val zeroInitialRule: ZeroInitialRule = ZeroInitialRule.DOUBLE_FIRST_VOWEL,
    val auxCodeType: AuxCodeType = AuxCodeType.NONE,
    /** Key (single char string) -> initial consonant mapping for zh/ch/sh (e.g. "u" -> "sh"). */
    val initials: Map<String, String>,
    /** Key (single char string) -> list of finals mapped to this key (e.g. "y" -> ["uai", "ing"]). */
    val finals: Map<String, List<String>>,
    /** Compact label drawn on key caps when Shuangpin key hints are enabled. */
    val keyHints: Map<String, String> = buildKeyHints(initials, finals)
) {
    val supportsAux: Boolean
        get() = auxCodeType != AuxCodeType.NONE

    companion object {
        fun buildKeyHints(
            initials: Map<String, String>,
            finals: Map<String, List<String>>
        ): Map<String, String> {
            val result = linkedMapOf<String, String>()
            val allKeys = (initials.keys + finals.keys).distinct()
            for (key in allKeys) {
                val init = initials[key]
                val finList = finals[key].orEmpty().filter { it != key }
                val parts = buildList {
                    if (init != null) add(init)
                    addAll(finList.take(2))
                }
                val hint = when {
                    parts.isNotEmpty() -> parts.joinToString("/")
                    finals[key]?.isNotEmpty() == true -> finals[key]!!.first()
                    else -> ""
                }
                if (hint.isNotEmpty()) {
                    result[key] = hint
                }
            }
            return result
        }
    }
}

object BuiltinShuangpinSchemes {
    const val CUSTOM_SCHEME_ID = "custom"

    val ziranmaInitials = mapOf(
        "u" to "sh",
        "i" to "ch",
        "v" to "zh"
    )

    val ziranmaFinals = mapOf(
        "q" to listOf("iu"),
        "w" to listOf("ia", "ua"),
        "e" to listOf("e"),
        "r" to listOf("uan", "van", "er"),
        "t" to listOf("ue", "ve"),
        "y" to listOf("uai", "ing"),
        "u" to listOf("u"),
        "i" to listOf("i"),
        "o" to listOf("o", "uo"),
        "p" to listOf("un", "vn"),
        "a" to listOf("a"),
        "s" to listOf("ong", "iong"),
        "d" to listOf("iang", "uang"),
        "f" to listOf("en"),
        "g" to listOf("eng"),
        "h" to listOf("ang"),
        "j" to listOf("an"),
        "k" to listOf("ao"),
        "l" to listOf("ai"),
        "z" to listOf("ei"),
        "x" to listOf("ie"),
        "c" to listOf("iao"),
        "v" to listOf("ui", "v"),
        "b" to listOf("ou"),
        "n" to listOf("in"),
        "m" to listOf("ian")
    )

    private val ziranmaKeyHints = mapOf(
        "q" to "iu",
        "w" to "ia/ua",
        "e" to "e",
        "r" to "uan",
        "t" to "ue",
        "y" to "ing",
        "u" to "sh",
        "i" to "ch",
        "o" to "uo",
        "p" to "un",
        "a" to "a",
        "s" to "ong",
        "d" to "iang",
        "f" to "en",
        "g" to "eng",
        "h" to "ang",
        "j" to "an",
        "k" to "ao",
        "l" to "ai",
        "z" to "ei",
        "x" to "ie",
        "c" to "iao",
        "v" to "zh/ui",
        "b" to "ou",
        "n" to "in",
        "m" to "ian"
    )

    private val xiaoheFinals = mapOf(
        "q" to listOf("iu"),
        "w" to listOf("ei"),
        "e" to listOf("e"),
        "r" to listOf("uan", "van"),
        "t" to listOf("ue", "ve"),
        "y" to listOf("un", "vn"),
        "u" to listOf("u"),
        "i" to listOf("i"),
        "o" to listOf("o", "uo"),
        "p" to listOf("ie"),
        "a" to listOf("a"),
        "s" to listOf("ong", "iong"),
        "d" to listOf("ai"),
        "f" to listOf("en"),
        "g" to listOf("eng"),
        "h" to listOf("ang"),
        "j" to listOf("an"),
        "k" to listOf("uai", "ing"),
        "l" to listOf("iang", "uang"),
        "z" to listOf("ou"),
        "x" to listOf("ia", "ua"),
        "c" to listOf("ao"),
        "v" to listOf("ui", "v"),
        "b" to listOf("in"),
        "n" to listOf("iao"),
        "m" to listOf("ian")
    )

    private val xiaoheKeyHints = mapOf(
        "q" to "iu",
        "w" to "ei",
        "e" to "e",
        "r" to "uan",
        "t" to "ue",
        "y" to "un",
        "u" to "sh",
        "i" to "ch",
        "o" to "uo",
        "p" to "ie",
        "a" to "a",
        "s" to "ong",
        "d" to "ai",
        "f" to "en",
        "g" to "eng",
        "h" to "ang",
        "j" to "an",
        "k" to "ing",
        "l" to "iang",
        "z" to "ou",
        "x" to "ia/ua",
        "c" to "ao",
        "v" to "zh/ui",
        "b" to "in",
        "n" to "iao",
        "m" to "ian"
    )

    val MOQI_ZIRANMA = ShuangpinScheme(
        id = "moqi_ziranma",
        name = "墨奇+自然码双拼·自然码",
        shortName = "墨奇·自然码",
        description = "自然码双拼 + 自然码词内单形辅（如 xyfu / xypfu / xypfui / xyfui）",
        zeroInitialRule = ZeroInitialRule.DOUBLE_FIRST_VOWEL,
        auxCodeType = AuxCodeType.ZRM,
        initials = ziranmaInitials,
        finals = ziranmaFinals,
        keyHints = ziranmaKeyHints
    )

    val MOQI_ZIRANMA_MOQI = ShuangpinScheme(
        id = "moqi_ziranma_moqi",
        name = "墨奇+自然码双拼·墨奇码",
        shortName = "自然码·墨奇",
        description = "自然码双拼 + 墨奇原创字形辅助码",
        zeroInitialRule = ZeroInitialRule.DOUBLE_FIRST_VOWEL,
        auxCodeType = AuxCodeType.MOQI,
        initials = ziranmaInitials,
        finals = ziranmaFinals,
        keyHints = ziranmaKeyHints
    )

    val MOQI_XIAOHE = ShuangpinScheme(
        id = "moqi_xiaohe",
        name = "墨奇+小鹤双拼·鹤形",
        shortName = "小鹤·鹤形",
        description = "小鹤双拼 + 小鹤词内形辅",
        zeroInitialRule = ZeroInitialRule.DOUBLE_FIRST_VOWEL,
        auxCodeType = AuxCodeType.FLYPY,
        initials = ziranmaInitials,
        finals = xiaoheFinals,
        keyHints = xiaoheKeyHints
    )

    val ZIRANMA = ShuangpinScheme(
        id = "ziranma",
        name = "自然码双拼（纯双拼）",
        shortName = "自然码",
        description = "经典自然码纯双拼，不启用形辅",
        zeroInitialRule = ZeroInitialRule.DOUBLE_FIRST_VOWEL,
        auxCodeType = AuxCodeType.NONE,
        initials = ziranmaInitials,
        finals = ziranmaFinals,
        keyHints = ziranmaKeyHints
    )

    val XIAOHE = ShuangpinScheme(
        id = "xiaohe",
        name = "小鹤双拼（纯双拼）",
        shortName = "小鹤双拼",
        description = "高人气小鹤纯双拼，键位均衡",
        zeroInitialRule = ZeroInitialRule.DOUBLE_FIRST_VOWEL,
        auxCodeType = AuxCodeType.NONE,
        initials = ziranmaInitials,
        finals = xiaoheFinals,
        keyHints = xiaoheKeyHints
    )

    val MICROSOFT = ShuangpinScheme(
        id = "microsoft",
        name = "微软双拼",
        shortName = "微软双拼",
        description = "Windows 微软双拼布局（零声母 o 开头，ing 映射到 ;/y）",
        zeroInitialRule = ZeroInitialRule.FIXED_O_PREFIX,
        auxCodeType = AuxCodeType.NONE,
        initials = ziranmaInitials,
        finals = ziranmaFinals + mapOf(
            "y" to listOf("uai", "v", "ing"),
            "v" to listOf("ui", "ue", "ve")
        ),
        keyHints = ziranmaKeyHints + mapOf("y" to "uai/v")
    )

    val SOGOU = ShuangpinScheme(
        id = "sogou",
        name = "搜狗双拼",
        shortName = "搜狗双拼",
        description = "兼容自然码键位的搜狗双拼（零声母 o 开头）",
        zeroInitialRule = ZeroInitialRule.FIXED_O_PREFIX,
        auxCodeType = AuxCodeType.NONE,
        initials = ziranmaInitials,
        finals = ziranmaFinals + mapOf("y" to listOf("uai", "v", "ing")),
        keyHints = ziranmaKeyHints + mapOf("y" to "uai/v")
    )

    val ABC = ShuangpinScheme(
        id = "abc",
        name = "智能ABC双拼",
        shortName = "智能ABC",
        description = "经典智能 ABC 双拼键位",
        zeroInitialRule = ZeroInitialRule.FIXED_O_PREFIX,
        auxCodeType = AuxCodeType.NONE,
        initials = mapOf("a" to "zh", "e" to "ch", "v" to "sh"),
        finals = mapOf(
            "q" to listOf("ei"),
            "w" to listOf("ian"),
            "e" to listOf("e"),
            "r" to listOf("er", "iu"),
            "t" to listOf("iang", "uang"),
            "y" to listOf("ing"),
            "u" to listOf("u"),
            "i" to listOf("i"),
            "o" to listOf("o", "uo"),
            "p" to listOf("uan", "van"),
            "a" to listOf("a"),
            "s" to listOf("ong", "iong"),
            "d" to listOf("ia", "ua"),
            "f" to listOf("en"),
            "g" to listOf("eng"),
            "h" to listOf("ang"),
            "j" to listOf("an"),
            "k" to listOf("ao"),
            "l" to listOf("ai"),
            "z" to listOf("iao"),
            "x" to listOf("ie"),
            "c" to listOf("in", "uai"),
            "v" to listOf("v"),
            "b" to listOf("ou"),
            "n" to listOf("un", "vn"),
            "m" to listOf("ue", "ve", "ui")
        )
    )

    val ZIGUANG = ShuangpinScheme(
        id = "ziguang",
        name = "紫光双拼",
        shortName = "紫光双拼",
        description = "紫光华宇经典双拼方案",
        zeroInitialRule = ZeroInitialRule.FIXED_O_PREFIX,
        auxCodeType = AuxCodeType.NONE,
        initials = mapOf("u" to "zh", "i" to "sh", "a" to "ch"),
        finals = mapOf(
            "q" to listOf("ao"),
            "w" to listOf("en"),
            "e" to listOf("e"),
            "r" to listOf("an"),
            "t" to listOf("eng"),
            "y" to listOf("in", "uai", "ing"),
            "u" to listOf("u"),
            "i" to listOf("i"),
            "o" to listOf("o", "uo"),
            "p" to listOf("ai"),
            "a" to listOf("a"),
            "s" to listOf("ang"),
            "d" to listOf("ie"),
            "f" to listOf("ian"),
            "g" to listOf("iang", "uang"),
            "h" to listOf("ong", "iong"),
            "j" to listOf("er", "iu"),
            "k" to listOf("ei"),
            "l" to listOf("uan", "van"),
            "z" to listOf("ou"),
            "x" to listOf("ia", "ua"),
            "c" to listOf("v"),
            "v" to listOf("v"),
            "b" to listOf("iao"),
            "n" to listOf("ue", "ve", "ui"),
            "m" to listOf("un", "vn")
        )
    )

    fun defaultCustomScheme(): ShuangpinScheme = MOQI_ZIRANMA.copy(
        id = CUSTOM_SCHEME_ID,
        name = "自定义双拼",
        shortName = "自定义双拼",
        description = "基于自然码模板，可在下方自由编辑任意按键映射与形辅"
    )

    val ALL_BUILTIN: List<ShuangpinScheme> = listOf(
        MOQI_ZIRANMA,
        MOQI_ZIRANMA_MOQI,
        MOQI_XIAOHE,
        ZIRANMA,
        XIAOHE,
        MICROSOFT,
        SOGOU,
        ABC,
        ZIGUANG
    )

    fun resolve(id: String, customScheme: ShuangpinScheme? = null): ShuangpinScheme {
        if (id == CUSTOM_SCHEME_ID && customScheme != null) return customScheme
        return ALL_BUILTIN.firstOrNull { it.id == id } ?: MOQI_ZIRANMA
    }
}
