package com.fengshao.school.data.notice

import com.fengshao.school.data.xuexitong.*

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class XuexitongCryptoTest {

    @Test
    fun encryptIsDeterministicAndValidAesBlock() {
        // 不写死密文：本机 local.properties 可以填任意合法的 16/24/32 字节 key。
        val cipher = XuexitongCrypto.encrypt("13800138000")
        assertTrue("输出应为合法 Base64", cipher.isNotEmpty())
        val decoded = Base64.getDecoder().decode(cipher)
        assertEquals("AES 分组长度应为 16 字节", 0, decoded.size % 16)
        assertNotEquals("13800138000", cipher)
        assertEquals(cipher, XuexitongCrypto.encrypt("13800138000"))
    }

    @Test
    fun encryptIsDeterministicForSameInput() {
        assertEquals(XuexitongCrypto.encrypt("test1234"), XuexitongCrypto.encrypt("test1234"))
    }
}
