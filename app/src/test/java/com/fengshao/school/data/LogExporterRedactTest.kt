package com.fengshao.school.data

import com.fengshao.school.data.log.LogExporter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogExporterRedactTest {

    @Test
    fun redacts_known_secret_fields_in_json_query_and_headers() {
        val raw = """
            {"token":"abc123","password":"p@ss","phone":"13800000000","studentId":"20260001","roomVerify":"A101"}
            GET /api?token=xyz&phone=13800000000&roomVerify=A101&code=123456
            Authorization: Bearer secret-value
            Cookie: sessionid=deadbeef
            Set-Cookie: sid=beefdead; Path=/
        """.trimIndent()
        val out = LogExporter.redact(raw)
        assertFalse(out.contains("abc123"))
        assertFalse(out.contains("p@ss"))
        assertFalse(out.contains("13800000000"))
        assertFalse(out.contains("20260001"))
        assertFalse(out.contains("A101"))
        assertFalse(out.contains("xyz"))
        assertFalse(out.contains("Bearer secret-value"))
        assertFalse(out.contains("sessionid=deadbeef"))
        assertFalse(out.contains("sid=beefdead"))
        assertTrue(out.contains("\"token\":\"***\""))
        assertTrue(out.contains("token=***"))
    }

    @Test
    fun keeps_non_sensitive_content() {
        val raw = "event=login_ok message=课程表同步完成 count=42"
        val out = LogExporter.redact(raw)
        assertTrue(out.contains("event=login_ok"))
        assertTrue(out.contains("课程表同步完成"))
        assertTrue(out.contains("count=42"))
    }
}
