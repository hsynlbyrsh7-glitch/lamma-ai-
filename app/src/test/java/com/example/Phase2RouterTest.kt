package com.example

import com.example.data.IdeaLabMode
import com.example.data.MarketingToolMode
import com.example.data.Phase2Router
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.UniversalTaskEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2RouterTest {

    @Test
    fun routesLibyanAndArabicTranslationCommands() {
        val route = Phase2Router.detectPhase2Tool("ترجم لي النص هذا بالانجليزي لو سمحت")
        assertNotNull(route)
        assertEquals("smart_translate", route!!.toolName)
        assertEquals(ServiceGate.MAIN_AI, route.serviceId)
    }

    @Test
    fun routesSmartSummaryCommands() {
        val route = Phase2Router.detectPhase2Tool("لخص لي تفريغ فيديو الاجتماع وطلع التوصيات")
        assertNotNull(route)
        assertEquals("smart_summary", route!!.toolName)
        assertEquals("research", route.agentRoleKey)
    }

    @Test
    fun routesSmartMarketingAndLammaStoreMode() {
        val cmd = "أريد خطة تسويق كاملة لـ متجر لَمّة في ليبيا"
        val route = Phase2Router.detectPhase2Tool(cmd)
        assertNotNull(route)
        assertEquals("smart_marketing", route!!.toolName)
        assertEquals(MarketingToolMode.LAMMA_STORE_PLAN, Phase2Router.inferMarketingMode(cmd))
    }

    @Test
    fun infersMarketingAndIdeaLabModesAccurately() {
        assertEquals(MarketingToolMode.COMPETITORS, Phase2Router.inferMarketingMode("تحليل المنافسين"))
        assertEquals(MarketingToolMode.AD_COPY, Phase2Router.inferMarketingMode("اكتب إعلان قوي"))
        assertEquals(MarketingToolMode.CAMPAIGN, Phase2Router.inferMarketingMode("خطط حملة إطلاق"))

        assertEquals(IdeaLabMode.RISKS_COSTS, Phase2Router.inferIdeaLabMode("شنو المخاطر والتكاليف للمشروع؟"))
        assertEquals(IdeaLabMode.COMPARE_SOLUTIONS, Phase2Router.inferIdeaLabMode("قارن بين البدائل المتاحة"))
        assertEquals(IdeaLabMode.ROADMAP, Phase2Router.inferIdeaLabMode("أعطني خارطة طريق تنفيذية"))
        assertEquals(IdeaLabMode.FEASIBILITY, Phase2Router.inferIdeaLabMode("دراسة جدوى تطبيق توصيل"))
    }

    @Test
    fun routesUniversalSearchGatewayAndWorkspace() {
        assertEquals("universal_search", Phase2Router.detectPhase2Tool("ابحث عن أسعار ومصادر السماعات")?.toolName)
        assertEquals("tools_gateway", Phase2Router.detectPhase2Tool("اعرض حالة النماذج وبوابة الأدوات")?.toolName)
        assertEquals("agent_workspace", Phase2Router.detectPhase2Tool("افتح مساحة العمل الكاملة")?.toolName)
        assertNull(Phase2Router.detectPhase2Tool("مرحبا كيف حالك اليوم"))
    }

    @Test
    fun universalTaskEngineIntegratesPhase2Specs() {
        val specs = UniversalTaskEngine.buildSpecsFromCommand(
            command = "دراسة جدوى لمشروع منصة تعليمية",
            controls = mapOf(ServiceGate.MAIN_AI to ServiceControlRecord(serviceId = ServiceGate.MAIN_AI, enabled = true)),
        )
        assertTrue(specs.any { it.toolName == "idea_lab" && it.agentRoleKey == "analyst" })
    }

    @Test
    fun universalTaskEngineRespectsDisabledServiceForPhase2() {
        val specs = UniversalTaskEngine.buildSpecsFromCommand(
            command = "اكتب حملة تسويق",
            controls = mapOf(ServiceGate.CONTENT_STUDIO to ServiceControlRecord(serviceId = ServiceGate.CONTENT_STUDIO, enabled = false)),
        )
        val marketingSpec = specs.firstOrNull { it.toolName == "smart_marketing" }
        assertNotNull(marketingSpec)
        assertEquals(com.example.data.ExecutionFeasibility.BLOCKED_BY_SERVICE, marketingSpec!!.feasibility)
    }
}
