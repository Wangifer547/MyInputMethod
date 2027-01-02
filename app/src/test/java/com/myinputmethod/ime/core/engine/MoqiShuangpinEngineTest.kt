package com.myinputmethod.ime.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.util.zip.GZIPInputStream

class MoqiShuangpinEngineTest {

    companion object {
        private val repo = DictionaryRepository()

        @JvmStatic
        @BeforeClass
        fun loadRealCompiledAssets() {
            val baseDirs = listOf(
                File("src/main/assets/dict"),
                File("app/src/main/assets/dict")
            )
            val dictDir = baseDirs.first { File(it, "chars.dat").exists() }
            GZIPInputStream(FileInputStream(File(dictDir, "chars.dat"))).use { chars ->
                GZIPInputStream(FileInputStream(File(dictDir, "words.dat"))).use { words ->
                    repo.loadFromStreams(chars, words)
                }
            }
        }
    }

    @Test
    fun moqiZiranmaMatchesAllFourWordInternalSingleAuxFormsForXingFu() {
        val pureEngine = MoqiShuangpinEngine(repo, InMemoryUserDictStore(), BuiltinShuangpinSchemes.MOQI_ZIRANMA)
        val pureRes = type(pureEngine, "xyfu")
        val pureTexts = pureRes.candidates.map { it.text }
        assertTrue("Expected 形辅 in xyfu candidates: $pureTexts", "形辅" in pureTexts)
        assertTrue("Expected 幸福 in xyfu candidates: $pureTexts", "幸福" in pureTexts)

        for (code in listOf("xypfu", "xyfui", "xypfui")) {
            val engine = MoqiShuangpinEngine(repo, InMemoryUserDictStore(), BuiltinShuangpinSchemes.MOQI_ZIRANMA)
            val res = type(engine, code)
            assertEquals("Expected 形辅 as #1 for $code, got ${res.candidates.take(5)}", "形辅", res.candidates.firstOrNull()?.text)
            assertTrue("Expected 幸福 filtered out for $code", res.candidates.none { it.text == "幸福" })
        }
    }

    @Test
    fun singleCharTwoLetterAuxPinpointsCharacter() {
        val engine = MoqiShuangpinEngine(repo, InMemoryUserDictStore(), BuiltinShuangpinSchemes.MOQI_ZIRANMA)
        val xingRes = type(engine, "xypk")
        assertEquals("形", xingRes.candidates.firstOrNull()?.text)

        engine.reset()
        // fuif matches both 2-char word "浮沉" (fu'chen) and single char "辅" (fu + aux if)
        val fuRes = type(engine, "fuif")
        assertTrue("Expected 辅 in fuif candidates: ${fuRes.candidates.take(5)}", fuRes.candidates.any { it.text == "辅" })

        engine.reset()
        // Official Moqi single-char terminator 'o' forces "辅" to #1 even when colliding with 2-char words!
        val fuForcedRes = type(engine, "fuifo")
        assertEquals("辅", fuForcedRes.candidates.firstOrNull()?.text)
    }

    @Test
    fun manualSplitDelimiterDisambiguatesSyllablesAndAux() {
        val engine = MoqiShuangpinEngine(repo, InMemoryUserDictStore(), BuiltinShuangpinSchemes.MOQI_ZIRANMA)
        // xi'an -> 西安 (explicit split avoids confusion with single syllables)
        val xianRes = type(engine, "xi'an")
        assertTrue("Expected 西安 for xi'an, got ${xianRes.candidates.take(5)}", xianRes.candidates.any { it.text == "西安" })

        engine.reset()
        // xyp'fu -> 形辅 (explicit split after first char's aux code)
        val xingfuRes = type(engine, "xyp'fu")
        assertEquals("形辅", xingfuRes.candidates.firstOrNull()?.text)
    }

    @Test
    fun gradualUserLearningDoesNotHijackOnSingleTapButPromotesFrequentWords() {
        var fakeNow = 1_700_000_000_000L
        val userDict = InMemoryUserDictStore()
        val engine = MoqiShuangpinEngine(
            dict = repo,
            userDict = userDict,
            initialScheme = BuiltinShuangpinSchemes.MOQI_ZIRANMA,
            clock = { fakeNow }
        )

        // Initially 幸福 outranks 形辅 on pure xyfu
        val before = type(engine, "xyfu")
        assertEquals("幸福", before.candidates.firstOrNull()?.text)
        val idx1 = before.candidates.indexOfFirst { it.text == "形辅" }
        assertTrue(idx1 > 0)

        // Commit 形辅 ONCE -> should NOT immediately hijack #1 from high-frequency 幸福!
        engine.onSelectCandidate(idx1)
        val afterOne = type(engine, "xyfu")
        assertEquals("Single tap should not hijack #1 from high-freq 幸福", "幸福", afterOne.candidates.firstOrNull()?.text)

        // Commit 形辅 repeatedly (total 5 times) -> smoothly rises to #1!
        engine.reset()
        repeat(4) {
            val r = type(engine, "xyfu")
            val i = r.candidates.indexOfFirst { it.text == "形辅" }
            engine.onSelectCandidate(i)
        }
        val afterFive = type(engine, "xyfu")
        assertEquals("Frequent word should reach #1 after repeated use", "形辅", afterFive.candidates.firstOrNull()?.text)

        // Long-press deletion removes candidate immediately
        val afterDelete = engine.onDeleteCandidate(0)
        assertNotEquals("形辅", afterDelete.candidates.firstOrNull()?.text)

        // Verify recency decay reduces bonus over 28 days
        val freshBonus = userDict.computeLogBonus("测试词", "ce shi ci", fakeNow)
        userDict.recordCommit("测试词", "ce shi ci", fakeNow)
        val bonusDay0 = userDict.computeLogBonus("测试词", "ce shi ci", fakeNow)
        val bonusDay28 = userDict.computeLogBonus("测试词", "ce shi ci", fakeNow + 28L * 86_400_000L)
        assertEquals(0.0, freshBonus, 0.001)
        assertTrue("Expected decay after 28 days: day0=$bonusDay0, day28=$bonusDay28", bonusDay28 < bonusDay0)
    }

