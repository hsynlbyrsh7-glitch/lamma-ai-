package com.example

import com.example.data.YouTubeApiClient
import com.example.data.YouTubeApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class YouTubeApiClientTest {

    @Test
    fun parseChannelResponse_extractsStatsAndUploadsPlaylist() {
        val json = """
            {
              "items": [{
                "id": "UC_LAMMA_TEST",
                "snippet": {
                  "title": "LAMMA Official",
                  "customUrl": "@lammaofficial",
                  "thumbnails": {
                    "medium": { "url": "https://yt3.ggpht.com/test.jpg" }
                  }
                },
                "statistics": {
                  "subscriberCount": "1420",
                  "viewCount": "55800",
                  "videoCount": "24"
                },
                "contentDetails": {
                  "relatedPlaylists": {
                    "uploads": "UU_LAMMA_TEST"
                  }
                }
              }]
            }
        """.trimIndent()

        val ch = YouTubeApiClient.parseChannelResponse(json)
        assertEquals("UC_LAMMA_TEST", ch.channelId)
        assertEquals("LAMMA Official", ch.title)
        assertEquals("@lammaofficial", ch.customUrl)
        assertEquals(1420L, ch.subscriberCount)
        assertEquals(55800L, ch.viewCount)
        assertEquals(24L, ch.videoCount)
        assertEquals("UU_LAMMA_TEST", ch.uploadsPlaylistId)
    }

    @Test(expected = YouTubeApiException::class)
    fun parseChannelResponse_emptyItems_throwsHonestError() {
        YouTubeApiClient.parseChannelResponse("""{"items": []}""")
    }

    @Test
    fun parseVideoDetailsResponse_readsMetadataAndCounters() {
        val json = """
            {
              "items": [{
                "id": "vid123",
                "snippet": { "title": "تجربة LAMMA AI", "publishedAt": "2026-12-01T12:00:00Z" },
                "status": { "privacyStatus": "private" },
                "statistics": { "viewCount": "99", "likeCount": "12", "commentCount": "3" }
              }]
            }
        """.trimIndent()
        val list = YouTubeApiClient.parseVideoDetailsResponse(json)
        assertEquals(1, list.size)
        assertEquals("vid123", list[0].videoId)
        assertEquals("2026-12-01", list[0].publishedAt)
        assertEquals("private", list[0].privacyStatus)
        assertEquals(99L, list[0].viewCount)
        assertEquals(12L, list[0].likeCount)
    }

    @Test
    fun parseGoogleApiError_classifiesDisabledApiAndQuotaClearly() {
        val disabledJson = """
            {
              "error": {
                "code": 403,
                "message": "YouTube Data API v3 has not been used in project 237598514427 before or it is disabled.",
                "errors": [{ "reason": "accessNotConfigured" }]
              }
            }
        """.trimIndent()
        val disabledErr = YouTubeApiClient.parseGoogleApiError(403, disabledJson)
        assertEquals("accessNotConfigured", disabledErr.reason)
        assertTrue(disabledErr.message.contains("YouTube Data API v3"))

        val quotaJson = """
            { "error": { "code": 403, "errors": [{ "reason": "quotaExceeded" }] } }
        """.trimIndent()
        val quotaErr = YouTubeApiClient.parseGoogleApiError(403, quotaJson)
        assertEquals("quotaExceeded", quotaErr.reason)
        assertTrue(quotaErr.message.contains("الحصة اليومية"))
    }

    @Test
    fun parseCommentThreadsResponse_extractsCommentsAndSkipsInvalidEntries() {
        val json = """
            {
              "items": [
                {
                  "id": "cmt1",
                  "snippet": {
                    "topLevelComment": {
                      "snippet": {
                        "authorDisplayName": "أحمد",
                        "textDisplay": "ممتاز جداً!",
                        "publishedAt": "2026-12-20T10:15:00Z"
                      }
                    }
                  }
                },
                {
                  "id": "cmt2",
                  "snippet": { "topLevelComment": { "snippet": { "textDisplay": "  " } } }
                }
              ]
            }
        """.trimIndent()
        val parsed = YouTubeApiClient.parseCommentThreadsResponse(json)
        assertEquals(1, parsed.size)
        assertEquals("cmt1", parsed[0].id)
        assertEquals("أحمد", parsed[0].author)
        assertEquals("ممتاز جداً!", parsed[0].text)
        assertEquals("2026-12-20", parsed[0].createdAt)
        assertTrue(YouTubeApiClient.parseCommentThreadsResponse("not json").isEmpty())
    }

    @Test
    fun validateUploadLocation_allowsOnlyGoogleApisHttpsWithoutCredentials() {
        val valid = "https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&upload_id=abc"
        assertEquals(valid, YouTubeApiClient.validateUploadLocation(valid))

        val rejected = listOf(
            "http://www.googleapis.com/upload/youtube/v3/videos",
            "https://evil.example.com/upload/youtube/v3/videos",
            "https://googleapis.com.evil.example/upload",
            "https://user:pass@www.googleapis.com/upload/youtube/v3/videos",
        )
        rejected.forEach { bad ->
            assertTrue("Expected rejection for $bad", runCatching { YouTubeApiClient.validateUploadLocation(bad) }.isFailure)
        }
    }
}
