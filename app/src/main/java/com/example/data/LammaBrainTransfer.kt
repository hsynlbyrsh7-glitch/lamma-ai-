package com.example.data

import org.json.JSONArray
import org.json.JSONObject

data class LammaBrainBundle(
    val memories: List<ImportedMemory> = emptyList(),
    val teams: List<ImportedTeam> = emptyList(),
    val projects: List<ImportedProject> = emptyList(),
    val contentItems: List<ImportedContent> = emptyList(),
    val socialDrafts: List<ImportedSocial> = emptyList(),
    val researchItems: List<ImportedResearch> = emptyList(),
)

data class ImportedMemory(val title: String, val content: String, val category: MemoryCategory)
data class ImportedTeam(val name: String, val description: String, val members: List<TeamMemberConfig>)
data class ImportedProject(val name: String, val projectType: String, val status: String, val summary: String)
data class ImportedContent(val title: String, val contentType: String, val body: String)
data class ImportedSocial(val platform: String, val title: String, val caption: String, val mediaNote: String, val status: String, val scheduledAtLabel: String)
data class ImportedResearch(val title: String, val url: String, val summary: String, val sourceType: String)

object LammaBrainTransfer {
    private const val FORMAT_VERSION = 2

    fun exportToJson(
        memories: List<MemoryItem>,
        teams: List<AgentTeam>,
        projects: List<ProjectRecord>,
        contentItems: List<ContentItem>,
        socialDrafts: List<SocialDraft>,
        researchItems: List<ResearchItem>,
    ): String {
        val root = JSONObject()
        root.put("format", "LAMMA_BRAIN")
        root.put("version", FORMAT_VERSION)
        root.put("exportedAtMillis", System.currentTimeMillis())

        val memArr = JSONArray()
        memories.forEach { m ->
            memArr.put(JSONObject().apply {
                put("title", m.title)
                put("content", m.content)
                put("category", m.category)
            })
        }
        root.put("memories", memArr)

        val teamArr = JSONArray()
        teams.forEach { t ->
            val membersArr = JSONArray()
            t.members.forEach { member ->
                membersArr.put(JSONObject().apply {
                    put("roleId", member.roleId)
                    put("nameAr", member.nameAr)
                    put("instructions", member.instructions)
                })
            }
            teamArr.put(JSONObject().apply {
                put("name", t.name)
                put("description", t.description)
                put("members", membersArr)
            })
        }
        root.put("teams", teamArr)

        val projArr = JSONArray()
        projects.forEach { p ->
            projArr.put(JSONObject().apply {
                put("name", p.name)
                put("projectType", p.projectType)
                put("status", p.status)
                put("summary", p.summary)
            })
        }
        root.put("projects", projArr)

        val cntArr = JSONArray()
        contentItems.forEach { c ->
            cntArr.put(JSONObject().apply {
                put("title", c.title)
                put("contentType", c.contentType)
                put("body", c.body)
            })
        }
        root.put("content_items", cntArr)

        val socArr = JSONArray()
        socialDrafts.forEach { s ->
            socArr.put(JSONObject().apply {
                put("platform", s.platform)
                put("title", s.title)
                put("caption", s.caption)
                put("mediaNote", s.mediaNote)
                put("status", s.status)
                put("scheduledAtLabel", s.scheduledAtLabel)
            })
        }
        root.put("social_drafts", socArr)

        val resArr = JSONArray()
        researchItems.forEach { r ->
            resArr.put(JSONObject().apply {
                put("title", r.title)
                put("url", r.url)
                put("summary", r.summary)
                put("sourceType", r.sourceType)
            })
        }
        root.put("research", resArr)

        return root.toString(2)
    }

