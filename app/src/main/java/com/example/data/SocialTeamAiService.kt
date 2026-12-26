package com.example.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Uses LammaAiService (Firebase AI Logic) to turn a single owner command into a
 * structured creative brief for the 8-agent Social Team and real media studio.
 */
class SocialTeamAiService(private val aiService: LammaAiService) {

    suspend fun generateCampaignPlan(
        command: String,
        dialect: DialectMode,
        memories: List<MemoryItem> = emptyList(),
    ): SocialTeamPlan {
        val fallback = SocialTeamEngine.buildFallbackPlan(command)
        val prompt = buildString {
            appendLine("أنت وكيل التخطيط والتسويق والتصميم في مركز إدارة السوشيال ميديا داخل LAMMA AI.")
            appendLine("حوّل الأمر التالي إلى خطة إعلانية حقيقية بصيغة JSON فقط بدون أي شرح خارج JSON:")
            appendLine("""
                {
                  "platform": "TIKTOK|INSTAGRAM|FACEBOOK|YOUTUBE",
                  "isVideo": true,
                  "headline": "عنوان جذاب قصير (أقل من 36 حرف)",
                  "subtitle": "وصف مختصر مقنع",
                  "priceBadge": "اختياري مثل خصم 20%",
                  "ctaText": "دعوة للإجراء مثل اطلب الآن",
                  "brandName": "اسم العلامة",
                  "scene1Text": "نص المشهد الأول (Hook)",
                  "scene2Text": "نص المشهد الثاني (القيمة)",
                  "scene3Text": "نص المشهد الثالث (CTA)",
                  "voiceoverScript": "نص تعليق صوتي عربي قصير مدته 6 ثوانٍ",
                  "caption": "كابشن تسويقي جاهز مع CTA واضح",
                  "hashtags": ["#هاشتاق1", "#هاشتاق2", "#هاشتاق3"],
                  "researchNotes": "زاوية التسويق والجمهور المستهدف"
                }
            """.trimIndent())
            appendLine("الأسلوب اللغوي: ${dialect.labelAr}.")
            appendLine("أمر المالك: $command")
        }

        val raw = runCatching {
            aiService.generateSingleTurn(prompt, LammaAgent.ORCHESTRATOR, dialect, memories)
        }.getOrNull().orEmpty()

        val jsonText = extractJsonObject(raw) ?: return fallback
        return runCatching {
            val obj = JSONObject(jsonText)
            val platform = when (obj.optString("platform").uppercase()) {
                "TIKTOK" -> SocialPlatform.TIKTOK
                "INSTAGRAM" -> SocialPlatform.INSTAGRAM
                "YOUTUBE" -> SocialPlatform.YOUTUBE
                "FACEBOOK" -> SocialPlatform.FACEBOOK
                else -> fallback.platform
            }
            val isVideo = if (obj.has("isVideo")) obj.optBoolean("isVideo", fallback.isVideo) else fallback.isVideo
            val format = SocialMediaTemplates.defaultFormatFor(platform)
            val tagsArr = obj.optJSONArray("hashtags") ?: JSONArray()
            val tags = buildList {
                for (i in 0 until minOf(tagsArr.length(), 6)) {
                    val t = tagsArr.optString(i).trim()
                    if (t.isNotEmpty()) add(if (t.startsWith("#")) t else "#$t")
                }
            }.ifEmpty { fallback.hashtags }
            val captionRaw = obj.optString("caption").trim().ifBlank { fallback.caption }
            val fullCaption = if (tags.any { captionRaw.contains(it) }) captionRaw else "$captionRaw\n${tags.joinToString(" ")}"
            val spec = fallback.spec.copy(
                format = format,
                headline = obj.optString("headline").trim().take(42).ifBlank { fallback.spec.headline },
                subtitle = obj.optString("subtitle").trim().take(72).ifBlank { fallback.spec.subtitle },
                priceBadge = obj.optString("priceBadge").trim().take(24),
                ctaText = obj.optString("ctaText").trim().take(24).ifBlank { fallback.spec.ctaText },
                brandName = obj.optString("brandName").trim().take(20).ifBlank { fallback.spec.brandName },
                scene1Text = obj.optString("scene1Text").trim().take(46).ifBlank { fallback.spec.scene1Text },
                scene2Text = obj.optString("scene2Text").trim().take(46).ifBlank { fallback.spec.scene2Text },
                scene3Text = obj.optString("scene3Text").trim().take(46).ifBlank { fallback.spec.scene3Text },
                voiceoverScript = obj.optString("voiceoverScript").trim().take(320).ifBlank { fallback.spec.voiceoverScript },
                includeVoiceoverTts = isVideo,
            )
            SocialTeamPlan(
                command = command,
                platform = platform,
                isVideo = isVideo,
                format = format,
                requiresApprovalBeforePublish = true,
                wantsFollowUpAnalytics = SocialTeamEngine.detectsFollowUpRequest(command),
                spec = spec,
                caption = fullCaption,
                hashtags = tags,
                researchNotesAr = obj.optString("researchNotes").trim().ifBlank { fallback.researchNotesAr },
            )
        }.getOrDefault(fallback)
    }

    private fun extractJsonObject(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else null
    }
}
