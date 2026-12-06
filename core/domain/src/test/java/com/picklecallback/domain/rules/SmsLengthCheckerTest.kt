package com.picklecallback.domain.rules

import com.picklecallback.model.DefaultTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SmsLengthCheckerTest {

    private lateinit var checker: SmsLengthChecker

    @Before
    fun setUp() {
        checker = SmsLengthChecker()
    }

    @Test
    fun `empty message reports 0 length and 0 segments`() {
        val info = checker.inspect("")
        assertEquals(0, info.length)
        assertEquals(70, info.maxSingleLength)
        assertFalse(info.isOverLimit)
        assertEquals(0, info.segmentCount)
    }

    @Test
    fun `default SMS template is 68 characters and fits in a single segment`() {
        val info = checker.inspect(DefaultTemplates.DEFAULT_SMS_TEMPLATE)
        assertEquals(68, info.length)
        assertEquals(70, info.maxSingleLength)
        assertFalse(info.isOverLimit)
        assertEquals(1, info.segmentCount)
    }

    @Test
    fun `single and multipart segment boundaries follow 70 and 67 char UCS-2 limits`() {
        val exact70 = checker.inspect("가".repeat(70))
        assertEquals(70, exact70.length)
        assertFalse(exact70.isOverLimit)
        assertEquals(1, exact70.segmentCount)

        val over71 = checker.inspect("가".repeat(71))
        assertEquals(71, over71.length)
        assertTrue(over71.isOverLimit)
        assertEquals(2, over71.segmentCount)

        val exact134 = checker.inspect("가".repeat(134))
        assertEquals(134, exact134.length)
        assertTrue(exact134.isOverLimit)
        assertEquals(2, exact134.segmentCount)

        val over135 = checker.inspect("가".repeat(135))
        assertEquals(135, over135.length)
        assertTrue(over135.isOverLimit)
        assertEquals(3, over135.segmentCount)
    }
}
