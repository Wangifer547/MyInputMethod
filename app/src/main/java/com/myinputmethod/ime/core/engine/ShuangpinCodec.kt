package com.myinputmethod.ime.core.engine

/**
 * Bidirectional codec between standard Mandarin pinyin syllables (~415 closed set)
 * and 2-letter Shuangpin codes for ANY [ShuangpinScheme] (built-in or user-customized).
 *
 * Rebuilds in <0.5ms whenever the user switches or edits a custom Shuangpin scheme.
 */
class ShuangpinCodec(val scheme: ShuangpinScheme) {

    private val spToPinyins: Map<String, Set<String>>
    private val pinyinToSps: Map<String, Set<String>>
    private val validInitialChars: Set<Char>

    init {
        val spMap = hashMapOf<String, LinkedHashSet<String>>()
        val pyMap = hashMapOf<String, LinkedHashSet<String>>()

        // Invert scheme mappings: initial consonant -> keys, final -> keys
        val initialToKeys = hashMapOf<String, MutableList<String>>()
        for ((k, v) in scheme.initials) {
            initialToKeys.getOrPut(v) { mutableListOf() }.add(k)
        }
        val finalToKeys = hashMapOf<String, MutableList<String>>()
        for ((k, list) in scheme.finals) {
            for (f in list) {
                finalToKeys.getOrPut(f) { mutableListOf() }.add(k)
            }
        }

        fun register(sp: String, canonicalPy: String) {
            if (sp.length != 2) return
            spMap.getOrPut(sp) { linkedSetOf() }.add(canonicalPy)
            pyMap.getOrPut(canonicalPy) { linkedSetOf() }.add(sp)
        }

        for (py in VALID_PINYIN_SYLLABLES) {
            val codes = encodeCanonical(py, initialToKeys, finalToKeys)
            for (sp in codes) {
                register(sp, py)
            }
        }

        spToPinyins = spMap
        pinyinToSps = pyMap
        validInitialChars = spMap.keys.map { it[0] }.toSet()
    }

    fun decodeSp(sp2: String): Set<String> = spToPinyins[sp2].orEmpty()

    fun isValidSp(sp2: String): Boolean = spToPinyins.containsKey(sp2)

    fun isValidInitialChar(ch: Char): Boolean = ch in validInitialChars

    fun encodePinyin(py: String): Set<String> = pinyinToSps[py].orEmpty()

    fun pinyinsStartingWithSpPrefix(prefixChar: Char): Set<String> {
        val out = linkedSetOf<String>()
        for ((sp, pys) in spToPinyins) {
            if (sp[0] == prefixChar) out.addAll(pys)
        }
        return out
    }

    private fun encodeCanonical(
        py: String,
        initialToKeys: Map<String, List<String>>,
        finalToKeys: Map<String, List<String>>
    ): Set<String> {
        val out = linkedSetOf<String>()

        // Zero-initial syllables: a, ai, an, ang, ao, e, ei, en, eng, er, o, ou
        if (py[0] == 'a' || py[0] == 'e' || py[0] == 'o') {
            when (scheme.zeroInitialRule) {
                ZeroInitialRule.DOUBLE_FIRST_VOWEL -> {
                    when (py) {
                        "a" -> out.add("aa")
                        "o" -> out.add("oo")
                        "e" -> out.add("ee")
                        "ang" -> finalToKeys["ang"].orEmpty().forEach { out.add("a$it") }
                        "eng" -> finalToKeys["eng"].orEmpty().forEach { out.add("e$it") }
                        else -> {
                            // 2-letter zero-initial syllables (ai, an, ao, ei, en, er, ou) stay literal in ZRM/Flypy
                            if (py.length == 2) out.add(py)
                        }
                    }
                }

                ZeroInitialRule.FIXED_O_PREFIX -> {
                    val fKeys = finalToKeys[py].orEmpty().ifEmpty { listOf(py.take(1)) }
                    for (fk in fKeys) {
                        if (fk.length == 1) out.add("o$fk")
                    }
                }
            }
            return out
        }

        // Split consonant initial + final
        val (initial, fin) = splitInitialFinal(py)
        val initKeys = when (initial) {
            "zh", "ch", "sh" -> initialToKeys[initial].orEmpty()
            else -> listOf(initial)
        }

        // Standard final keys + jqxy u/v equivalence (e.g. ju -> ju or jv, jue -> jt)
        val candidateFinals = linkedSetOf(fin)
        if (initial in setOf("j", "q", "x", "y")) {
            when (fin) {
                "u" -> candidateFinals.add("v")
                "ue" -> candidateFinals.add("ve")
                "uan" -> candidateFinals.add("van")
                "un" -> candidateFinals.add("vn")
            }
        }

        for (ik in initKeys) {
            if (ik.length != 1) continue
            for (candFin in candidateFinals) {
                val finKeys = finalToKeys[candFin].orEmpty()
                for (fk in finKeys) {
                    if (fk.length == 1) out.add("$ik$fk")
                }
            }
        }
        return out
    }

