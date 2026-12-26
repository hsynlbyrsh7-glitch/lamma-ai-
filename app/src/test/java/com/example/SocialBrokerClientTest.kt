package com.example

import com.example.data.BrokerPublishRequest
import com.example.data.SocialBrokerClient
import com.example.data.SocialPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SocialBrokerClientTest {

    @Test
    fun validateAuthorizeUrl_allowsOnlyOfficialProviderHosts() {
        assertTrue(
            SocialBrokerClient.validateAuthorizeUrl(
                SocialPlatform.FACEBOOK,
                "https://www.facebook.com/v21.0/dialog/oauth?client_id=1",
            ).isSuccess,
        )
        assertTrue(
            SocialBrokerClient.validateAuthorizeUrl(
                SocialPlatform.TIKTOK,
                "https://www.tiktok.com/v2/auth/authorize/?client_key=abc",
            ).isSuccess,
        )
        assertTrue(
            SocialBrokerClient.validateAuthorizeUrl(
                SocialPlatform.INSTAGRAM,
                "https://evil.example.com/oauth",
            ).isFailure,
        )
        assertTrue(
            SocialBrokerClient.validateAuthorizeUrl(
                SocialPlatform.FACEBOOK,
                "http://www.facebook.com/v21.0/dialog/oauth",
            ).isFailure,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildPublishPayload_rejectsUnapprovedRequests() {
        SocialBrokerClient.buildPublishPayload(
            platform = SocialPlatform.FACEBOOK,
            request = BrokerPublishRequest(caption = "مرحباً"),
            ownerApproved = false,
        )
    }

    @Test
    fun buildPublishPayload_enforcesHttpsMediaForInstagramAndSelfOnlyForTikTok() {
        val igFail = runCatching {
            SocialBrokerClient.buildPublishPayload(
                platform = SocialPlatform.INSTAGRAM,
                request = BrokerPublishRequest(caption = "صورة", mediaHttpsUrl = "http://example.com/a.jpg"),
                ownerApproved = true,
            )
        }
        assertTrue(igFail.isFailure)

        val tiktokPayload = SocialBrokerClient.buildPublishPayload(
            platform = SocialPlatform.TIKTOK,
            request = BrokerPublishRequest(
                title = "فيديو اختبار",
                caption = "وصف",
                mediaHttpsUrl = "https://cdn.example.com/v.mp4",
                tiktokPrivacy = "PUBLIC_TO_EVERYONE",
            ),
            ownerApproved = true,
        )
        assertTrue(tiktokPayload.getBoolean("ownerApproved"))
        assertEquals("SELF_ONLY", tiktokPayload.getString("privacyLevel"))
    }

    @Test
    fun parseStatusAndInsights_handleJsonCorrectly() {
        val status = SocialBrokerClient.parseStatusJson(
            SocialPlatform.FACEBOOK,
            """{"connected":true,"accountLabel":"LAMMA Page","grantedScopes":["pages_show_list","pages_manage_posts"],"note":"","expiresAtLabel":"2026-12-30T00:00:00Z"}""",
        )
        assertTrue(status.connected)
        assertEquals("LAMMA Page", status.accountLabel)
        assertEquals(2, status.grantedScopes.size)

        val insights = SocialBrokerClient.parseInsightsJson(
            SocialPlatform.INSTAGRAM,
            """{"summary":"إحصائيات","metrics":{"المتابعون":"350","المنشورات":"14"}}""",
        )
        assertEquals("350", insights.metrics["المتابعون"])
        assertEquals("14", insights.metrics["المنشورات"])
        assertFalse(insights.summary.isBlank())
    }

    @Test
    fun parseStatusAccountsCommentsAndLogs_extractAllFields() {
        val status = SocialBrokerClient.parseStatusJson(
            SocialPlatform.FACEBOOK,
            """{
                "connected": true,
                "accountId": "p1",
                "accountLabel": "LAMMA Store",
                "grantedScopes": ["pages_show_list"],
                "availableAccounts": [
                  {"accountId": "p1", "label": "LAMMA Store"},
                  {"accountId": "p2", "label": "LAMMA Media"}
                ]
            }""",
        )
        assertEquals("p1", status.accountId)
        assertEquals(2, status.availableAccounts.size)
        assertEquals("LAMMA Media", status.availableAccounts[1].label)

        val comments = SocialBrokerClient.parseCommentsJson(
            """{"comments":[{"id":"c1","author":"سارة","text":"رائع","createdAt":"2026-12-24"}]}""",
        )
        assertEquals(1, comments.size)
        assertEquals("سارة", comments[0].author)
        assertEquals("رائع", comments[0].text)

        val logs = SocialBrokerClient.parseLogsJson(
            SocialPlatform.INSTAGRAM,
            """{"logs":[{"id":"l1","action":"PUBLISH_REELS","status":"OK","detail":"تم النشر","postId":"12345","timestampIso":"2026-12-24T12:00:00Z"}]}""",
        )
        assertEquals(1, logs.size)
        assertEquals("PUBLISH_REELS", logs[0].action)
        assertEquals("12345", logs[0].postId)
        assertEquals(SocialPlatform.INSTAGRAM, logs[0].platform)
    }

    @Test
    fun buildPublishPayload_validatesMediaKindsForAllBrokerPlatforms() {
        val fbPhotoNoUrl = runCatching {
            SocialBrokerClient.buildPublishPayload(
                platform = SocialPlatform.FACEBOOK,
                request = BrokerPublishRequest(caption = "صورة", mediaKind = "photo", mediaHttpsUrl = ""),
                ownerApproved = true,
            )
        }
        assertTrue(fbPhotoNoUrl.isFailure)

        val fbVideo = SocialBrokerClient.buildPublishPayload(
            platform = SocialPlatform.FACEBOOK,
            request = BrokerPublishRequest(
                caption = "وصف فيديو",
                title = "عنوان",
                mediaKind = "video",
                mediaHttpsUrl = "https://cdn.example.com/fb.mp4",
            ),
            ownerApproved = true,
        )
        assertEquals("video", fbVideo.getString("mediaKind"))

        val igReels = SocialBrokerClient.buildPublishPayload(
            platform = SocialPlatform.INSTAGRAM,
            request = BrokerPublishRequest(
                caption = "ريلز جديد",
                mediaKind = "reels",
                mediaHttpsUrl = "https://cdn.example.com/reel.mp4",
            ),
            ownerApproved = true,
        )
        assertEquals("reels", igReels.getString("mediaKind"))

        val tkDraft = SocialBrokerClient.buildPublishPayload(
            platform = SocialPlatform.TIKTOK,
            request = BrokerPublishRequest(
                title = "مسودة",
                caption = "مسودة فيديو",
                mediaKind = "draft",
                mediaHttpsUrl = "https://cdn.example.com/tk.mp4",
                tiktokPrivacy = "PUBLIC_TO_EVERYONE",
            ),
            ownerApproved = true,
        )
        assertEquals("draft", tkDraft.getString("mediaKind"))
        assertEquals("SELF_ONLY", tkDraft.getString("privacyLevel"))
    }

    @Test
    fun validatePublicMediaUrl_blocksInternalAndCredentialedHosts() {
        val valid = "https://cdn.example.com/media/clip.mp4"
        assertEquals(valid, SocialBrokerClient.validatePublicMediaUrl(valid))

        val blocked = listOf(
            "http://cdn.example.com/clip.mp4",
            "https://localhost/clip.mp4",
            "https://127.0.0.1/clip.mp4",
            "https://169.254.169.254/latest/meta-data/",
            "https://10.0.0.5/internal.mp4",
            "https://192.168.1.10/home.mp4",
            "https://user:pass@cdn.example.com/clip.mp4",
        )
        blocked.forEach { bad ->
            assertTrue("Expected block for $bad", runCatching { SocialBrokerClient.validatePublicMediaUrl(bad) }.isFailure)
        }
    }
}
