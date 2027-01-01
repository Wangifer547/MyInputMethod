package com.myinputmethod.ime.core.dict

import com.myinputmethod.ime.core.engine.WordEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class DictPackManagerTest {

    @Test
    fun streamParserHandlesBothRimeIceAndMoqiAuxFormatsWithZeroRegex() {
        val sampleYaml = """
            # Rime dictionary
            ---
            name: test_dict
            version: "1.0"
            ...
            # comment line
            形辅	xing;kp;kp;pk;uu fu;if;if;if;th	500
            编程语言	bian cheng yu yan	1200
            WiFi密码	wi fi mi ma	100
            单	dan	999
            红米手机	hong mi shou ji
        """.trimIndent()

        val parsed = mutableListOf<WordEntry>()
        DictPackManager.streamParseRimeDict(
            ByteArrayInputStream(sampleYaml.toByteArray(Charsets.UTF_8))
        ) { w, py, f ->
            parsed.add(WordEntry(w, py, f))
        }

        assertEquals(3, parsed.size)
        assertEquals(WordEntry("形辅", "xing fu", 500), parsed[0])
        assertEquals(WordEntry("编程语言", "bian cheng yu yan", 1200), parsed[1])
        assertEquals(WordEntry("红米手机", "hong mi shou ji", 50), parsed[2])
    }
}
