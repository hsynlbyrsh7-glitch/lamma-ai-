package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.AppCheckDiagnosticState
import com.example.data.DialectMode
import com.example.ui.AppTab
import com.example.ui.screens.OwnerSettingsScreen
import com.example.ui.theme.LammaAiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class HalaSettingsSectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `hala section displays cleanly and buttons trigger greeting and chat navigation`() {
        var lastMessage = ""
        var openedTab: AppTab? = null

        composeRule.setContent {
            LammaAiTheme {
                OwnerSettingsScreen(
                    displayName = "الصانع",
                    email = "owner@example.com",
                    photoUrl = null,
                    isOwner = true,
                    dialectMode = DialectMode.LIBYAN,
                    voiceEnabled = false,
                    memoryCount = 2,
                    appCheckState = AppCheckDiagnosticState(),
                    isProbingAppCheck = false,
                    onProbeAppCheck = {},
                    onSelectDialect = {},
                    onToggleVoice = {},
                    onOpenTab = { openedTab = it },
                    onSaveBackupNow = {},
                    onSignOut = {},
                    onShowMessage = { lastMessage = it },
                )
            }
        }

        composeRule.onNodeWithTag("settings_hala_card").assertIsDisplayed()
        composeRule.onNodeWithText("هلا").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hala_greet_button").assertIsDisplayed().performClick()
        assertTrue(lastMessage.contains("هلا بيك"))
        composeRule.onNodeWithTag("settings_hala_greet_chip").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_hala_open_chat_button").assertIsDisplayed().performClick()
        assertEquals(AppTab.CHAT, openedTab)
    }
}
