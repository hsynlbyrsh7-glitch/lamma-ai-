package com.example

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppCheckDebugTokenSource
import com.example.data.AppCheckDiagnosticState
import com.example.data.AppCheckProviderMode
import com.example.data.DEBUG_TOKEN_EXTRA
import com.example.data.DialectMode
import com.example.data.persistDebugTokenFromIntent
import com.example.ui.screens.OwnerSettingsScreen
import com.example.ui.theme.LammaAiTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class OwnerSettingsAppProtectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app protection section displays controls and copies token without showing it on screen`() {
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
        val secretToken = "unit-test-secret-token-99887766"
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        persistDebugTokenFromIntent(
            context = context,
            persistenceKey = persistenceKey,
            intent = Intent().putExtra(DEBUG_TOKEN_EXTRA, secretToken),
        )

        var probeCalled = false
        var lastMessage = ""
        composeRule.setContent {
            LammaAiTheme {
                OwnerSettingsScreen(
                    displayName = "المالك",
                    email = "owner@example.com",
                    photoUrl = null,
                    isOwner = true,
                    dialectMode = DialectMode.LIBYAN,
                    voiceEnabled = false,
                    memoryCount = 3,
                    appCheckState = AppCheckDiagnosticState(
                        providerMode = AppCheckProviderMode.DEBUG,
                        initialized = true,
                        debugTokenSource = AppCheckDebugTokenSource.LOCAL_STORE_ONLY,
                        storedTokenMasked = "unit-t••••7766",
                        lastTokenProbeOk = false,
                        lastTokenProbeError = "رفض Firebase رمز App Check الحالي (403).",
                    ),
                    isProbingAppCheck = false,
                    onProbeAppCheck = { probeCalled = true },
                    onSelectDialect = {},
                    onToggleVoice = {},
                    onOpenTab = {},
                    onSaveBackupNow = {},
                    onSignOut = {},
                    onShowMessage = { lastMessage = it },
                )
            }
        }

        composeRule.onNodeWithTag("settings_app_protection_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("حماية التطبيق").assertIsDisplayed()
        composeRule.onNodeWithText("حالة تسجيل الرمز: غير مسجّل أو مرفوض (403)").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_probe_appcheck_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(probeCalled)

        composeRule.onNodeWithTag("settings_copy_appcheck_debug_token").performScrollTo().assertIsDisplayed().performClick()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals(secretToken, copiedText)
        assertTrue(lastMessage.contains("دون عرضه"))

        // Neither the raw token nor masked characters may ever be displayed on screen.
        composeRule.onNodeWithText(secretToken, substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("unit-t••••7766", substring = true).assertDoesNotExist()
    }
}
