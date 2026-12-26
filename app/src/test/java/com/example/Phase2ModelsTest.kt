package com.example

import com.example.data.AgentWorkspaceState
import com.example.data.IdeaLabMode
import com.example.data.MarketingToolMode
import com.example.data.SearchScope
import com.example.data.TranslationLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2ModelsTest {

    @Test
    fun workspaceFontSizeClampsWithinReadableBounds() {
        val state = AgentWorkspaceState()
        assertEquals(AgentWorkspaceState.MIN_FONT_SIZE_SP, state.withClampedFontSize(4f).fontSizeSp, 0.01f)
        assertEquals(AgentWorkspaceState.MAX_FONT_SIZE_SP, state.withClampedFontSize(55f).fontSizeSp, 0.01f)
        assertEquals(20f, state.withClampedFontSize(20f).fontSizeSp, 0.01f)
    }

    @Test
    fun translationLanguagesIncludeFushaLibyanEnglishAndValidLocales() {
        val langs = TranslationLanguage.entries
        assertTrue(langs.size >= 8)
        assertTrue(langs.contains(TranslationLanguage.ARABIC_FUSHA))
        assertTrue(langs.contains(TranslationLanguage.ARABIC_LIBYAN))
        assertTrue(langs.contains(TranslationLanguage.ENGLISH))
        langs.forEach { lang ->
            assertTrue(lang.toTtsLocale().language.isNotBlank())
        }
    }

    @Test
    fun phase2ModeEnumsContainRequiredCapabilities() {
        assertTrue(MarketingToolMode.entries.contains(MarketingToolMode.LAMMA_STORE_PLAN))
        assertEquals(5, SearchScope.entries.size)
        assertEquals(4, IdeaLabMode.entries.size)
    }
}
