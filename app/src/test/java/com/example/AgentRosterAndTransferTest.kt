package com.example

import com.example.data.AgentRoster
import com.example.data.AgentTeam
import com.example.data.ContentItem
import com.example.data.LammaBrainTransfer
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.ProjectRecord
import com.example.data.ResearchItem
import com.example.data.SocialDraft
import com.example.data.TeamMemberConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentRosterAndTransferTest {

    private val deployedRulesAgentIds = setOf(
        "assistant",
        "orchestrator",
        "agents",
        "research",
        "developer",
        "designer",
        "creative",
        "marketing",
        "video",
        "analyst",
    )

    @Test
    fun nineRoles_allMapOntoDeployedFirestoreAgentIds() {
        val roles = AgentRoster.nineRoles
        assertEquals(9, roles.size)
        assertEquals(9, roles.map { it.roleKey }.toSet().size)
        roles.forEach { role ->
            assertTrue(
                "Invalid Firestore agentId '${role.firestoreAgent.id}' for role '${role.roleKey}'",
                role.firestoreAgent.id in deployedRulesAgentIds,
            )
            assertTrue(role.titleAr.isNotBlank())
            assertTrue(role.instructionsAr.isNotBlank())
        }
        val teamMembers = AgentRoster.asCoreTeamMembers()
        assertEquals(9, teamMembers.size)
        assertEquals("creative", AgentRoster.resolve("content").firestoreAgent.id)
        assertEquals("marketing", AgentRoster.resolve("social_manager").firestoreAgent.id)
    }

    @Test
    fun lammaBrainTransfer_roundTripsJsonAndRejectsInvalidFormat() {
        val json = LammaBrainTransfer.exportToJson(
            memories = listOf(MemoryItem(id = "m1", title = "تفضيل", content = "ليبي مختصر", category = MemoryCategory.PREFERENCE.name)),
            teams = listOf(
                AgentTeam(
                    id = "t1",
                    name = "فريق الإطلاق",
                    description = "اختبار",
                    members = listOf(TeamMemberConfig("orchestrator", "المدير", "وزع المهام")),
                )
            ),
            projects = listOf(ProjectRecord(id = "p1", name = "LAMMA AI", projectType = "ANDROID_ZIP", status = "ACTIVE", summary = "ملخص")),
            contentItems = listOf(ContentItem(id = "c1", title = "نص", contentType = "SCRIPT", body = "محتوى تجريبي")),
            socialDrafts = listOf(SocialDraft(id = "s1", platform = "FACEBOOK", title = "منشور", caption = "نص المنشور", status = "DRAFT")),
            researchItems = listOf(ResearchItem(id = "r1", title = "بحث", url = "https://example.com", summary = "ملخص", sourceType = "URL_SUMMARY")),
        )

        val parsed = LammaBrainTransfer.parseFromJson(json)
        assertTrue(parsed.isSuccess)
        val bundle = parsed.getOrThrow()
        assertEquals(1, bundle.memories.size)
        assertEquals(1, bundle.teams.size)
        assertEquals(1, bundle.projects.size)
        assertEquals(1, bundle.contentItems.size)
        assertEquals(1, bundle.socialDrafts.size)
        assertEquals(1, bundle.researchItems.size)

        val bad = LammaBrainTransfer.parseFromJson("""{"format":"OTHER","memories":[]}""")
        assertTrue(bad.isFailure)
    }
}