    fun parseFromJson(rawJson: String): Result<LammaBrainBundle> = runCatching {
        require(rawJson.length <= 2_000_000) { "حجم الملف أكبر من المسموح به (2MB)." }
        val root = JSONObject(rawJson)
        val format = root.optString("format", "")
        require(format == "LAMMA_BRAIN") { "هذا الملف ليس نسخة LAMMA_BRAIN صالحة." }

        val memories = mutableListOf<ImportedMemory>()
        root.optJSONArray("memories")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 150)) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title").trim().take(100)
                val content = o.optString("content").trim().take(4000)
                if (title.isNotEmpty() && content.isNotEmpty()) {
                    memories.add(ImportedMemory(title, content, MemoryCategory.fromRaw(o.optString("category"))))
                }
            }
        }

        val teams = mutableListOf<ImportedTeam>()
        root.optJSONArray("teams")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 30)) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim().take(100)
                val membersArr = o.optJSONArray("members") ?: continue
                val members = mutableListOf<TeamMemberConfig>()
                for (j in 0 until minOf(membersArr.length(), 12)) {
                    val m = membersArr.optJSONObject(j) ?: continue
                    val roleId = LammaAgent.fromId(m.optString("roleId")).id
                    val nameAr = m.optString("nameAr").trim().take(60)
                    val instructions = m.optString("instructions").trim().take(600)
                    if (nameAr.isNotEmpty()) members.add(TeamMemberConfig(roleId, nameAr, instructions))
                }
                if (name.isNotEmpty() && members.isNotEmpty()) {
                    teams.add(ImportedTeam(name, o.optString("description").trim().take(500), members))
                }
            }
        }

        val projects = mutableListOf<ImportedProject>()
        root.optJSONArray("projects")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 50)) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim().take(120)
                if (name.isNotEmpty()) {
                    projects.add(
                        ImportedProject(
                            name = name,
                            projectType = ProjectType.fromRaw(o.optString("projectType")).name,
                            status = o.optString("status").takeIf { it in setOf("ACTIVE", "REVIEWED", "ARCHIVED") } ?: "ACTIVE",
                            summary = o.optString("summary").trim().take(4000),
                        )
                    )
                }
            }
        }

        val contentItems = mutableListOf<ImportedContent>()
        root.optJSONArray("content_items")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 80)) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title").trim().take(140)
                val body = o.optString("body").trim().take(8000)
                if (title.isNotEmpty() && body.isNotEmpty()) {
                    contentItems.add(
                        ImportedContent(title, ContentType.fromRaw(o.optString("contentType")).name, body)
                    )
                }
            }
        }

        val socialDrafts = mutableListOf<ImportedSocial>()
        root.optJSONArray("social_drafts")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 80)) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title").trim().take(140)
                val caption = o.optString("caption").trim().take(5000)
                if (title.isNotEmpty() && caption.isNotEmpty()) {
                    socialDrafts.add(
                        ImportedSocial(
                            platform = SocialPlatform.fromRaw(o.optString("platform")).name,
                            title = title,
                            caption = caption,
                            mediaNote = o.optString("mediaNote").trim().take(500),
                            status = SocialDraftStatus.fromRaw(o.optString("status")).name,
                            scheduledAtLabel = o.optString("scheduledAtLabel").trim().take(80),
                        )
                    )
                }
            }
        }

        val researchItems = mutableListOf<ImportedResearch>()
        root.optJSONArray("research")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 80)) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title").trim().take(160)
                val summary = o.optString("summary").trim().take(8000)
                if (title.isNotEmpty() && summary.isNotEmpty()) {
                    researchItems.add(
                        ImportedResearch(
                            title = title,
                            url = o.optString("url").trim().take(1000),
                            summary = summary,
                            sourceType = o.optString("sourceType").takeIf {
                                it in setOf("URL_SUMMARY", "IMAGE_ANALYSIS", "COMPARISON", "NOTE")
                            } ?: "NOTE",
                        )
                    )
                }
            }
        }

        LammaBrainBundle(memories, teams, projects, contentItems, socialDrafts, researchItems)
    }
}