    @Test
    fun xiaoheAndZeroInitialRulesWorkCorrectly() {
        val engine = MoqiShuangpinEngine(repo, InMemoryUserDictStore(), BuiltinShuangpinSchemes.XIAOHE)
        val res = type(engine, "ulpb")
        assertTrue("Expected 双拼 for Xiaohe ulpb, got ${res.candidates.take(5)}", res.candidates.any { it.text == "双拼" })

        val zrmCodec = ShuangpinCodec(BuiltinShuangpinSchemes.ZIRANMA)
        assertTrue("an" in zrmCodec.decodeSp("an"))
        assertTrue("ang" in zrmCodec.decodeSp("ah"))
        assertTrue("a" in zrmCodec.decodeSp("aa"))

        val msCodec = ShuangpinCodec(BuiltinShuangpinSchemes.MICROSOFT)
        assertTrue("an" in msCodec.decodeSp("oj"))
        assertTrue("ang" in msCodec.decodeSp("oh"))
        assertTrue("a" in msCodec.decodeSp("oa"))
    }

    @Test
    fun backspacingPreeditAndPartialPrefixToEmptyNeverCommitsResidue() {
        val engine = MoqiShuangpinEngine(repo, InMemoryUserDictStore(), BuiltinShuangpinSchemes.MOQI_ZIRANMA)

        // Case 1: Type 1 letter and backspace -> must produce empty composingRaw & null committedText
        engine.onKey('x')
        val afterDel1 = engine.onBackspace()
        assertEquals("", afterDel1.composingRaw)
        assertEquals(null, afterDel1.committedText)

        // Case 2: Type 4 chars (xyfu), select single char prefix '形', then backspace all remaining + prefix
        val res = type(engine, "xyfu")
        val singleIdx = res.candidates.indexOfFirst { it.text == "形" && it.consumedChars == 2 }
        assertTrue("Expected partial single char 形 in candidates", singleIdx >= 0)
        val afterPartial = engine.onSelectCandidate(singleIdx)
        assertEquals(null, afterPartial.committedText)
        assertEquals("形fu", afterPartial.composingRaw)

        // Delete 'u', 'f', then '形'
        engine.onBackspace()
        engine.onBackspace()
        val afterAllDeleted = engine.onBackspace()
        assertEquals("", afterAllDeleted.composingRaw)
        assertEquals(null, afterAllDeleted.committedText)
    }

    @Test
    fun preeditCursorMovesWithoutWrappingAndEditsAtCursor() {
        val engine = MoqiShuangpinEngine(repo, InMemoryUserDictStore(), BuiltinShuangpinSchemes.MOQI_ZIRANMA)
        type(engine, "xyfu")

        // Move left by 2 -> cursor between xy and fu ("xy│fu")
        val mid = engine.onMoveCursor(-2)
        assertTrue("Expected visible caret in composingDisplay: ${mid.composingDisplay}", mid.composingDisplay.contains("xy│fu"))

        // Insert Moqi aux 'p' right at cursor -> becomes "xypfu" -> "形辅" jumps to #1!
        val afterInsert = engine.onKey('p')
        assertEquals("xypfu", afterInsert.composingRaw)
        assertEquals("形辅", afterInsert.candidates.firstOrNull()?.text)

        // Clamp strictly at left boundary (0) — never wrap around to the end!
        val atStart = engine.onMoveCursor(-99)
        assertTrue(atStart.composingDisplay.startsWith("│xypfu"))
        // Backspace at 0 does not delete trailing 'u'
        val stillIntact = engine.onBackspace()
        assertEquals("xypfu", stillIntact.composingRaw)

        // Clamp strictly at right boundary (length) — never wrap around to 0!
        val atEnd = engine.onMoveCursor(99)
        assertTrue(!atEnd.composingDisplay.contains("│"))
        val delLast = engine.onBackspace()
        assertEquals("xypf", delLast.composingRaw)
    }

    private fun type(engine: InputEngine, keys: String): EngineResult {
        var res = EngineResult()
        for (c in keys) {
            res = engine.onKey(c)
        }
        return res
    }
}
