package com.picklecallback.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest

class PhoneHasherTest {

    private lateinit var hasher: PhoneHasher

    @Before
    fun setUp() {
        hasher = PhoneHasher()
    }

    @Test
    fun `hash matches SHA-256 of salt colon normalizedNumber in lowercase hex`() {
        val salt = "test-salt-123"
        val number = "01012345678"
        val actual = hasher.hash(salt, number)

        val expected = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$number".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertEquals(64, actual.length)
        assertTrue(Regex("^[0-9a-f]{64}$").matches(actual))
        assertEquals(expected, actual)
        assertFalse(actual.contains(number))
    }

    @Test
    fun `hash is deterministic and sensitive to salt and number`() {
        val h1 = hasher.hash("salt-a", "01012345678")
        val h2 = hasher.hash("salt-a", "01012345678")
        val hDifferentSalt = hasher.hash("salt-b", "01012345678")
        val hDifferentNumber = hasher.hash("salt-a", "01087654321")

        assertEquals(h1, h2)
        assertNotEquals(h1, hDifferentSalt)
        assertNotEquals(h1, hDifferentNumber)
    }
}
