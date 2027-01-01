package com.myinputmethod.ime.ime.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymbolCatalogTest {

    @Test
    fun commonTabMaintainsPureLruOrderAndCapacity() {
        var common = SymbolCatalog.DEFAULT_COMMON_SYMBOLS
        assertEquals(SymbolCatalog.COMMON_LRU_CAPACITY, common.size)
        val tailBefore = common.last()

        // Tapping a brand-new emoji moves it to #0 and evicts the least-recently-used tail
        common = SymbolCatalog.promoteLru(common, "🚀")
        assertEquals("🚀", common.first())
        assertEquals(SymbolCatalog.COMMON_LRU_CAPACITY, common.size)
        assertFalse("Expected oldest tail item '$tailBefore' to be evicted", tailBefore in common)

        // Tapping an existing item moves it to #0 without duplicates
        common = SymbolCatalog.promoteLru(common, "。")
        assertEquals("。", common.first())
        assertEquals("🚀", common[1])
        assertEquals(1, common.count { it == "。" })
        assertEquals(SymbolCatalog.COMMON_LRU_CAPACITY, common.size)
        assertTrue(SymbolCatalog.buildCategories(common).first().id == SymbolCatalog.COMMON_ID)
    }
}
