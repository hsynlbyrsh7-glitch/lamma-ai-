package com.example

import com.example.data.BusinessToolMode
import com.example.data.CodeStudioMode
import com.example.data.ExecutionFeasibility
import com.example.data.Phase3To9Router
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.UniversalTaskEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3To9RouterTest {

    @Test
    fun routesArabicAndLibyanCommandsToAllFivePhase3To9Tools() {
        assertEquals("business_hub", Phase3To9Router.detectTool("جهز لي خطة مشروع متجر إلكتروني")?.toolName)
        assertEquals("code_studio", Phase3To9Router.detectTool("افتح استوديو الكود وراجع هذا kotlin snippet")?.toolName)
        assertEquals("automations_hub", Phase3To9Router.detectTool("سوّي لي أتمتة وتذكير دوري يومي")?.toolName)
        assertEquals("executive_dashboard", Phase3To9Router.detectTool("اعرض مؤشرات لوحة القيادة التنفيذية")?.toolName)
        assertEquals("security_audit", Phase3To9Router.detectTool("شغّل فحص أمني شامل للنظام")?.toolName)
    }

    @Test
    fun infersBusinessAndCodeModesAccurately() {
        assertEquals(BusinessToolMode.CLIENT_PROPOSAL, Phase3To9Router.inferBusinessMode("جهز عرض سعر للعميل"))
        assertEquals(BusinessToolMode.MEETING_MINUTES, Phase3To9Router.inferBusinessMode("حلل محضر الاجتماع"))
        assertEquals(BusinessToolMode.KPI_FRAMEWORK, Phase3To9Router.inferBusinessMode("اقترح مؤشرات KPI"))
        assertEquals(BusinessToolMode.OPERATIONS_SOP, Phase3To9Router.inferBusinessMode("اكتب دليل تشغيل SOP"))
        assertEquals(BusinessToolMode.PROJECT_PLAN, Phase3To9Router.inferBusinessMode("مشروع تطبيق جديد"))

        assertEquals(CodeStudioMode.SECURITY_AUDIT, Phase3To9Router.inferCodeMode("فحص امني للكود"))
        assertEquals(CodeStudioMode.DEBUG, Phase3To9Router.inferCodeMode("اصلح خطأ stack trace"))
        assertEquals(CodeStudioMode.EXPLAIN, Phase3To9Router.inferCodeMode("اشرح الدالة"))
        assertEquals(CodeStudioMode.REFACTOR, Phase3To9Router.inferCodeMode("نظم وحسن refactor"))
        assertEquals(CodeStudioMode.GENERATE, Phase3To9Router.inferCodeMode("اكتب دالة فرز"))
    }

    @Test
    fun universalTaskEngineRespectsServiceGateForPhase3To9Tools() {
        val controls = mapOf(
            ServiceGate.APK_BUILDER to ServiceControlRecord(serviceId = ServiceGate.APK_BUILDER, enabled = false),
        )
        val specs = UniversalTaskEngine.buildSpecsFromCommand("راجع الكود وأصلحه في استوديو الكود", controls)
        val codeStep = specs.firstOrNull { it.toolName == "code_studio" }
        assertNotNull(codeStep)
        assertEquals(ExecutionFeasibility.BLOCKED_BY_SERVICE, codeStep?.feasibility)
        assertTrue(specs.isNotEmpty())
    }
}
