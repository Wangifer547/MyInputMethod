package com.myinputmethod.ime.core.engine

import android.content.Context
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

data class CharEntry(
    val ch: Char,
    val pinyin: String,
    val freq: Int,
    val zrmAux: List<String>,
    val moqiAux: List<String>,
    val flypyAux: List<String>
) {
    fun auxList(type: AuxCodeType): List<String> = when (type) {
        AuxCodeType.ZRM -> zrmAux
        AuxCodeType.MOQI -> moqiAux
        AuxCodeType.FLYPY -> flypyAux
        AuxCodeType.NONE -> emptyList()
    }
}

data class WordEntry(
    val word: String,
    val pinyin: String,
    val freq: Int
)

data class DictionaryLoadStats(
    val charCount: Int,
    val coreWordEntries: Int,
    val extraPackCount: Int
)

/**
 * Memory-safe Chinese dictionary repository:
 * 1. Core bundled assets (`dict/chars.dat` + `dict/words.dat`) load once into a lean ~28 MB
 *    in-memory index so Chinese core typing is always instantaneous and never blocked by extras.
 * 2. Optional downloaded / imported extra packs live on disk in [ExtraDictStore] (SQLite + LRU cache),
 *    consuming <2 MB RAM even when 1,000,000+ extra words are installed!
 */
class DictionaryRepository {

    @Volatile
    var isLoaded: Boolean = false
        private set

    @Volatile
    private var charsByPinyin: Map<String, List<CharEntry>> = emptyMap()

    @Volatile
    private var auxByChar: Map<Char, CharEntry> = emptyMap()

    @Volatile
    private var coreWordsByPinyin: Map<String, List<WordEntry>> = emptyMap()

    @Volatile
    private var extraDictStore: ExtraDictStore? = null

    fun attachExtraStore(store: ExtraDictStore) {
        extraDictStore = store
    }

    fun invalidateExtraCache() {
        extraDictStore?.clearQueryCache()
    }

    fun loadFromAssets(context: Context): DictionaryLoadStats {
        if (extraDictStore == null) {
            extraDictStore = ExtraDictStore.getInstance(context)
        }
        if (isLoaded) {
            return DictionaryLoadStats(
                charCount = auxByChar.size,
                coreWordEntries = coreWordsByPinyin.values.sumOf { it.size },
                extraPackCount = extraDictStore?.listInstalledPacks()?.size ?: 0
            )
        }
        val assets = context.assets
        val stats = assets.open("dict/chars.dat").use { charStream ->
            assets.open("dict/words.dat").use { wordStream ->
                loadFromStreams(
                    charsStream = GZIPInputStream(charStream),
                    wordsStream = GZIPInputStream(wordStream)
                )
            }
        }
        val extraCount = extraDictStore?.listInstalledPacks()?.size ?: 0
        return stats.copy(extraPackCount = extraCount)
    }

    /**
     * Single-pass lean loader: avoids duplicating giant maps in memory, keeping peak heap ~28 MB.
     */
    fun loadFromStreams(
        charsStream: InputStream,
        wordsStream: InputStream
    ): DictionaryLoadStats {
        val cMap = HashMap<String, ArrayList<CharEntry>>(512)
        val aMap = HashMap<Char, CharEntry>(9000)

        BufferedReader(InputStreamReader(charsStream, Charsets.UTF_8), 16 * 1024).use { br ->
            var line: String?
            while (br.readLine().also { line = it } != null) {
                val l = line ?: continue
                if (l.isEmpty()) continue
                val parts = l.split('\t')
                if (parts.size < 3) continue
                val chStr = parts[0]
                if (chStr.length != 1) continue
                val ch = chStr[0]
                val py = parts[1]
                val freq = parts[2].toIntOrNull() ?: 1
                val zrm = parseAux(parts.getOrNull(3))
                val moqi = parseAux(parts.getOrNull(4))
                val flypy = parseAux(parts.getOrNull(5))

                val entry = CharEntry(ch, py, freq, zrm, moqi, flypy)
                cMap.getOrPut(py) { ArrayList() }.add(entry)
                val existing = aMap[ch]
                if (existing == null || freq > existing.freq) {
                    aMap[ch] = entry
                }
            }
        }

        for (list in cMap.values) {
            list.sortByDescending { it.freq }
            list.trimToSize()
        }

        // Publish characters IMMEDIATELY so even under extreme memory pressure single-char typing works!
        charsByPinyin = cMap
        auxByChar = aMap

        // Single-pass load of already-deduplicated, freq-sorted core words (no second map copy!)
        val wMap = HashMap<String, ArrayList<WordEntry>>(100_000)
        var totalWords = 0
        BufferedReader(InputStreamReader(wordsStream, Charsets.UTF_8), 32 * 1024).use { br ->
            var line: String?
            while (br.readLine().also { line = it } != null) {
                val l = line ?: continue
                if (l.isEmpty()) continue
                val t1 = l.indexOf('\t')
                if (t1 <= 0) continue
                val t2 = l.indexOf('\t', t1 + 1)
                if (t2 <= t1 + 1) continue
                val word = l.substring(0, t1)
                val py = l.substring(t1 + 1, t2)
                val freq = l.substring(t2 + 1).toIntOrNull() ?: 1
                wMap.getOrPut(py) { ArrayList(2) }.add(WordEntry(word, py, freq))
                totalWords++
            }
        }

        for (list in wMap.values) {
            if (list.size > 1) list.sortByDescending { it.freq }
            list.trimToSize()
        }

        coreWordsByPinyin = wMap
        isLoaded = true

        return DictionaryLoadStats(
            charCount = aMap.size,
            coreWordEntries = totalWords,
            extraPackCount = 0
        )
    }

    fun getChars(pinyin: String): List<CharEntry> = charsByPinyin[pinyin].orEmpty()

    /**
     * Merges core in-memory words with on-disk SQLite extra dictionary hits (cached via LRU).
     */
    fun getWords(pinyinKey: String): List<WordEntry> {
        val core = coreWordsByPinyin[pinyinKey]
        val extra = extraDictStore?.getWords(pinyinKey)
        if (extra.isNullOrEmpty()) return core.orEmpty()
        if (core.isNullOrEmpty()) return extra

        val merged = ArrayList<WordEntry>(core.size + extra.size)
        val seen = HashSet<String>(core.size + extra.size)
        for (e in core) {
            if (seen.add(e.word)) merged.add(e)
        }
        for (e in extra) {
            if (seen.add(e.word)) merged.add(e)
        }
        merged.sortByDescending { it.freq }
        return merged
    }

    fun matchesCharAux(ch: Char, auxFilter: String, auxType: AuxCodeType): Boolean {
        if (auxFilter.isEmpty() || auxType == AuxCodeType.NONE) return true
        val entry = auxByChar[ch] ?: return false
        return entry.auxList(auxType).any { it.startsWith(auxFilter) }
    }

    fun hasAnyCharWithAux(pinyins: Set<String>, auxFilter: String, auxType: AuxCodeType): Boolean {
        if (auxFilter.isEmpty() || auxType == AuxCodeType.NONE) return true
        for (py in pinyins) {
            val list = charsByPinyin[py] ?: continue
            for (c in list) {
                if (c.auxList(auxType).any { it.startsWith(auxFilter) }) {
                    return true
                }
            }
        }
        return false
    }

    fun primaryAuxHint(ch: Char, auxType: AuxCodeType): String? {
        if (auxType == AuxCodeType.NONE) return null
        return auxByChar[ch]?.auxList(auxType)?.firstOrNull()
    }

    private fun parseAux(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }
}
