package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.DocumentTextReader
import com.example.data.InspectedProject
import com.example.data.LocalBackupInfo
import com.example.data.SafeFileSharing
import com.example.data.UiState
import com.example.data.ZipFileEntry
import com.example.data.ZipProjectInspector
import com.example.ui.screens.ApkBuilderScreen
import com.example.ui.screens.LocalPosterPreview
import com.example.ui.screens.LocalVideoPlayerPreview
import com.example.ui.screens.MemoriesScreen
import com.example.ui.theme.LammaAiTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class FileVisibilityFixTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun documentPickerUsesFlexibleMimeAndValidatesOctetStreamExtensions() {
        assertTrue(DocumentTextReader.PICKER_MIME_TYPES.contains("*/*"))
        assertTrue(DocumentTextReader.SUPPORTED_MIME_TYPES.contains("application/octet-stream"))
        assertTrue(DocumentTextReader.isSupportedMimeOrName("application/octet-stream", "notes.md"))
        assertTrue(DocumentTextReader.isSupportedMimeOrName("application/octet-stream", "backup.json"))
        assertTrue(DocumentTextReader.isSupportedMimeOrName("", "trace.log"))
        assertFalse(DocumentTextReader.isSupportedMimeOrName("application/octet-stream", "report.pdf"))

        val mdResult = DocumentTextReader.decodeStream(
            inputStream = ByteArrayInputStream("# عنوان\nمحتوى".toByteArray(StandardCharsets.UTF_8)),
            displayName = "notes.md",
            mimeType = "application/octet-stream",
        )
        assertTrue(mdResult.isSuccess)
    }

    @Test
    fun safeFileSharingFormatsSizesAndRestrictsPrivatePaths() {
        assertEquals("512 B", SafeFileSharing.formatFileSize(512))
        assertEquals("2.0 KB", SafeFileSharing.formatFileSize(2048))
        assertEquals("1.50 MB", SafeFileSharing.formatFileSize(1_572_864))

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val backupDir = File(context.filesDir, "lamma_backups").apply { mkdirs() }
        val studioDir = File(context.filesDir, "social_studio").apply { mkdirs() }
        val backupFile = File(backupDir, "test_backup.json").apply { writeText("{}") }
        val studioFile = File(studioDir, "poster.png").apply { writeText("png") }
        val secretFile = File(context.filesDir, "other_secret.txt").apply { writeText("secret") }
        val traversal = File(backupDir, "../other_secret.txt")

        try {
            assertTrue(SafeFileSharing.isAllowedPrivateFile(context, backupFile))
            assertTrue(SafeFileSharing.isAllowedPrivateFile(context, studioFile))
            assertFalse(SafeFileSharing.isAllowedPrivateFile(context, secretFile))
            assertFalse(SafeFileSharing.isAllowedPrivateFile(context, traversal))
        } finally {
            backupFile.delete()
            studioFile.delete()
            secretFile.delete()
        }
    }

    @Test
    fun zipInspectorRejectsEmptyNonZipFileHonestly() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val fakeFile = File(context.cacheDir, "not_a_zip.txt").apply { writeText("hello world") }
        try {
            val res = ZipProjectInspector.inspectZip(context, android.net.Uri.fromFile(fakeFile), "not_a_zip.txt")
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull()?.message.orEmpty().contains("ZIP"))
        } finally {
            fakeFile.delete()
        }
    }

    @Test
    fun apkBuilderShowsMoreThanSixtyFilesAndBinaryFileDetailsDialog() {
        val entries = (1..95).map { idx ->
            if (idx == 1) {
                ZipFileEntry(
                    path = "assets/logo.png",
                    sizeBytes = 4096,
                    snippet = null,
                    previewUnavailableReason = "ملف ثنائي أو بصيغة غير نصية (png) — لا تتوفر معاينة نصية مباشرة.",
                )
            } else {
                ZipFileEntry(
                    path = "app/src/File$idx.kt",
                    sizeBytes = 1200,
                    snippet = "class File$idx",
                )
            }
        }
        val project = InspectedProject(
            archiveName = "sample_app.zip",
            totalEntries = 95,
            totalBytesRead = 100_000,
            files = entries,
            findings = emptyList(),
            codeContextForAi = "",
            truncatedAtLimit = true,
        )

        composeRule.setContent {
            LammaAiTheme {
                ApkBuilderScreen(
                    isBusy = false,
                    inspectedProject = project,
                    aiReview = "",
                    savedProjects = emptyList(),
                    onImportZip = { _, _ -> },
                    onRunAiReview = {},
                    onDeleteProject = {},
                    onShowMessage = {},
                )
            }
        }

        composeRule.onNodeWithTag("zip_limit_warning").assertIsDisplayed()
        composeRule.onNodeWithText("assets/logo.png").performScrollTo().performClick()
        composeRule.onNodeWithText("إغلاق").assertIsDisplayed()
        composeRule.onNodeWithText("إغلاق").performClick()

        composeRule.onNodeWithTag("apk_builder_list").performScrollToNode(hasTestTag("zip_show_all_button"))
        composeRule.onNodeWithTag("zip_show_all_button").performClick()
        composeRule.onNodeWithTag("apk_builder_list").performScrollToNode(hasTestTag("zip_files_counter"))
        composeRule.onNodeWithText("ملفات المشروع (عرض 95 من 95)").assertIsDisplayed()
    }

    @Test
    fun memoriesScreenDisplaysAllFiveLocalBackupsWithExportAndShare() {
        val backups = (1..5).map { idx ->
            LocalBackupInfo(
                fileName = "lamma_brain_backup_$idx.json",
                sizeBytes = 2048L * idx,
                createdAtMillis = 1_700_000_000_000L + idx * 60_000L,
                path = "/tmp/lamma_brain_backup_$idx.json",
            )
        }

        composeRule.setContent {
            LammaAiTheme {
                MemoriesScreen(
                    memoriesState = UiState.Success(emptyList()),
                    onSaveMemory = { _, _, _, _ -> },
                    onDeleteMemory = {},
                    onExportJson = { "{}" },
                    onImportJson = {},
                    onShowMessage = {},
                    localBackups = backups,
                )
            }
        }

        composeRule.onNodeWithTag("local_backups_header").assertIsDisplayed()
        composeRule.onNodeWithTag("export_backup_lamma_brain_backup_5.json").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("share_backup_lamma_brain_backup_5.json").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun mediaPreviewsShowMissingFileCardInsteadOfDisappearingSilently() {
        composeRule.setContent {
            LammaAiTheme {
                androidx.compose.foundation.layout.Column {
                    LocalPosterPreview(filePath = "/nonexistent/poster_missing.png")
                    LocalVideoPlayerPreview(filePath = "/nonexistent/video_missing.mp4")
                }
            }
        }

        composeRule.onNodeWithTag("missing_poster_card").assertIsDisplayed()
        composeRule.onNodeWithTag("missing_video_card").assertIsDisplayed()
    }
}
