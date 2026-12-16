package com.omako.asmr

import com.omako.asmr.core.security.PinHasher
import com.omako.asmr.core.storage.FilenameSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SanitizerAndPinTest {

    @Test
    fun filenameSanitizerAndRjFormatting() {
        assertEquals("RJ012345", FilenameSanitizer.formatRjCode(12345L))
        assertEquals("RJ01234567", FilenameSanitizer.formatRjCode(1234567L))
        assertEquals("RJ01234567", FilenameSanitizer.formatRjCode(123L, "rj01234567"))

        val folder = FilenameSanitizer.workFolderName("RJ012345", "Title: With / Illegal * Chars?")
        assertFalse(folder.contains(':'))
        assertFalse(folder.contains('/'))
        assertFalse(folder.contains('*'))
        assertFalse(folder.contains('?'))
        assertTrue(folder.startsWith("[RJ012345] "))
    }

    @Test
    fun pinHashingUsesExpectedSaltedSha256() {
        val hash = PinHasher.hashPin("1234")
        assertEquals(64, hash.length)
        assertTrue(PinHasher.verifyPin("1234", hash))
        assertFalse(PinHasher.verifyPin("9999", hash))
        assertFalse(PinHasher.verifyPin("123", hash))
    }
}
