package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Private app-storage persistence for the Social Management Approval Queue
 * so produced PNG/MP4 previews and owner approval states survive app restarts
 * without touching firestore.rules or requiring storage permissions.
 */
object SocialApprovalStore {
    private const val FILE_NAME = "social_approval_queue_v1.json"
    private const val MAX_ITEMS = 60

    suspend fun load(context: Context): List<SocialApprovalItem> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        SocialApprovalItem(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            platform = o.optString("platform", SocialPlatform.FACEBOOK.name),
                            isVideo = o.optBoolean("isVideo", false),
                            caption = o.optString("caption"),
                            mediaFilePath = o.optString("mediaFilePath"),
                            posterPreviewPath = o.optString("posterPreviewPath"),
                            audioIncluded = o.optBoolean("audioIncluded", false),
                            audioNote = o.optString("audioNote"),
                            status = o.optString("status", SocialApprovalStatus.WAITING_APPROVAL.name),
                            scheduledLabel = o.optString("scheduledLabel"),
                            publishedPostId = o.optString("publishedPostId"),
                            createdAtLabel = o.optString("createdAtLabel"),
                            complianceSummary = o.optString("complianceSummary"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun save(context: Context, items: List<SocialApprovalItem>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            items.take(MAX_ITEMS).forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("platform", item.platform)
                        put("isVideo", item.isVideo)
                        put("caption", item.caption)
                        put("mediaFilePath", item.mediaFilePath)
                        put("posterPreviewPath", item.posterPreviewPath)
                        put("audioIncluded", item.audioIncluded)
                        put("audioNote", item.audioNote)
                        put("status", item.status)
                        put("scheduledLabel", item.scheduledLabel)
                        put("publishedPostId", item.publishedPostId)
                        put("createdAtLabel", item.createdAtLabel)
                        put("complianceSummary", item.complianceSummary)
                    }
                )
            }
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            tmp.renameTo(File(context.filesDir, FILE_NAME))
        }
    }
}
