package com.picklecallback.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PhoneNormalizerTest {

    private lateinit var normalizer: PhoneNormalizer

    @Before
    fun setUp() {
        normalizer = PhoneNormalizer()
    }

    @Test
    fun `normalize strips hyphens spaces parentheses and dots`() {
        assertEquals("01012345678", normalizer.normalize("010-1234-5678"))
        assertEquals("01012345678", normalizer.normalize("(010) 1234 5678"))
        assertEquals("01012345678", normalizer.normalize(" 010.1234.5678 "))
    }

    @Test
    fun `normalize converts +8210 and 8210 international prefixes to 010`() {
        assertEquals("01012345678", normalizer.normalize("+821012345678"))
        assertEquals("01012345678", normalizer.normalize("+82-10-1234-5678"))
        assertEquals("01012345678", normalizer.normalize("(+82) 10 1234 5678"))
        assertEquals("01012345678", normalizer.normalize("821012345678"))
        assertEquals("01012345678", normalizer.normalize("82-10-1234-5678"))
    }

    @Test
    fun `normalize converts +82010 and 82010 prefixes to 010`() {
        assertEquals("01012345678", normalizer.normalize("+82-010-1234-5678"))
        assertEquals("01012345678", normalizer.normalize("8201012345678"))
    }

    @Test
    fun `normalize keeps non-010 numbers without corrupting them`() {
        assertEquals("82212345678", normalizer.normalize("+82-2-1234-5678"))
        assertEquals("82101234", normalizer.normalize("8210-1234"))
        assertEquals("0212345678", normalizer.normalize("02-1234-5678"))
        assertEquals("", normalizer.normalize("  ---  "))
    }

    @Test
    fun `isKoreanMobile010 returns true only for exact 010 plus 8 digits`() {
        assertTrue(normalizer.isKoreanMobile010("01012345678"))
        assertTrue(normalizer.isKoreanMobile010("01000000000"))

        assertFalse(normalizer.isKoreanMobile010("01112345678"))
        assertFalse(normalizer.isKoreanMobile010("01612345678"))
        assertFalse(normalizer.isKoreanMobile010("07012345678"))
        assertFalse(normalizer.isKoreanMobile010("0212345678"))
        assertFalse(normalizer.isKoreanMobile010("15881234"))
        assertFalse(normalizer.isKoreanMobile010("0101234567"))
        assertFalse(normalizer.isKoreanMobile010("010123456789"))
        assertFalse(normalizer.isKoreanMobile010("010-1234-5678"))
        assertFalse(normalizer.isKoreanMobile010(""))
    }

    @Test
    fun `formatForDisplay formats standard 010 and preserves non-standard input`() {
        assertEquals("010-1234-5678", normalizer.formatForDisplay("01012345678"))
        assertEquals("010-1234-5678", normalizer.formatForDisplay("010-1234-5678"))
        assertEquals("0212345678", normalizer.formatForDisplay("0212345678"))
        assertEquals("15881234", normalizer.formatForDisplay("15881234"))
        assertEquals("", normalizer.formatForDisplay(""))
    }
}
