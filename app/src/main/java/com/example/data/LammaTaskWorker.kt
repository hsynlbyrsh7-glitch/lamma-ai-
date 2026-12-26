package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Real background task engine powered by Android WorkManager.
 *
 * Supported modes:
 * - REMINDER: Scheduled local reminder notification + Firestore status sync.
 * - MEMORY_AUDIT: Real read-only scan of LAMMA_BRAIN duplicates/categories + report.
 * - LOCAL_BACKUP: Real rotating JSON snapshot saved into app-private filesDir.
 * - URL_FETCH: Real HTTPS fetch & validation saved to Firestore `research`.
 */
class LammaTaskWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(KEY_TASK_ID).orEmpty()
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "مهمة LAMMA AI" }
        val detail = inputData.getString(KEY_DETAIL).orEmpty()
        val userId = inputData.getString(KEY_USER_ID).orEmpty()
        val mode = inputData.getString(KEY_MODE).orEmpty().ifBlank { MODE_REMINDER }
        val targetUrl = inputData.getString(KEY_TARGET_URL).orEmpty()

        val db = runCatching {
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
        val repo = db?.let { LammaPlatformRepository(it) }
        val ownerRepo = db?.let { LammaOwnerRepository(it) }

        val activeUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        val canSyncFirestore = db != null && repo != null && activeUid != null && activeUid == userId && taskId.isNotBlank()

        suspend fun updateProgress(status: TaskStatus, progress: Long, summary: String) {
            if (canSyncFirestore) {
                repo.updateTaskStatus(userId, taskId, status, progress, summary.take(5500))
            }
        }

        val startedAt = System.currentTimeMillis()
        updateProgress(TaskStatus.RUNNING, 15L, "جاري تشغيل المهمة في الخلفية ($mode)...")

        return try {
            val summary = when (mode) {
                MODE_MEMORY_AUDIT -> executeMemoryAudit(db, ownerRepo, userId, canSyncFirestore, startedAt) { p, msg ->
                    updateProgress(TaskStatus.RUNNING, p, msg)
                }
                MODE_LOCAL_BACKUP -> executeLocalBackup(db, ownerRepo, userId, canSyncFirestore, startedAt) { p, msg ->
                    updateProgress(TaskStatus.RUNNING, p, msg)
                }
                MODE_URL_FETCH -> executeUrlFetch(repo, ownerRepo, userId, targetUrl, canSyncFirestore, startedAt) { p, msg ->
                    updateProgress(TaskStatus.RUNNING, p, msg)
                }
                else -> {
                    if (detail.isNotBlank()) "تم تنفيذ التذكير/المهمة المحلية: $detail"
                    else "تم إكمال المهمة المجدولة بنجاح في الخلفية."
                }
            }

            updateProgress(TaskStatus.DONE, 100L, summary)
            showCompletionNotification(title, summary)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) {
                updateProgress(
                    TaskStatus.RUNNING,
                    30L,
                    "إعادة المحاولة تلقائياً (${runAttemptCount + 1}/2): ${e.localizedMessage.orEmpty()}",
                )
                Result.retry()
            } else {
                val failMsg = e.localizedMessage ?: "تعذر إكمال المهمة في الخلفية."
                updateProgress(TaskStatus.FAILED, 0L, failMsg)
                if (canSyncFirestore && ownerRepo != null) {
                    ownerRepo.saveTaskReport(
                        userId,
                        TaskReportEvaluator.evaluate(
                            TaskEvaluationInput(
                                taskName = "مهمة خلفية: $title",
                                taskType = TaskReportType.ADMIN,
                                section = "BACKGROUND",
                                agentId = LammaAgent.ANALYST.id,
                                durationMs = System.currentTimeMillis() - startedAt,
                                expectedSteps = 1,
                                completedSteps = 0,
                                errors = listOf(failMsg),
                                toolsUsed = listOf("workmanager_$mode"),
                            )
                        )
                    )
                }
                Result.failure()
            }
        }
    }

    private suspend fun executeMemoryAudit(
        db: FirebaseFirestore?,
        ownerRepo: LammaOwnerRepository?,
        userId: String,
        canSyncFirestore: Boolean,
        startedAt: Long,
        onProgress: suspend (Long, String) -> Unit,
    ): String {
        if (!canSyncFirestore || db == null) {
            error("تعذر تنفيذ تدقيق الذاكرة: جلسة المستخدم غير متاحة في الخلفية.")
        }
        onProgress(45L, "قراءة سجلات LAMMA_BRAIN من Firestore...")
        val snap = db.collection("users").document(userId)
            .collection("memories")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(200)
            .get()
            .await()
        val memories = snap.documents.mapNotNull { it.toObject(MemoryItem::class.java) }
        onProgress(80L, "تحليل التكرارات وتوزيع الفئات...")
        val audit = SmartMemoryEngine.buildAuditSummary(memories)
        val report = audit.toArabicReport()

        ownerRepo?.saveTaskReport(
            userId,
            TaskReportEvaluator.evaluate(
                TaskEvaluationInput(
                    taskName = "تدقيق ذاكرة LAMMA_BRAIN (${audit.totalMemories} سجل)",
                    taskType = TaskReportType.ADMIN,
                    section = "MEMORY",
                    agentId = LammaAgent.ANALYST.id,
                    durationMs = System.currentTimeMillis() - startedAt,
                    expectedSteps = 2,
                    completedSteps = 2,
                    outputLength = report.length,
                    toolsUsed = listOf("workmanager_memory_audit", "smart_memory_engine"),
                    completedItems = listOf("فحص ${audit.totalMemories} سجل", "رصد ${audit.duplicateGroupCount} مجموعة مكررة"),
                    verifiableChecksPassed = 2,
                    verifiableChecksTotal = 2,
                )
            )
        )
        return report
    }

    private suspend fun executeLocalBackup(
        db: FirebaseFirestore?,
        ownerRepo: LammaOwnerRepository?,
        userId: String,
        canSyncFirestore: Boolean,
        startedAt: Long,
        onProgress: suspend (Long, String) -> Unit,
    ): String {
        if (!canSyncFirestore || db == null) {
            error("تعذر إنشاء النسخة الاحتياطية: جلسة المستخدم غير متاحة.")
        }
        onProgress(40L, "جمع البيانات من Firestore (قراءة فقط)...")
        val userRef = db.collection("users").document(userId)
        val memories = userRef.collection("memories").limit(150).get().await()
            .documents.mapNotNull { it.toObject(MemoryItem::class.java) }
        val teams = userRef.collection("teams").limit(30).get().await()
            .documents.mapNotNull { it.toObject(AgentTeam::class.java) }
        val projects = userRef.collection("projects").limit(50).get().await()
            .documents.mapNotNull { it.toObject(ProjectRecord::class.java) }
        val content = userRef.collection("content_items").limit(80).get().await()
            .documents.mapNotNull { it.toObject(ContentItem::class.java) }
        val social = userRef.collection("social_drafts").limit(80).get().await()
            .documents.mapNotNull { it.toObject(SocialDraft::class.java) }
        val research = userRef.collection("research").limit(80).get().await()
            .documents.mapNotNull { it.toObject(ResearchItem::class.java) }

        onProgress(75L, "حفظ النسخة الآمنة داخل تخزين التطبيق الخاص...")
        val json = LammaBrainTransfer.exportToJson(memories, teams, projects, content, social, research)
        val info = LocalBackupStore.saveRotatingBackup(applicationContext, json).getOrThrow()
        val kb = (info.sizeBytes / 1024L).coerceAtLeast(1L)
        val summary = "تم إنشاء نسخة احتياطية آمنة: ${info.fileName} ($kb KB) — ذاكرة: ${memories.size} | فرق: ${teams.size} | مشاريع: ${projects.size}."

        ownerRepo?.saveTaskReport(
            userId,
            TaskReportEvaluator.evaluate(
                TaskEvaluationInput(
                    taskName = "نسخة احتياطية محلية لـ LAMMA_BRAIN",
                    taskType = TaskReportType.ADMIN,
                    section = "MEMORY",
                    agentId = LammaAgent.ANALYST.id,
                    durationMs = System.currentTimeMillis() - startedAt,
                    expectedSteps = 2,
                    completedSteps = 2,
                    outputLength = summary.length,
                    toolsUsed = listOf("workmanager_local_backup"),
                    completedItems = listOf("تجميع 6 مجموعات بيانات", "حفظ ${info.fileName}"),
                    verifiableChecksPassed = 2,
                    verifiableChecksTotal = 2,
                )
            )
        )
        return summary
    }

    private suspend fun executeUrlFetch(
        repo: LammaPlatformRepository?,
        ownerRepo: LammaOwnerRepository?,
        userId: String,
        targetUrl: String,
        canSyncFirestore: Boolean,
        startedAt: Long,
        onProgress: suspend (Long, String) -> Unit,
    ): String {
        if (targetUrl.isBlank()) error("لم يتم تحديد رابط HTTPS للمهمة الخلفية.")
        onProgress(45L, "جاري جلب الصفحة: $targetUrl")
        val page = UrlFetcher.fetchPage(targetUrl).getOrThrow()
        val snippet = page.textContent.take(1500)
        onProgress(85L, "تم الجلب بنجاح (${page.textContent.length} حرف) — جاري الحفظ...")
        if (canSyncFirestore && repo != null) {
            repo.addResearch(
                userId = userId,
                title = page.title.ifBlank { "جلب خلفي: ${page.normalizedUrl}" }.take(150),
                url = page.normalizedUrl,
                summary = snippet,
                sourceType = "URL_SUMMARY",
            )
        }
        val summary = "اكتمل الجلب الخلفي لـ «${page.title}» (${page.textContent.length} حرف): ${snippet.take(240)}"
        ownerRepo?.saveTaskReport(
            userId,
            TaskReportEvaluator.evaluate(
                TaskEvaluationInput(
                    taskName = "جلب رابط في الخلفية: ${page.normalizedUrl.take(50)}",
                    taskType = TaskReportType.RESEARCH,
                    section = "RESEARCH",
                    agentId = LammaAgent.RESEARCH.id,
                    durationMs = System.currentTimeMillis() - startedAt,
                    expectedSteps = 2,
                    completedSteps = 2,
                    outputLength = snippet.length,
                    sources = listOf(page.normalizedUrl),
                    toolsUsed = listOf("workmanager_url_fetch"),
                    completedItems = listOf("جلب HTTPS", "حفظ النتيجة في قسم البحث"),
                    verifiableChecksPassed = 2,
                    verifiableChecksTotal = 2,
                )
            )
        )
        return summary
    }

    private fun showCompletionNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "مهام LAMMA AI",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "إشعارات اكتمال المهام والنسخ الاحتياطي المجدول محلياً"
            }
            val nm = applicationContext.getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }

        val canNotify = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!canNotify) return

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(
                (System.currentTimeMillis() and 0x7FFFFFFF).toInt(),
                notification
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "lamma_tasks_channel"
        const val KEY_TASK_ID = "task_id"
        const val KEY_TITLE = "task_title"
        const val KEY_DETAIL = "task_detail"
        const val KEY_USER_ID = "user_id"
        const val KEY_MODE = "task_mode"
        const val KEY_TARGET_URL = "target_url"

        const val MODE_REMINDER = "REMINDER"
        const val MODE_MEMORY_AUDIT = "MEMORY_AUDIT"
        const val MODE_LOCAL_BACKUP = "LOCAL_BACKUP"
        const val MODE_URL_FETCH = "URL_FETCH"

        fun schedule(
            context: Context,
            userId: String,
            taskId: String,
            title: String,
            detail: String,
            delayMinutes: Long,
        ) = scheduleBackgroundJob(
            context = context,
            userId = userId,
            taskId = taskId,
            title = title,
            detail = detail,
            mode = MODE_REMINDER,
            delayMinutes = delayMinutes,
        )

        fun scheduleBackgroundJob(
            context: Context,
            userId: String,
            taskId: String,
            title: String,
            detail: String,
            mode: String,
            delayMinutes: Long = 0L,
            targetUrl: String = "",
        ) {
            val data = Data.Builder()
                .putString(KEY_USER_ID, userId)
                .putString(KEY_TASK_ID, taskId)
                .putString(KEY_TITLE, title)
                .putString(KEY_DETAIL, detail)
                .putString(KEY_MODE, mode)
                .putString(KEY_TARGET_URL, targetUrl)
                .build()

            val requiresNetwork = mode in setOf(MODE_MEMORY_AUDIT, MODE_LOCAL_BACKUP, MODE_URL_FETCH)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (requiresNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED)
                .build()

            val request = OneTimeWorkRequestBuilder<LammaTaskWorker>()
                .setInitialDelay(delayMinutes.coerceAtLeast(0L), TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setInputData(data)
                .addTag("lamma_task_$taskId")
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("lamma_task_$taskId", ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context, taskId: String) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork("lamma_task_$taskId")
        }
    }
}
