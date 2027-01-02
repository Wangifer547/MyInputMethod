package com.myinputmethod.ime.core.engine

import kotlin.math.ln

/**
 * Phase 2.5 full Chinese Shuangpin + Moqi/ZRM/Flypy Word-Internal Auxiliary Code Engine.
 *
 * Key capabilities:
 * 1. Instant support for any built-in or user-customized [ShuangpinScheme].
 * 2. Exact Moqi Ziranma word-internal single auxiliary code filtering:
 *    e.g. "形辅" matches xyfu, xypfu, xyfui, xypfui (and single chars match xyp / xypk / fui / fuif).
 * 3. Explicit manual syllable split delimiter (`'`) via the dynamic 分词 button (e.g. xi'an, xyp'fu).
 * 4. Gradual logarithmic + recency-decayed user frequency learning (prevents one-tap hijacking while
 *    smoothly promoting genuinely frequent words to the top).
 * 5. Viterbi DP sentence composition, partial selection, and long-press candidate deletion.
 */
class MoqiShuangpinEngine(
    private val dict: DictionaryRepository,
    private val userDict: UserDictStore = InMemoryUserDictStore(),
    initialScheme: ShuangpinScheme = BuiltinShuangpinSchemes.MOQI_ZIRANMA,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : InputEngine {

    private data class SyllableToken(
        val sp: String,
        val pinyins: Set<String>,
        val aux: String,
        val startIdx: Int,
        val endIdx: Int,
        val isIncomplete: Boolean = false
    )

    private data class SegPath(
        val tokens: List<SyllableToken>,
        val score: Double
    )

    override var activeScheme: ShuangpinScheme = initialScheme
        private set

    private var codec: ShuangpinCodec = ShuangpinCodec(initialScheme)

    private val rawBuffer = StringBuilder()
    /** Cursor offset inside [rawBuffer], strictly clamped in [0, rawBuffer.length] (never wraps). */
    private var rawCursor: Int = 0
    private val committedPrefixText = StringBuilder()
    private val committedPrefixPinyin = mutableListOf<String>()
    private var lastCandidates: List<CandidateItem> = emptyList()

    override fun setScheme(scheme: ShuangpinScheme) {
        activeScheme = scheme
        codec = ShuangpinCodec(scheme)
        clearState()
    }

    override fun onKey(ch: Char): EngineResult {
        val c = ch.lowercaseChar()
        val pos = rawCursor.coerceIn(0, rawBuffer.length)
        if (c == SPLIT_DELIMITER) {
            // Avoid leading, trailing-duplicate, or adjacent split delimiters
            if (pos == 0 || rawBuffer[pos - 1] == SPLIT_DELIMITER ||
                (pos < rawBuffer.length && rawBuffer[pos] == SPLIT_DELIMITER)
            ) {
                return computeResult()
            }
            rawBuffer.insert(pos, SPLIT_DELIMITER)
            rawCursor = pos + 1
            return computeResult()
        }
        rawBuffer.insert(pos, c)
        rawCursor = pos + 1
        return computeResult()
    }

    override fun onBackspace(): EngineResult {
        val pos = rawCursor.coerceIn(0, rawBuffer.length)
        if (pos > 0) {
            rawBuffer.deleteCharAt(pos - 1)
            rawCursor = pos - 1
        } else if (committedPrefixText.isNotEmpty()) {
            committedPrefixText.deleteCharAt(committedPrefixText.length - 1)
            if (committedPrefixPinyin.isNotEmpty()) {
                committedPrefixPinyin.removeAt(committedPrefixPinyin.lastIndex)
            }
        }
        return computeResult()
    }

    override fun onMoveCursor(delta: Int): EngineResult {
        if (rawBuffer.isEmpty() || delta == 0) return computeResult()
        // Strictly stop at 0 and rawBuffer.length — never wrap around
        rawCursor = (rawCursor + delta).coerceIn(0, rawBuffer.length)
        return computeResult()
    }

    override fun onSpace(): EngineResult {
        if (rawBuffer.isEmpty() && committedPrefixText.isEmpty()) return EngineResult()
        if (lastCandidates.isEmpty()) {
            val text = committedPrefixText.toString() + rawBuffer.toString().replace("'", "")
            clearState()
            return EngineResult(committedText = text)
        }
        return onSelectCandidate(0)
    }

    override fun onEnter(): EngineResult {
        val raw = committedPrefixText.toString() + rawBuffer.toString().replace("'", "")
        clearState()
        return EngineResult(committedText = raw)
    }

    override fun onSelectCandidate(index: Int): EngineResult {
        val cand = lastCandidates.getOrNull(index) ?: return computeResult()
        val consumed = cand.consumedChars.coerceIn(0, rawBuffer.length)

        committedPrefixText.append(cand.text)
        if (cand.pinyinKey.isNotEmpty()) {
            committedPrefixPinyin.add(cand.pinyinKey)
        }
        rawBuffer.delete(0, consumed)
        // Strip any leading split delimiter left after partial commit
        while (rawBuffer.isNotEmpty() && rawBuffer[0] == SPLIT_DELIMITER) {
            rawBuffer.deleteCharAt(0)
        }
        rawCursor = rawBuffer.length

        if (rawBuffer.isEmpty()) {
            val finalText = committedPrefixText.toString()
            val fullPinyin = committedPrefixPinyin.joinToString(" ").trim()
            if (fullPinyin.isNotEmpty() && finalText.any { it.code > 127 }) {
                userDict.recordCommit(finalText, fullPinyin, nowMs = clock())
            }
            clearState()
            return EngineResult(committedText = finalText)
        }
        return computeResult()
    }

    override fun onDeleteCandidate(index: Int): EngineResult {
        val cand = lastCandidates.getOrNull(index) ?: return computeResult()
        if (cand.pinyinKey.isNotEmpty()) {
            userDict.hideOrDelete(cand.text, cand.pinyinKey)
        }
        return computeResult()
    }

    override fun reset(): EngineResult {
        clearState()
        return EngineResult()
    }

    private fun clearState() {
        rawBuffer.clear()
        rawCursor = 0
        committedPrefixText.clear()
        committedPrefixPinyin.clear()
        lastCandidates = emptyList()
    }

    private fun computeResult(): EngineResult {
        val raw = rawBuffer.toString()
        if (raw.isEmpty() && committedPrefixText.isEmpty()) {
            lastCandidates = emptyList()
            return EngineResult()
        }
        if (raw.isEmpty()) {
            val text = committedPrefixText.toString()
            lastCandidates = listOf(CandidateItem(text = text, consumedChars = 0))
            return EngineResult(
                composingRaw = text,
                composingDisplay = text,
                candidates = lastCandidates
            )
        }

        val segmentations = segmentInput(raw)
        val candidates = buildCandidates(raw, segmentations)
        lastCandidates = candidates

        val bestSeg = segmentations.firstOrNull()?.tokens.orEmpty()
        val previewSuffix = if (bestSeg.isNotEmpty()) {
            bestSeg.joinToString("'") { tok ->
                val py = tok.pinyins.firstOrNull() ?: tok.sp
                if (tok.aux.isNotEmpty()) "$py[${tok.aux}]" else py
            }
        } else {
            raw
        }
        val rawWithCaret = if (rawCursor in 0 until raw.length) {
            raw.substring(0, rawCursor) + "│" + raw.substring(rawCursor)
        } else {
            raw
        }
        val display = buildString {
            if (committedPrefixText.isNotEmpty()) {
                append(committedPrefixText)
                append(" ")
            }
            append(rawWithCaret)
            if (previewSuffix != raw) {
                append("  ")
                append(previewSuffix)
            }
        }

        return EngineResult(
            composingRaw = committedPrefixText.toString() + raw,
            composingDisplay = display,
            candidates = candidates
        )
    }

    /**
     * Generates top-K valid Shuangpin (+ optional word-internal aux) segmentations of [raw],
     * respecting any manual `'` syllable split boundaries inserted by the user.
     */
    private fun segmentInput(raw: String): List<SegPath> {
        val n = raw.length
        val dp = Array(n + 1) { mutableListOf<SegPath>() }
        dp[0].add(SegPath(emptyList(), 0.0))

        val auxType = activeScheme.auxCodeType

        for (i in 0 until n) {
            val paths = dp[i]
            if (paths.isEmpty()) continue

            // Explicit manual split delimiter: advance across it without merging neighboring letters
            if (raw[i] == SPLIT_DELIMITER) {
                for (p in paths) {
                    dp[i + 1].add(SegPath(p.tokens, p.score + 0.2))
                }
                continue
            }

            // 1. Complete 2-char Shuangpin syllable (must not cross `'`)
            if (i + 2 <= n && raw[i + 1] != SPLIT_DELIMITER) {
                val sp2 = raw.substring(i, i + 2)
                val pinyins = codec.decodeSp(sp2)
                if (pinyins.isNotEmpty()) {
                    val tok = SyllableToken(sp2, pinyins, "", i, i + 2)
                    for (p in paths) {
                        dp[i + 2].add(SegPath(p.tokens + tok, p.score + 4.0))
                    }

                    // 2. Word-internal 1-char aux code (e.g. xyp, fui), must not cross `'`
                    if (auxType != AuxCodeType.NONE && i + 3 <= n && raw[i + 2] != SPLIT_DELIMITER) {
                        val aux1 = raw.substring(i + 2, i + 3)
                        if (dict.hasAnyCharWithAux(pinyins, aux1, auxType)) {
                            val tokAux1 = SyllableToken(sp2, pinyins, aux1, i, i + 3)
                            for (p in paths) {
                                dp[i + 3].add(SegPath(p.tokens + tokAux1, p.score + 4.8))
                            }
                        }
                    }

                    // 3. Full 2-char aux code (e.g. xypk, fuif) + optional Moqi single-char terminator ('o' or '/')
                    if (auxType != AuxCodeType.NONE &&
                        i + 4 <= n &&
                        raw[i + 2] != SPLIT_DELIMITER &&
                        raw[i + 3] != SPLIT_DELIMITER
                    ) {
                        val aux2 = raw.substring(i + 2, i + 4)
                        if (dict.hasAnyCharWithAux(pinyins, aux2, auxType)) {
                            val tokAux2 = SyllableToken(sp2, pinyins, aux2, i, i + 4)
                            for (p in paths) {
                                dp[i + 4].add(SegPath(p.tokens + tokAux2, p.score + 6.2))
                            }
                            if (i + 5 <= n && (raw[i + 4] == '/' || raw[i + 4] == 'o')) {
                                val tokAux2Forced = SyllableToken(sp2, pinyins, aux2, i, i + 5)
                                for (p in paths) {
                                    dp[i + 5].add(SegPath(p.tokens + tokAux2Forced, p.score + 9.0))
                                }
                            }
                        }
                    }
                }
            }

            // 4. Trailing single incomplete initial at end of buffer (or immediately before `'`)
            val isLastOrBeforeSplit = (i == n - 1) || (i + 1 < n && raw[i + 1] == SPLIT_DELIMITER)
            if (isLastOrBeforeSplit && codec.isValidInitialChar(raw[i])) {
                val pinyins = codec.pinyinsStartingWithSpPrefix(raw[i])
                val tok = SyllableToken(raw.substring(i, i + 1), pinyins, "", i, i + 1, isIncomplete = true)
                for (p in paths) {
                    dp[i + 1].add(SegPath(p.tokens + tok, p.score + 0.5))
                }
            }

            for (nextIdx in listOf(i + 1, i + 2, i + 3, i + 4, i + 5)) {
                if (nextIdx <= n && dp[nextIdx].size > MAX_SEG_BEAM) {
                    dp[nextIdx].sortByDescending { it.score }
                    dp[nextIdx].subList(MAX_SEG_BEAM, dp[nextIdx].size).clear()
                }
            }
        }

        val complete = dp[n]
        if (complete.isNotEmpty()) {
            return complete.map { path ->
                val dictBonus = estimateSegmentationFit(path.tokens)
                path.copy(score = path.score + dictBonus)
            }.sortedByDescending { it.score }.take(6)
        }

        for (len in n - 1 downTo 1) {
            if (dp[len].isNotEmpty()) {
                return dp[len].sortedByDescending { it.score }.take(4)
            }
        }
        return emptyList()
    }

    private fun estimateSegmentationFit(tokens: List<SyllableToken>): Double {
        if (tokens.isEmpty()) return 0.0
        val fullComplete = tokens.all { !it.isIncomplete }
        var bonus = if (fullComplete) 3.0 else 0.0

        if (fullComplete && tokens.size in 2..6) {
            val exactWords = lookupMultiCharWords(tokens)
            if (exactWords.isNotEmpty()) {
                bonus += 18.0 + exactWords.first().score
                bonus += tokens.count { it.aux.isNotEmpty() } * 4.5
            }
        } else if (fullComplete && tokens.size == 1 && tokens[0].aux.isNotEmpty()) {
            val chars = lookupSingleChars(tokens[0])
            if (chars.isNotEmpty()) {
                bonus += 14.0
            }
        }
        return bonus
    }

    private data class ScoredWord(
        val entry: WordEntry,
        val score: Double,
        val isUserWord: Boolean
    )

    private data class ScoredChar(
        val entry: CharEntry,
        val score: Double,
        val isUserWord: Boolean
    )

    private fun buildCandidates(raw: String, segmentations: List<SegPath>): List<CandidateItem> {
        val result = mutableListOf<CandidateItem>()
        val seenTexts = hashSetOf<String>()
        val auxType = activeScheme.auxCodeType

        fun addUnique(item: CandidateItem) {
            if (item.text.isNotEmpty() && seenTexts.add(item.text)) {
                result.add(item)
            }
        }

        data class ScoredCand(val item: CandidateItem, val score: Double)
        val exactFullWords = mutableListOf<ScoredCand>()

        // 1. Exact full-span multi-char words across top segmentations
        for (seg in segmentations) {
            val completeTokens = seg.tokens.filter { !it.isIncomplete }
            if (completeTokens.size in 2..8 && completeTokens.size == seg.tokens.size) {
                val consumed = completeTokens.last().endIdx
                val words = lookupMultiCharWords(completeTokens)
                val auxCount = completeTokens.count { it.aux.isNotEmpty() }
                val rawNoTrailingSplit = raw.trimEnd(SPLIT_DELIMITER).length
                for (w in words) {
                    val totalScore = w.score + auxCount * 6.0 +
                        if (consumed >= rawNoTrailingSplit) 20.0 else 0.0
                    exactFullWords.add(
                        ScoredCand(
                            item = CandidateItem(
                                text = w.entry.word,
                                consumedChars = consumed,
                                pinyinKey = w.entry.pinyin,
                                isUserWord = w.isUserWord
                            ),
                            score = totalScore
                        )
                    )
                }
            }
        }
        exactFullWords.sortByDescending { it.score }
        for (sc in exactFullWords.take(15)) {
            addUnique(sc.item)
        }

        // 2. Full-sentence Viterbi composition
        val bestSeg = segmentations.firstOrNull()
        if (bestSeg != null) {
            val completeTokens = bestSeg.tokens.filter { !it.isIncomplete }
            if (completeTokens.size >= 2) {
                val sentence = composeBestSentence(completeTokens)
                if (sentence != null) {
                    addUnique(sentence)
                }
            }

            // 3. Prefix multi-char words (enables partial selection on long inputs)
            val maxPrefixLen = minOf(completeTokens.size, 5)
            for (len in maxPrefixLen downTo 2) {
                val subTokens = completeTokens.subList(0, len)
                val consumed = subTokens.last().endIdx
                val words = lookupMultiCharWords(subTokens)
                for (w in words.take(6)) {
                    addUnique(
                        CandidateItem(
                            text = w.entry.word,
                            consumedChars = consumed,
                            pinyinKey = w.entry.pinyin,
                            isUserWord = w.isUserWord
                        )
                    )
                }
            }

            // 4. Single-character matches for the first token
            val firstTokens = segmentations.mapNotNull { it.tokens.firstOrNull() }
                .distinctBy { "${it.sp}:${it.aux}:${it.endIdx}" }

            val singleCands = mutableListOf<ScoredCand>()
            val rawNoTrailingSplit = raw.trimEnd(SPLIT_DELIMITER).length
            for (tok in firstTokens) {
                if (tok.isIncomplete) {
                    val chars = tok.pinyins.flatMap { dict.getChars(it).take(3) }
                        .sortedByDescending { it.freq }
                        .take(12)
                    for (c in chars) {
                        val hint = dict.primaryAuxHint(c.ch, auxType)
                        singleCands.add(
                            ScoredCand(
                                CandidateItem(
                                    text = c.ch.toString(),
                                    consumedChars = tok.endIdx,
                                    pinyinKey = c.pinyin,
                                    auxHint = hint
                                ),
                                score = ln((c.freq + 1).toDouble())
                            )
                        )
                    }
                } else {
                    val chars = lookupSingleChars(tok)
                    for (sc in chars.take(25)) {
                        val c = sc.entry
                        val hint = dict.primaryAuxHint(c.ch, auxType)
                        val exactBonus = if (tok.endIdx >= rawNoTrailingSplit) 15.0 else 0.0
                        val auxBonus = tok.aux.length * 8.0
                        singleCands.add(
                            ScoredCand(
                                CandidateItem(
                                    text = c.ch.toString(),
                                    consumedChars = tok.endIdx,
                                    pinyinKey = c.pinyin,
                                    auxHint = hint,
                                    isUserWord = sc.isUserWord
                                ),
                                score = sc.score + exactBonus + auxBonus
                            )
                        )
                    }
                }
            }
            singleCands.sortByDescending { it.score }
            for (sc in singleCands.take(30)) {
                addUnique(sc.item)
            }
        }

        val cleanRaw = raw.replace("'", "")
        addUnique(CandidateItem(text = cleanRaw, consumedChars = raw.length))
        return result.take(MAX_CANDIDATES)
    }

    private fun lookupMultiCharWords(tokens: List<SyllableToken>): List<ScoredWord> {
        val auxType = activeScheme.auxCodeType
        val now = clock()
        val pyCombos = expandPinyinCombos(tokens, maxCombos = 16)
        val byWord = linkedMapOf<String, ScoredWord>()

        for (pyKey in pyCombos) {
            // Static + downloaded extra dictionary words
            for (entry in dict.getWords(pyKey)) {
                if (userDict.isHidden(entry.word, entry.pinyin)) continue
                if (entry.word.length != tokens.size) continue
                if (!matchesWordAux(entry.word, tokens, auxType)) continue
                val userBonus = userDict.computeLogBonus(entry.word, entry.pinyin, now)
                val totalScore = ln((entry.freq.coerceAtLeast(1) + 1).toDouble()) + userBonus
                val prev = byWord[entry.word]
                if (prev == null || totalScore > prev.score) {
                    byWord[entry.word] = ScoredWord(entry, totalScore, isUserWord = userBonus > 0.0)
                }
            }

            // User-learned custom phrases not in static dictionary
            for (uStats in userDict.getUserWords(pyKey)) {
                if (uStats.word in byWord) continue
                if (uStats.word.length != tokens.size) continue
                if (!matchesWordAux(uStats.word, tokens, auxType)) continue
                val userBonus = userDict.computeLogBonus(uStats.word, pyKey, now)
                val totalScore = ln((UserDictStore.CUSTOM_PHRASE_BASE_FREQ + 1).toDouble()) + userBonus
                byWord[uStats.word] = ScoredWord(
                    entry = WordEntry(uStats.word, pyKey, UserDictStore.CUSTOM_PHRASE_BASE_FREQ),
                    score = totalScore,
                    isUserWord = true
                )
            }
        }

        return byWord.values.sortedByDescending { it.score }
    }

    private fun lookupSingleChars(token: SyllableToken): List<ScoredChar> {
        val auxType = activeScheme.auxCodeType
        val now = clock()
        val list = mutableListOf<ScoredChar>()
        for (py in token.pinyins) {
            for (c in dict.getChars(py)) {
                val chStr = c.ch.toString()
                if (userDict.isHidden(chStr, c.pinyin)) continue
                if (token.aux.isNotEmpty() && !dict.matchesCharAux(c.ch, token.aux, auxType)) continue
                val userBonus = userDict.computeLogBonus(chStr, c.pinyin, now)
                val totalScore = ln((c.freq.coerceAtLeast(1) + 1).toDouble()) + userBonus
                list.add(ScoredChar(c, totalScore, isUserWord = userBonus > 0.0))
            }
        }
        list.sortByDescending { it.score }
        return list
    }

    private fun matchesWordAux(word: String, tokens: List<SyllableToken>, auxType: AuxCodeType): Boolean {
        if (auxType == AuxCodeType.NONE) return true
        for (i in tokens.indices) {
            val aux = tokens[i].aux
            if (aux.isNotEmpty() && !dict.matchesCharAux(word[i], aux, auxType)) {
                return false
            }
        }
        return true
    }

    private fun composeBestSentence(tokens: List<SyllableToken>): CandidateItem? {
        val m = tokens.size
        data class Node(val text: String, val pinyins: List<String>, val score: Double)

        val dp = arrayOfNulls<Node>(m + 1)
        dp[0] = Node("", emptyList(), 0.0)

        for (i in 0 until m) {
            val cur = dp[i] ?: continue
            val maxSpan = minOf(6, m - i)
            for (span in 1..maxSpan) {
                val sub = tokens.subList(i, i + span)
                val (bestText, bestPy, segScore) = if (span == 1) {
                    val bestChar = lookupSingleChars(sub[0]).firstOrNull() ?: continue
                    Triple(bestChar.entry.ch.toString(), bestChar.entry.pinyin, bestChar.score)
                } else {
                    val bestWord = lookupMultiCharWords(sub).firstOrNull() ?: continue
                    Triple(bestWord.entry.word, bestWord.entry.pinyin, bestWord.score + span * 5.5)
                }

                val candidateScore = cur.score + segScore
                val existing = dp[i + span]
                if (existing == null || candidateScore > existing.score) {
                    dp[i + span] = Node(cur.text + bestText, cur.pinyins + bestPy, candidateScore)
                }
            }
        }

        val finalNode = dp[m] ?: return null
        if (finalNode.text.isEmpty()) return null
        return CandidateItem(
            text = finalNode.text,
            consumedChars = tokens.last().endIdx,
            pinyinKey = finalNode.pinyins.joinToString(" ")
        )
    }

    private fun expandPinyinCombos(tokens: List<SyllableToken>, maxCombos: Int): List<String> {
        var acc = listOf("")
        for (tok in tokens) {
            val next = mutableListOf<String>()
            for (prefix in acc) {
                for (py in tok.pinyins) {
                    next.add(if (prefix.isEmpty()) py else "$prefix $py")
                    if (next.size >= maxCombos) break
                }
                if (next.size >= maxCombos) break
            }
            acc = next
            if (acc.isEmpty()) break
        }
        return acc
    }

    companion object {
        const val SPLIT_DELIMITER = '\''
        private const val MAX_SEG_BEAM = 10
        private const val MAX_CANDIDATES = 40
    }
}
