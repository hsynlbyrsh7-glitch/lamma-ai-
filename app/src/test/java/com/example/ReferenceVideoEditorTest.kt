package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.video.EditableReferenceScene
import com.example.data.video.ReferenceCameraPreset
import com.example.data.video.ReferenceExpressionPreset
import com.example.data.video.ReferencePlatform
import com.example.data.video.ReferenceScriptSplitter
import com.example.data.video.ReferenceSourceMeta
import com.example.data.video.ReferenceTransitionPreset
import com.example.data.video.ReferenceVideoAnalyzer
import com.example.data.video.ReferenceVideoLinkResolver
import com.example.data.video.ReferenceVideoProject
import com.example.data.video.ReferenceVideoStitcher
import com.example.data.video.ReferenceVideoStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReferenceVideoEditorTest {

    @Test
    fun `link resolver accepts valid tiktok and facebook https links and rejects unsafe urls`() {
        assertEquals(
            ReferencePlatform.TIKTOK,
            ReferenceVideoLinkResolver.detectPlatform("https://www.tiktok.com/@creator/video/1234567890"),
        )
        assertEquals(
            ReferencePlatform.TIKTOK,
            ReferenceVideoLinkResolver.detectPlatform("https://vm.tiktok.com/ZM123456/"),
        )
        assertEquals(
            ReferencePlatform.FACEBOOK,
            ReferenceVideoLinkResolver.detectPlatform("https://www.facebook.com/watch/?v=998877"),
        )
        assertEquals(
            ReferencePlatform.FACEBOOK,
            ReferenceVideoLinkResolver.detectPlatform("https://fb.watch/abc123/"),
        )

        val rejected = listOf(
            "",
            "http://www.tiktok.com/@a/video/1",
            "https://evil.example.com/video/1",
            "https://127.0.0.1/tiktok.mp4",
            "https://user:pass@www.tiktok.com/@a/video/1",
            "https://www.tiktok.com/@a/video/1;rm -rf /",
        )
        rejected.forEach { bad ->
            assertNull("Expected rejection for: $bad", ReferenceVideoLinkResolver.detectPlatform(bad))
        }
    }

    @Test
    fun `facebook og meta extractor parses title and image cleanly`() {
        val html = """
            <html><head>
            <meta property="og:title" content="Sample &amp; Clip" />
            <meta content="https://scontent.example.com/thumb.jpg" property="og:image" />
            </head></html>
        """.trimIndent()
        assertEquals("Sample & Clip", ReferenceVideoLinkResolver.extractMetaContent(html, "og:title"))
        assertEquals("https://scontent.example.com/thumb.jpg", ReferenceVideoLinkResolver.extractMetaContent(html, "og:image"))
    }

    @Test
    fun `script splitter keeps user exact wording and never invents story`() {
        val userScript = """
            يدخل البطل إلى مكتبة قديمة مضاءة بالشموع.

            يلتفت نحو الكاميرا ويقول أهلاً بكم في بداية الحكاية.
        """.trimIndent()
        val scenes = ReferenceScriptSplitter.splitUserScriptToScenes(userScript)
        assertEquals(2, scenes.size)
        assertEquals("يدخل البطل إلى مكتبة قديمة مضاءة بالشموع.", scenes[0].userEventText)
        assertEquals("يلتفت نحو الكاميرا ويقول أهلاً بكم في بداية الحكاية.", scenes[1].userEventText)
        assertEquals(1, scenes[0].orderIndex)
        assertEquals(2, scenes[1].orderIndex)
    }

    @Test
    fun `scene prompt builder merges user scene, dialogue, character anchor, camera, expression, and transition`() {
        val scene = EditableReferenceScene(
            orderIndex = 1,
            titleAr = "المشهد 1",
            userEventText = "A traveller opens a wooden door in rain",
            dialogueText = "لنبدأ الرحلة الآن",
            cameraPreset = ReferenceCameraPreset.TRACKING,
            expressionPreset = ReferenceExpressionPreset.DETERMINED,
            durationSec = 3.0f,
            transitionPreset = ReferenceTransitionPreset.DISSOLVE,
            referenceStyleGuideEn = "warm rim light, shallow depth of field",
        )
        val prompt = ReferenceScriptSplitter.buildScenePrompt(
            scene = scene,
            characterAnchor = "young man in navy trench coat, short wavy hair",
            report = null,
        )
        assertTrue(prompt.contains("A traveller opens a wooden door in rain"))
        assertTrue(prompt.contains("young man in navy trench coat"))
        assertTrue(prompt.contains("smooth tracking shot"))
        assertTrue(prompt.contains("confident determined"))
        assertTrue(prompt.contains("لنبدأ الرحلة الآن"))
        assertTrue(prompt.contains("warm rim light"))
        assertTrue(prompt.contains("dissolve transition cue"))
    }

    @Test
    fun `analyzer json parser populates all visual fields and scenes accurately`() {
        val sampleJson = """
            {
              "overallSummaryAr": "لقطة سينمائية سريعة لشخص يتحدث أمام خلفية حضرية",
              "characters": [
                {
                  "nameOrRoleAr": "المتحدث الرئيسي",
                  "visualFeaturesAr": "شاب بشعر قصير داكن",
                  "clothingAndColorsAr": "سترة سوداء وقميص أبيض",
                  "expressionsAr": "مبتسم وواثق",
                  "bodyAndHandMovementsAr": "يحرك يديه أثناء الشرح"
                }
              ],
              "cameraStyleAr": "تتبّع سلس بمستوى العين",
              "locationsAndBackgroundsAr": "شارع حديث بأضواء نيون",
              "lightingAndColorsAr": "إضاءة ليلية زرقاء وبنفسجية",
              "effectsAndTransitionsAr": "قطع سريع مع تلاشي في النهاية",
              "cinematographyDirectionAr": "إيقاع حيوي سريع",
              "characterConsistencyAnchorEn": "young man, short dark hair, black jacket over white shirt, neon night lighting",
              "scenes": [
                {
                  "sceneNumber": 1,
                  "startTimeSec": 0.0,
                  "endTimeSec": 2.5,
                  "durationSec": 2.5,
                  "visualSummaryAr": "افتتاحية بحركة يد سريعة",
                  "charactersAndClothingAr": "شاب بسترة سوداء",
                  "bodyAndHandMovementAr": "إشارة باليد اليمنى",
                  "facialExpressionAr": "ابتسامة خفيفة",
                  "cameraMovementAndAngleAr": "لقطة متوسطة وزوم بطيء",
                  "locationAndBackgroundAr": "واجهة مضاءة",
                  "lightingAndColorsAr": "بنفسجي وأزرق",
                  "effectsAndTransitionsAr": "قطع مباشر",
                  "promptStyleGuideEn": "medium shot slow zoom, neon purple lighting"
                }
              ]
            }
        """.trimIndent()

        val report = ReferenceVideoAnalyzer.parseAnalysisJson(
            rawJson = sampleJson,
            frameThumbPaths = listOf("/tmp/frame_1.jpg"),
            analysisModeAr = "تحليل لقطات مرجعية مستخرجة (1 إطارات)",
            modelUsed = "gemini-4-hydrogen",
        )
        assertEquals(1, report.characters.size)
        assertEquals("سترة سوداء وقميص أبيض", report.characters[0].clothingAndColorsAr)
        assertEquals(1, report.scenes.size)
        assertEquals(2.5f, report.scenes[0].durationSec, 0.01f)
        assertEquals("/tmp/frame_1.jpg", report.scenes[0].thumbnailPath)
        assertTrue(report.characterConsistencyAnchorEn.contains("black jacket"))
    }

    @Test
    fun `reference video store persists project, report, user script, and scene edits locally`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = ReferenceVideoProject(
            id = "ref_unit_1",
            sourceMeta = ReferenceSourceMeta(
                platform = ReferencePlatform.TIKTOK,
                sourceUrl = "https://www.tiktok.com/@demo/video/123",
                publicTitle = "مقطع تجريبي",
                downloadRestricted = true,
                noticeAr = "يرجى رفع الملف من هاتفك.",
            ),
            newScriptText = "سطر جديد من كتابة المستخدم",
            characterConsistencyAnchor = "woman in green scarf",
            lockSeedForConsistency = true,
            lockedSeed = 99123L,
            editableScenes = listOf(
                EditableReferenceScene(
                    id = "es_1",
                    orderIndex = 1,
                    titleAr = "المشهد 1",
                    userEventText = "سطر جديد من كتابة المستخدم",
                    dialogueText = "مرحباً",
                    cameraPreset = ReferenceCameraPreset.PAN,
                    expressionPreset = ReferenceExpressionPreset.HAPPY,
                    durationSec = 3.2f,
                    transitionPreset = ReferenceTransitionPreset.FADE,
                )
            ),
        )
        ReferenceVideoStore.save(context, original)
        val loaded = ReferenceVideoStore.load(context)
        assertNotNull(loaded)
        assertEquals("ref_unit_1", loaded!!.id)
        assertEquals(ReferencePlatform.TIKTOK, loaded.sourceMeta.platform)
        assertTrue(loaded.sourceMeta.downloadRestricted)
        assertEquals("سطر جديد من كتابة المستخدم", loaded.newScriptText)
        assertEquals("woman in green scarf", loaded.characterConsistencyAnchor)
        assertEquals(99123L, loaded.lockedSeed)
        assertEquals(ReferenceCameraPreset.PAN, loaded.editableScenes[0].cameraPreset)
        assertEquals(ReferenceExpressionPreset.HAPPY, loaded.editableScenes[0].expressionPreset)
        assertEquals(ReferenceTransitionPreset.FADE, loaded.editableScenes[0].transitionPreset)
        ReferenceVideoStore.clear(context)
        assertNull(ReferenceVideoStore.load(context))
    }

    @Test
    fun `stitcher reports honestly when no generated clips exist`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val out = ReferenceVideoStitcher.stitchSceneMp4s(
            inputFiles = emptyList(),
            outputFile = context.cacheDir.resolve("empty_out.mp4"),
        )
        assertNull(out.outputFile)
        assertEquals(0, out.stitchedCount)
        assertFalse(out.formatMismatch)
        assertTrue(out.messageAr.contains("لا توجد مشاهد"))
    }
}
