package com.local.xdownloader

import com.local.xdownloader.engine.SyndicationExtractor
import com.local.xdownloader.model.EngineSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class SyndicationExtractorTest {

    @Test
    fun computeSyndicationToken_matchesReactTweetFormula() {
        val tweetId = "1863177456087158995"
        val token = SyndicationExtractor.computeSyndicationToken(tweetId)
        assertTrue("Token must be non-empty alphanumeric", token.isNotEmpty())
        assertTrue("Token must not contain dots or zeros", !token.contains('.') && !token.contains('0'))
        assertTrue("Token must match base36 charset", token.all { it in '1'..'9' || it in 'a'..'z' })

        // Verify integer part matches ((id/1e15)*PI) -> floor -> base36
        val expectedScaled = (tweetId.toDouble() / 1e15) * PI
        val intPrefix = expectedScaled.toLong().toString(36).replace("0", "")
        assertTrue("Token '$token' should start with '$intPrefix'", token.startsWith(intPrefix))
    }

    @Test
    fun parseSyndicationJson_extractsSortedMp4VariantsAndFiltersEvilHosts() {
        val payload = """
            {
              "text": "Test video tweet",
              "user": { "name": "Test User", "screen_name": "testuser" },
              "mediaDetails": [
                {
                  "type": "video",
                  "media_url_https": "https://pbs.twimg.com/ext_tw_video_thumb/1/pu/img/thumb.jpg",
                  "video_info": {
                    "duration_millis": 15400,
                    "variants": [
                      { "content_type": "application/x-mpegURL", "url": "https://video.twimg.com/ext_tw_video/1/pl/master.m3u8" },
                      { "bitrate": 832000, "content_type": "video/mp4", "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/640x360/mid.mp4" },
                      { "bitrate": 2176000, "content_type": "video/mp4", "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/1280x720/hd.mp4" },
                      { "bitrate": 9999000, "content_type": "video/mp4", "url": "https://evil.example.com/vid/1920x1080/fake.mp4" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = SyndicationExtractor.parseSyndicationJson(
            jsonText = payload,
            tweetId = "1234567890",
            canonicalUrl = "https://x.com/i/status/1234567890"
        )

        assertNotNull(result)
        result!!
        assertEquals("testuser", result.authorHandle)
        assertEquals(EngineSource.SYNDICATION, result.engineUsed)
        assertEquals(1, result.videos.size)
        val variants = result.videos[0].variants
        // m3u8 and evil host must be filtered out; remaining 2 sorted highest first
        assertEquals(2, variants.size)
        assertEquals(720, variants[0].height)
        assertEquals("720p", variants[0].label)
        assertEquals(360, variants[1].height)
    }

    @Test
    fun parseSyndicationJson_supportsAnimatedGifAndMultiVideo() {
        val payload = """
            {
              "text": "Multi media",
              "user": { "screen_name": "creator" },
              "mediaDetails": [
                {
                  "type": "video",
                  "video_info": {
                    "duration_millis": 8000,
                    "variants": [
                      { "bitrate": 1000000, "content_type": "video/mp4", "url": "https://video.twimg.com/vid/avc1/720x1280/v1.mp4" }
                    ]
                  }
                },
                {
                  "type": "animated_gif",
                  "video_info": {
                    "variants": [
                      { "bitrate": 0, "content_type": "video/mp4", "url": "https://video.twimg.com/tweet_video/gif1.mp4" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = SyndicationExtractor.parseSyndicationJson(
            jsonText = payload,
            tweetId = "5555555",
            canonicalUrl = "https://x.com/i/status/5555555"
        )
        assertNotNull(result)
        assertEquals(2, result!!.videos.size)
        assertEquals(720, result.videos[0].variants[0].height)
        assertEquals("MP4", result.videos[1].variants[0].label)
    }

    @Test
    fun parseSyndicationJson_fallsBackToQuotedTweetVideo() {
        val payload = """
            {
              "text": "Quote text",
              "user": { "screen_name": "quoter" },
              "quoted_tweet": {
                "text": "Original video text",
                "user": { "screen_name": "original_author" },
                "mediaDetails": [
                  {
                    "type": "video",
                    "video_info": {
                      "variants": [
                        { "bitrate": 1200000, "content_type": "video/mp4", "url": "https://video.twimg.com/ext_tw_video/2/pu/vid/1920x1080/fhd.mp4" }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = SyndicationExtractor.parseSyndicationJson(
            jsonText = payload,
            tweetId = "7777777",
            canonicalUrl = "https://x.com/i/status/7777777"
        )
        assertNotNull(result)
        assertEquals("original_author", result!!.authorHandle)
        assertEquals(1080, result.videos[0].variants[0].height)
    }

    @Test
    fun parseSyndicationJson_returnsNullWhenNoVideo() {
        val payload = """{ "text": "Just text", "user": { "screen_name": "someone" } }"""
        assertNull(
            SyndicationExtractor.parseSyndicationJson(
                jsonText = payload,
                tweetId = "123456",
                canonicalUrl = "https://x.com/i/status/123456"
            )
        )
    }
}
