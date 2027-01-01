package com.local.xdownloader

import com.local.xdownloader.security.UrlSecurity
import com.local.xdownloader.security.ValidatedXUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlSecurityTest {

    @Test
    fun extractFirstUrl_fromSharedTweetText() {
        val raw = "Şu videoya bak! https://x.com/example/status/1863177456087158995?s=20&t=abc123 çok iyi"
        assertEquals(
            "https://x.com/example/status/1863177456087158995?s=20&t=abc123",
            UrlSecurity.extractFirstUrl(raw)
        )
        assertNull(UrlSecurity.extractFirstUrl("Burada link yok"))
    }

    @Test
    fun parseAndValidateXUrl_acceptsAllowedHostsAndStripsTracking() {
        val cases = listOf(
            "https://x.com/user/status/1863177456087158995?s=20&t=TRACK" to "1863177456087158995",
            "https://www.twitter.com/user/status/1234567890123456789/video/1" to "1234567890123456789",
            "https://mobile.x.com/i/web/status/987654321098765432" to "987654321098765432",
            "https://twitter.com/i/status/112233445566778899?ref_src=twsrc" to "112233445566778899"
        )
        for ((input, expectedId) in cases) {
            val result = UrlSecurity.parseAndValidateXUrl(input)
            assertTrue("Expected TweetUrl for $input, got $result", result is ValidatedXUrl.TweetUrl)
            result as ValidatedXUrl.TweetUrl
            assertEquals(expectedId, result.tweetId)
            assertEquals("https://x.com/i/status/$expectedId", result.canonicalUrl)
        }
    }

    @Test
    fun parseAndValidateXUrl_acceptsValidTcoShortLink() {
        val res = UrlSecurity.parseAndValidateXUrl("https://t.co/AbCdEf1234")
        assertTrue(res is ValidatedXUrl.ShortTcoUrl)
        assertEquals("https://t.co/AbCdEf1234", (res as ValidatedXUrl.ShortTcoUrl).url)
    }

    @Test
    fun parseAndValidateXUrl_rejectsInsecureAndEvilUrls() {
        val badUrls = listOf(
            "http://x.com/user/status/1863177456087158995",
            "https://evil-x.com/user/status/1863177456087158995",
            "https://x.com.evil.com/user/status/1863177456087158995",
            "https://user:pass@x.com/user/status/1863177456087158995",
            "https://x.com:8443/user/status/1863177456087158995",
            "https://127.0.0.1/user/status/1863177456087158995",
            "https://x.com/explore",
            "file:///etc/passwd"
        )
        for (url in badUrls) {
            val res = UrlSecurity.parseAndValidateXUrl(url)
            assertTrue("Expected Invalid for $url, got $res", res is ValidatedXUrl.Invalid)
        }
    }

    @Test
    fun mediaHostAllowlist_strictlyEnforced() {
        assertTrue(UrlSecurity.isValidMediaUrl("https://video.twimg.com/ext_tw_video/123/pu/vid/1280x720/abc.mp4"))
        assertTrue(UrlSecurity.isValidMediaUrl("https://pbs.twimg.com/media/abc.jpg"))
        assertTrue(UrlSecurity.isValidMediaUrl("https://video-cf.twimg.com/amplify_video/1/vid/720x1280/a.mp4"))

        assertFalse(UrlSecurity.isValidMediaUrl("http://video.twimg.com/a.mp4"))
        assertFalse(UrlSecurity.isValidMediaUrl("https://video.twimg.com.attacker.com/a.mp4"))
        assertFalse(UrlSecurity.isValidMediaUrl("https://evil.com/a.mp4"))
        assertFalse(UrlSecurity.isValidMediaUrl("https://192.168.1.1/a.mp4"))
        assertFalse(UrlSecurity.isValidMediaUrl("https://u:p@video.twimg.com/a.mp4"))
        assertFalse(UrlSecurity.isValidMediaUrl("https://video.twimg.com:8080/a.mp4"))
    }

    @Test
    fun sanitizeFilename_preventsPathTraversalAndBadChars() {
        val name = UrlSecurity.sanitizeFilename("../evil user/name", "1863177456087158995", "1080p")
        assertTrue(name.endsWith(".mp4"))
        assertFalse(name.contains("/"))
        assertFalse(name.contains("\\"))
        assertFalse(name.contains(".."))
        assertEquals("evil_user_name_1863177456087158995_1080p.mp4", name)
    }
}
