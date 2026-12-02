package com.bitchat.android.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandleRulesTest {

    @Test
    fun `owner reference handle is valid`() {
        // Pobitra's own Keet handle — the shape the rules were locked around.
        assertTrue(HandleRules.isValid("itspobitra6"))
        assertNull(HandleRules.errorFor("itspobitra6"))
    }

    @Test
    fun `normalize strips at sign space and case`() {
        assertEquals("pobitra6", HandleRules.normalize("  @Pobitra6 "))
        assertEquals("pobitra6", HandleRules.normalize("pobitra6"))
    }

    @Test
    fun `too short and empty are rejected`() {
        assertEquals(HandleRules.Error.EMPTY, HandleRules.errorFor(""))
        assertEquals(HandleRules.Error.EMPTY, HandleRules.errorFor("   "))
        assertEquals(HandleRules.Error.TOO_SHORT, HandleRules.errorFor("ab"))
        assertEquals(HandleRules.Error.TOO_SHORT, HandleRules.errorFor("a1"))
    }

    @Test
    fun `a letter and a number are both required`() {
        assertEquals(HandleRules.Error.NO_NUMBER, HandleRules.errorFor("pobitra"))
        assertEquals(HandleRules.Error.NO_LETTER, HandleRules.errorFor("123456"))
        assertEquals(HandleRules.Error.NO_LETTER, HandleRules.errorFor("___1"))
    }

    @Test
    fun `only letters digits and underscore are allowed`() {
        assertEquals(HandleRules.Error.INVALID_CHARACTERS, HandleRules.errorFor("pobitra-6"))
        assertEquals(HandleRules.Error.INVALID_CHARACTERS, HandleRules.errorFor("pobitra 6"))
        assertEquals(HandleRules.Error.INVALID_CHARACTERS, HandleRules.errorFor("pobitra.6"))
        assertTrue(HandleRules.isValid("pobitra_6"))
    }

    @Test
    fun `too long is rejected`() {
        assertEquals(HandleRules.Error.TOO_LONG, HandleRules.errorFor("a".repeat(24) + "1"))
        assertTrue(HandleRules.isValid("a".repeat(23) + "1"))
    }

    @Test
    fun `variants append digits directly to the stem`() {
        val variants = HandleRules.suggestVariants("pobitra")
        assertEquals(listOf("pobitra1", "pobitra2", "pobitra3", "pobitra4", "pobitra5"), variants)
        assertTrue(variants.all { HandleRules.isValid(it) })
    }

    @Test
    fun `variants skip taken handles and the input itself`() {
        val variants = HandleRules.suggestVariants(
            "pobitra6",
            taken = setOf("pobitra1", "pobitra2")
        )
        assertFalse(variants.contains("pobitra6"))
        assertFalse(variants.contains("pobitra1"))
        assertFalse(variants.contains("pobitra2"))
        assertEquals("pobitra3", variants.first())
    }

    @Test
    fun `variants of a digit-only or empty stem are empty`() {
        assertTrue(HandleRules.suggestVariants("123").isEmpty())
        assertTrue(HandleRules.suggestVariants("").isEmpty())
    }

    @Test
    fun `variants respect the requested count`() {
        assertEquals(3, HandleRules.suggestVariants("mina", count = 3).size)
        assertTrue(HandleRules.suggestVariants("mina", count = 0).isEmpty())
    }
}
