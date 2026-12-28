package com.example

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.AdminStatus
import com.example.data.AppCheckDiagnosticState
import com.example.data.DialectMode
import com.example.data.LammaPlatformRepository
import com.example.ui.screens.OwnerBrainScreen
import com.example.ui.screens.OwnerSettingsScreen
import com.example.ui.theme.LammaAiTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class AdminStatusDiagnosticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun ensureFirebaseApp(): Context {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:123456789:android:abcdef")
                    .setApiKey("AIzaSyTestKeyForUnitTestOnly1234567890")
                    .setProjectId("test-project-id")
                    .build(),
            )
        }
        return context
    }

    @Test
    fun `isValidAdminDocId matches firestore rules regex strictly`() {
        assertTrue(LammaPlatformRepository.isValidAdminDocId("AbCd1234_xyz-99"))
        assertFalse(LammaPlatformRepository.isValidAdminDocId(""))
        assertFalse(LammaPlatformRepository.isValidAdminDocId("bad/uid"))
        assertFalse(LammaPlatformRepository.isValidAdminDocId("uid with space"))
        assertFalse(LammaPlatformRepository.isValidAdminDocId("a".repeat(129)))
    }

    @Test
    fun `formatAdminFirestoreError returns actionable Arabic details and preserves real code reason`() {
        val dbId = "ai-studio-android-lammaai-90b1af2b-986e-47c7-99c4-da894957ee4e"
        val path = "admins/ownerUid123"

        val perm = LammaPlatformRepository.formatAdminFirestoreError("PERMISSION_DENIED", "Missing or insufficient permissions.", dbId, path)
        assertTrue(perm.contains(path))
        assertTrue(perm.contains(dbId))
        assertTrue(perm.contains("Missing or insufficient permissions."))

        val notFound = LammaPlatformRepository.formatAdminFirestoreError("NOT_FOUND", "Database not found.", dbId, path)
        assertTrue(notFound.contains(dbId))
        assertTrue(notFound.contains("Database not found."))

        val unauth = LammaPlatformRepository.formatAdminFirestoreError("UNAUTHENTICATED", "Token expired.", dbId, path)
        assertTrue(unauth.contains("Token expired."))
    }

    @Test
    fun `denialMessageAr distinguishes loading, real error, cache, and confirmed missing doc`() {
        val loading = AdminStatus(isOwner = false, checked = false, isRefreshing = true)
        assertTrue(loading.denialMessageAr().contains("جاري التحقق"))

        val err = AdminStatus(
            isOwner = false,
            checked = true,
            errorCode = "PERMISSION_DENIED",
            error = "Missing or insufficient permissions.",
            databaseId = "db-lamma",
            documentPath = "admins/u1",
        )
        assertTrue(err.denialMessageAr().contains("PERMISSION_DENIED"))
        assertTrue(err.denialMessageAr().contains("Missing or insufficient permissions."))

        val cached = AdminStatus(
            isOwner = false,
            checked = true,
            fromCache = true,
            databaseId = "db-lamma",
            documentPath = "admins/u1",
        )
        assertTrue(cached.denialMessageAr().contains("Cache"))

        val missing = AdminStatus(
            isOwner = false,
            checked = true,
            fromCache = false,
            databaseId = "db-lamma",
            documentPath = "admins/u1",
        )
        assertTrue(missing.denialMessageAr().contains("غير موجودة على الخادم"))
        assertTrue(missing.denialMessageAr().contains("admins/u1"))
    }

    @Test
    fun `OwnerSettingsScreen shows real Firestore error and never masks it as pending approval`() {
        val context = ensureFirebaseApp()
        var refreshClicked = false
        val dbId = "ai-studio-android-lammaai-90b1af2b-986e-47c7-99c4-da894957ee4e"
        val uid = "ownerTestUid987"
        val status = AdminStatus(
            isOwner = false,
            checked = true,
            errorCode = "PERMISSION_DENIED",
            error = "Missing or insufficient permissions.",
            databaseId = dbId,
            documentPath = "admins/$uid",
            checkedAtLabel = "12:00:00",
        )

        composeRule.setContent {
            LammaAiTheme {
                OwnerSettingsScreen(
                    displayName = "Zober",
                    email = "zoberlberah06@gmail.com",
                    photoUrl = null,
                    isOwner = status.isOwner,
                    adminStatus = status,
                    currentUserUid = uid,
                    onRefreshAdminStatus = { refreshClicked = true },
                    dialectMode = DialectMode.LIBYAN,
                    voiceEnabled = false,
                    memoryCount = 2,
                    appCheckState = AppCheckDiagnosticState(),
                    isProbingAppCheck = false,
                    onProbeAppCheck = {},
                    onSelectDialect = {},
                    onToggleVoice = {},
                    onOpenTab = {},
                    onSaveBackupNow = {},
                    onSignOut = {},
                    onShowMessage = {},
                )
            }
        }

        composeRule.onNodeWithText("فشل التحقق (PERMISSION_DENIED)").assertIsDisplayed()
        composeRule.onNodeWithText("بانتظار اعتماد admins/{uid}").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_owner_error_text").assertIsDisplayed()
        composeRule.onNodeWithText("قاعدة البيانات: $dbId").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_refresh_owner_button").performScrollTo().performClick()
        assertTrue(refreshClicked)

        composeRule.onNodeWithTag("settings_copy_uid_button").performScrollTo().performClick()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(uid, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun `OwnerSettingsScreen displays verified owner badge and role when snap exists`() {
        ensureFirebaseApp()
        val status = AdminStatus(
            isOwner = true,
            checked = true,
            role = "owner",
            fromCache = false,
            databaseId = "ai-studio-android-lammaai-90b1af2b-986e-47c7-99c4-da894957ee4e",
            documentPath = "admins/realOwnerUid",
        )
        composeRule.setContent {
            LammaAiTheme {
                OwnerSettingsScreen(
                    displayName = "Zober",
                    email = "zoberlberah06@gmail.com",
                    photoUrl = null,
                    isOwner = true,
                    adminStatus = status,
                    currentUserUid = "realOwnerUid",
                    dialectMode = DialectMode.LIBYAN,
                    voiceEnabled = false,
                    memoryCount = 5,
                    appCheckState = AppCheckDiagnosticState(),
                    isProbingAppCheck = false,
                    onProbeAppCheck = {},
                    onSelectDialect = {},
                    onToggleVoice = {},
                    onOpenTab = {},
                    onSaveBackupNow = {},
                    onSignOut = {},
                    onShowMessage = {},
                )
            }
        }

        composeRule.onNodeWithTag("settings_creator_verified_badge").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("صانع ✓ توثيق • owner").assertIsDisplayed()
    }

    @Test
    fun `OwnerBrainScreen denied view displays real Firestore error and retry action`() {
        var retryCalled = false
        val status = AdminStatus(
            isOwner = false,
            checked = true,
            errorCode = "UNAVAILABLE",
            error = "Network unreachable.",
            databaseId = "ai-studio-android-lammaai-90b1af2b-986e-47c7-99c4-da894957ee4e",
            documentPath = "admins/ownerTestUid",
        )
        composeRule.setContent {
            LammaAiTheme {
                OwnerBrainScreen(
                    isOwner = false,
                    adminStatus = status,
                    onRefreshAdminStatus = { retryCalled = true },
                    isBusy = false,
                    proposal = null,
                    teamCount = 0,
                    memoryCount = 0,
                    projectCount = 0,
                    contentCount = 0,
                    socialCount = 0,
                    reportCount = 0,
                    workingServicesCount = 0,
                    totalServicesCount = 0,
                    tasks = emptyList(),
                    auditLogs = emptyList(),
                    onOpenSocialPermissions = {},
                    onOpenServiceControl = {},
                    onOpenPerformanceReports = {},
                    onSubmitCommand = {},
                    onApproveProposal = {},
                    onDismissProposal = {},
                    onCancelTask = {},
                    onScheduleTestTask = {},
                )
            }
        }

        composeRule.onNodeWithText("تعذر التحقق من صلاحية الصانع (UNAVAILABLE)").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_brain_retry_button").performClick()
        assertTrue(retryCalled)
    }

    @Test
    fun `OwnerSettingsScreen temporary diagnostic box displays all runtime fields and copies report`() {
        val context = ensureFirebaseApp()
        val projectId = "gen-lang-client-0626398846"
        val dbId = "ai-studio-android-lammaai-90b1af2b-986e-47c7-99c4-da894957ee4e"
        val uid = "uUJjSUnkZ5byEwqRshnT08PKbTx1"
        val fullPath = "projects/$projectId/databases/$dbId/documents/admins/$uid"
        val status = AdminStatus(
            isOwner = true,
            checked = true,
            role = "owner",
            fromCache = false,
            databaseId = dbId,
            documentPath = "admins/$uid",
            projectId = projectId,
            runtimeUid = uid,
            fullReadPath = fullPath,
            snapExists = true,
            fieldCount = 2,
            fieldNames = listOf("email", "role"),
            errorCode = null,
            rawFirebaseError = null,
            checkedAtLabel = "12:34:56",
        )

        composeRule.setContent {
            LammaAiTheme {
                OwnerSettingsScreen(
                    displayName = "Zober",
                    email = "zoberlberah06@gmail.com",
                    photoUrl = null,
                    isOwner = true,
                    adminStatus = status,
                    currentUserUid = uid,
                    dialectMode = DialectMode.LIBYAN,
                    voiceEnabled = false,
                    memoryCount = 1,
                    appCheckState = AppCheckDiagnosticState(),
                    isProbingAppCheck = false,
                    onProbeAppCheck = {},
                    onSelectDialect = {},
                    onToggleVoice = {},
                    onOpenTab = {},
                    onSaveBackupNow = {},
                    onSignOut = {},
                    onShowMessage = {},
                )
            }
        }

        composeRule.onNodeWithTag("diag_project_id").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_database_id").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_current_uid").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_full_path").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_snap_exists").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_fields").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_raw_error").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_copy_diagnostic_button").performScrollTo().performClick()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("projectId=$projectId"))
        assertTrue(copied.contains("databaseId=$dbId"))
        assertTrue(copied.contains("currentUser.uid=$uid"))
        assertTrue(copied.contains("fullReadPath=$fullPath"))
        assertTrue(copied.contains("snap.exists()=true"))
        assertTrue(copied.contains("fieldCount=2"))
        assertTrue(copied.contains("fieldNames=email, role"))
    }
}