    private fun splitInitialFinal(py: String): Pair<String, String> {
        return when {
            py.startsWith("zh") -> "zh" to py.substring(2)
            py.startsWith("ch") -> "ch" to py.substring(2)
            py.startsWith("sh") -> "sh" to py.substring(2)
            else -> py.substring(0, 1) to py.substring(1)
        }
    }

    companion object {
        /** Complete closed set of standard Mandarin pinyin syllables matching rime-ice / 8105.dict.yaml. */
        val VALID_PINYIN_SYLLABLES: Set<String> = setOf(
            "a", "ai", "an", "ang", "ao",
            "ba", "bai", "ban", "bang", "bao", "bei", "ben", "beng", "bi", "bian", "biao", "bie", "bin", "bing", "bo", "bu",
            "ca", "cai", "can", "cang", "cao", "ce", "cen", "ceng", "cha", "chai", "chan", "chang", "chao", "che", "chen", "cheng", "chi", "chong", "chou", "chu", "chua", "chuai", "chuan", "chuang", "chui", "chun", "chuo", "ci", "cong", "cou", "cu", "cuan", "cui", "cun", "cuo",
            "da", "dai", "dan", "dang", "dao", "de", "dei", "den", "deng", "di", "dia", "dian", "diao", "die", "ding", "diu", "dong", "dou", "du", "duan", "dui", "dun", "duo",
            "e", "ei", "en", "eng", "er",
            "fa", "fan", "fang", "fei", "fen", "feng", "fiao", "fo", "fou", "fu",
            "ga", "gai", "gan", "gang", "gao", "ge", "gei", "gen", "geng", "gong", "gou", "gu", "gua", "guai", "guan", "guang", "gui", "gun", "guo",
            "ha", "hai", "han", "hang", "hao", "he", "hei", "hen", "heng", "hm", "hng", "hong", "hou", "hu", "hua", "huai", "huan", "huang", "hui", "hun", "huo",
            "ji", "jia", "jian", "jiang", "jiao", "jie", "jin", "jing", "jiong", "jiu", "ju", "juan", "jue", "jun",
            "ka", "kai", "kan", "kang", "kao", "ke", "kei", "ken", "keng", "kong", "kou", "ku", "kua", "kuai", "kuan", "kuang", "kui", "kun", "kuo",
            "la", "lai", "lan", "lang", "lao", "le", "lei", "leng", "li", "lia", "lian", "liang", "liao", "lie", "lin", "ling", "liu", "lo", "long", "lou", "lu", "luan", "lun", "luo", "lv", "lve",
            "m", "ma", "mai", "man", "mang", "mao", "me", "mei", "men", "meng", "mi", "mian", "miao", "mie", "min", "ming", "miu", "mo", "mou", "mu",
            "n", "na", "nai", "nan", "nang", "nao", "ne", "nei", "nen", "neng", "ng", "ni", "nian", "niang", "niao", "nie", "nin", "ning", "niu", "nong", "nou", "nu", "nuan", "nun", "nuo", "nv", "nve",
            "o", "ou",
            "pa", "pai", "pan", "pang", "pao", "pei", "pen", "peng", "pi", "pian", "piao", "pie", "pin", "ping", "po", "pou", "pu",
            "qi", "qia", "qian", "qiang", "qiao", "qie", "qin", "qing", "qiong", "qiu", "qu", "quan", "que", "qun",
            "ran", "rang", "rao", "re", "ren", "reng", "ri", "rong", "rou", "ru", "rua", "ruan", "rui", "run", "ruo",
            "sa", "sai", "san", "sang", "sao", "se", "sen", "seng", "sha", "shai", "shan", "shang", "shao", "she", "shei", "shen", "sheng", "shi", "shou", "shu", "shua", "shuai", "shuan", "shuang", "shui", "shun", "shuo", "si", "song", "sou", "su", "suan", "sui", "sun", "suo",
            "ta", "tai", "tan", "tang", "tao", "te", "tei", "teng", "ti", "tian", "tiao", "tie", "ting", "tong", "tou", "tu", "tuan", "tui", "tun", "tuo",
            "wa", "wai", "wan", "wang", "wei", "wen", "weng", "wo", "wu",
            "xi", "xia", "xian", "xiang", "xiao", "xie", "xin", "xing", "xiong", "xiu", "xu", "xuan", "xue", "xun",
            "ya", "yan", "yang", "yao", "ye", "yi", "yin", "ying", "yo", "yong", "you", "yu", "yuan", "yue", "yun",
            "za", "zai", "zan", "zang", "zao", "ze", "zei", "zen", "zeng", "zha", "zhai", "zhan", "zhang", "zhao", "zhe", "zhei", "zhen", "zheng", "zhi", "zhong", "zhou", "zhu", "zhua", "zhuai", "zhuan", "zhuang", "zhui", "zhun", "zhuo", "zi", "zong", "zou", "zu", "zuan", "zui", "zun", "zuo"
        )
    }
}
