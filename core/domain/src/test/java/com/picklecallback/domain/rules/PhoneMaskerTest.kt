package com.picklecallback.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PhoneMaskerTest {

    private lateinit var masker: PhoneMasker

    @Before
    fun setUp() {
        masker = PhoneMasker()
    }

    @Test
    fun `mask formats standard 010 number as 010-xxxx-5678`() {
        assertEquals("010-****-5678", masker.mask("01012345678"))
        assertEquals("010-****-5678", masker.mask("010-1234-5678"))
    }

    @Test
    fun `mask safely handles landlines and representative numbers`() {
        assertEquals("02-****-5678", masker.mask("0212345678"))
        assertEquals("02-***-4567", masker.mask("021234567"))
        assertEquals("031-***-4567", masker.mask("0311234567"))
        assertEquals("15****34", masker.mask("15881234"))
    }

    @Test
    fun `mask safely handles short international and empty inputs`() {
        assertEquals("****", masker.mask(""))
        assertEquals("****", masker.mask("   "))
        assertEquals("****", masker.mask("---"))
        assertEquals("*", masker.mask("1"))
        assertEquals("**", masker.mask("12"))
        assertEquals("1*9", masker.mask("119"))
        assertEquals("1**4", masker.mask("1234"))
        assertEquals("12*45", masker.mask("12345"))
        assertEquals("821-****-5678", masker.mask("821012345678"))
    }

    @Test
    fun `mask never returns raw digits unmodified`() {
        val samples = listOf("1", "12", "114", "1588", "15881234", "0212345678", "01012345678")
        for (sample in samples) {
            val masked = masker.mask(sample)
            assertTrue("Expected '*' in masked output for $sample, got $masked", masked.contains('*'))
            assertNotEquals(sample, masked)
        }
    }
}
