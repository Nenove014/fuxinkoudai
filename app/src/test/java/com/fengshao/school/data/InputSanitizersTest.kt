package com.fengshao.school.data

import com.fengshao.school.data.local.InputSanitizers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputSanitizersTest {

    @Test
    fun amount_sanitize_handles_leading_and_trailing_dot() {
        assertEquals("0.5", InputSanitizers.sanitizeAmount(".5"))
        assertEquals("10.", InputSanitizers.sanitizeAmount("10."))
        assertEquals("10.55", InputSanitizers.sanitizeAmount("10.555"))
        assertEquals("1.23", InputSanitizers.sanitizeAmount("1.2.3"))
        assertEquals("123456", InputSanitizers.sanitizeAmount("12345678"))
        assertEquals("0.", InputSanitizers.sanitizeAmount("."))
    }

    @Test
    fun amount_validate_rejects_malformed_forms() {
        assertTrue(InputSanitizers.isValidAmount("10"))
        assertTrue(InputSanitizers.isValidAmount("10.5"))
        assertTrue(InputSanitizers.isValidAmount("10.55"))
        assertFalse(InputSanitizers.isValidAmount(".5"))
        assertFalse(InputSanitizers.isValidAmount("10."))
        assertFalse(InputSanitizers.isValidAmount("1.2.3"))
        assertFalse(InputSanitizers.isValidAmount("10.555"))
        assertFalse(InputSanitizers.isValidAmount(""))
        assertFalse(InputSanitizers.isValidAmount("-1"))
    }

    @Test
    fun phone_validate() {
        assertTrue(InputSanitizers.isValidPhone("13800138000"))
        assertFalse(InputSanitizers.isValidPhone("23800138000"))
        assertFalse(InputSanitizers.isValidPhone("1380013800"))
        assertFalse(InputSanitizers.isValidPhone("138001380001"))
        assertFalse(InputSanitizers.isValidPhone("1380013800a"))
        assertFalse(InputSanitizers.isValidPhone(""))
    }

    @Test
    fun time_sanitize_and_validate() {
        assertEquals("12:30", InputSanitizers.sanitizeTime("12:30xyz"))
        assertEquals("09:05", InputSanitizers.sanitizeTime("09:055"))
        assertTrue(InputSanitizers.isValidTime("9:05"))
        assertTrue(InputSanitizers.isValidTime("23:59"))
        assertFalse(InputSanitizers.isValidTime("24:00"))
        assertFalse(InputSanitizers.isValidTime("12:60"))
        assertFalse(InputSanitizers.isValidTime("1230"))
    }

    @Test
    fun private_host_detection() {
        assertTrue(InputSanitizers.isPrivateHost("localhost"))
        assertTrue(InputSanitizers.isPrivateHost("127.0.0.1"))
        assertTrue(InputSanitizers.isPrivateHost("10.1.2.3"))
        assertTrue(InputSanitizers.isPrivateHost("192.168.1.1"))
        assertTrue(InputSanitizers.isPrivateHost("172.16.0.1"))
        assertTrue(InputSanitizers.isPrivateHost("172.31.255.1"))
        assertTrue(InputSanitizers.isPrivateHost("169.254.169.254"))
        assertFalse(InputSanitizers.isPrivateHost("jw-api.fjpit.com"))
        assertFalse(InputSanitizers.isPrivateHost("172.32.0.1"))
        assertFalse(InputSanitizers.isPrivateHost("8.8.8.8"))
    }
}
