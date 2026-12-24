package com.cinemora.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvM3uSupportTest {
    @Test
    fun parsesVlcUserAgentAndRefererDirectives() {
        val headers = linkedMapOf<String, String>()
        IptvM3uSupport.applyVlcOption("#EXTVLCOPT:http-user-agent=VLC/3.0", headers)
        IptvM3uSupport.applyVlcOption("#EXTVLCOPT:http-referrer=https://provider.example/", headers)

        assertEquals("VLC/3.0", headers["User-Agent"])
        assertEquals("https://provider.example/", headers["Referer"])
    }

    @Test
    fun parsesExtHttpJsonHeaders() {
        val headers = linkedMapOf<String, String>()
        IptvM3uSupport.applyExtHttp(
            """#EXTHTTP:{"User-Agent":"IPTV Client","Cookie":"session=abc"}""",
            headers
        )

        assertEquals("IPTV Client", headers["User-Agent"])
        assertEquals("session=abc", headers["Cookie"])
    }

    @Test
    fun stripsVlcUrlOptionsAndDecodesHeaderValues() {
        val headers = linkedMapOf<String, String>()
        val url = IptvM3uSupport.stripStreamOptions(
            "https://cdn.example/live.ts|User-Agent=VLC%2F3.0&Referer=https%3A%2F%2Fportal.example%2F",
            headers
        )

        assertEquals("https://cdn.example/live.ts", url)
        assertEquals("VLC/3.0", headers["User-Agent"])
        assertEquals("https://portal.example/", headers["Referer"])
    }

    @Test
    fun rejectsUnsafeHeadersAndLineBreakInjection() {
        val headers = IptvM3uSupport.sanitizeHeaders(
            mapOf(
                "Host" to "evil.example",
                "User-Agent" to "safe-agent\\r\\nX-Injected: yes",
                "Referer" to "https://provider.example/"
            )
        )

        assertTrue("Host" !in headers)
        assertTrue("User-Agent" !in headers)
        assertEquals("https://provider.example/", headers["Referer"])
    }
}
