package com.example.data

/**
 * Computes 100% real Executive Command Dashboard metrics strictly from live
 * Firestore collections and observed ToolsUsageTracker records.
 */
object ExecutiveMetricsCalculator {

    fun calculate(
        projects: List<ProjectRecord>,
        tasks: List<LammaTask>,
        memories: List<MemoryItem>,
        research: List<ResearchItem>,
        content: List<ContentItem>,
        socialDrafts: List<SocialDraft>,
        reports: List<TaskReport>,
        serviceControls: List<ServiceControlRecord>,
        totalServicesCount: Int,
        toolMetrics: Map<String, ProviderMetricSnapshot>,
    ): ExecutiveMetricsSnapshot {
        val doneTasks = tasks.count { it.statusEnum == TaskStatus.DONE }
        val runningTasks = tasks.count { it.statusEnum == TaskStatus.RUNNING }
        val pendingTasks = tasks.count { it.statusEnum == TaskStatus.PENDING }
        val failedTasks = tasks.count { it.statusEnum == TaskStatus.FAILED }
        val finished = doneTasks + failedTasks
        val completionPct = if (finished > 0) (doneTasks * 100) / finished else null

        val avgQuality = if (reports.isNotEmpty()) {
            reports.map { it.qualityScore.toInt() }.average().toInt().coerceIn(0, 100)
        } else null

        val workingServices = serviceControls.count { it.runtimeStateEnum == ServiceRuntimeState.WORKING }
        val primary = toolMetrics[ToolsUsageTracker.PROVIDER_AI_PRIMARY] ?: ProviderMetricSnapshot(ToolsUsageTracker.PROVIDER_AI_PRIMARY)
        val fallback = toolMetrics[ToolsUsageTracker.PROVIDER_AI_FALLBACK] ?: ProviderMetricSnapshot(ToolsUsageTracker.PROVIDER_AI_FALLBACK)

        return ExecutiveMetricsSnapshot(
            totalProjects = projects.size,
            activeProjects = projects.count { it.status.equals("ACTIVE", true) },
            reviewedProjects = projects.count { it.status.equals("REVIEWED", true) },
            archivedProjects = projects.count { it.status.equals("ARCHIVED", true) },
            totalTasks = tasks.size,
            completedTasks = doneTasks,
            runningTasks = runningTasks,
            pendingTasks = pendingTasks,
            failedTasks = failedTasks,
            taskCompletionPercent = completionPct,
            memoryCount = memories.size,
            memoryByCategory = MemoryCategory.entries.associateWith { cat -> memories.count { it.categoryEnum == cat } },
            researchCount = research.size,
            contentCount = content.size,
            socialDraftCount = socialDrafts.size,
            draftsByPlatform = SocialPlatform.entries.associateWith { plat -> socialDrafts.count { it.platformEnum == plat } },
            reportsCount = reports.size,
            averageReportQuality = avgQuality,
            workingServices = workingServices,
            totalServices = totalServicesCount.coerceAtLeast(1),
            aiPrimaryRequests = primary.requests,
            aiPrimarySuccesses = primary.successes,
            aiPrimaryFailures = primary.failures,
            aiPrimaryAvgLatencyMs = primary.averageLatencyMs,
            aiFallbackSuccesses = fallback.successes,
        )
    }

    fun formatExecutiveReportAr(snap: ExecutiveMetricsSnapshot): String = buildString {
        appendLine("تقرير لوحة القيادة التنفيذية — LAMMA AI")
        appendLine("المشاريع: ${snap.totalProjects} (نشط: ${snap.activeProjects} | مراجَع: ${snap.reviewedProjects} | مؤرشف: ${snap.archivedProjects})")
        val compLabel = snap.taskCompletionPercent?.let { "$it%" } ?: "لا توجد مهام مكتملة بعد"
        appendLine("المهام: ${snap.totalTasks} (مكتمل: ${snap.completedTasks} | نشط: ${snap.runningTasks} | بالانتظار: ${snap.pendingTasks} | فشل: ${snap.failedTasks}) — نسبة الإنجاز: $compLabel")
        appendLine("المعرفة والمحتوى: ذاكرة ${snap.memoryCount} | أبحاث ${snap.researchCount} | محتوى ${snap.contentCount} | مسودات تواصل ${snap.socialDraftCount}")
        val qualLabel = snap.averageReportQuality?.let { "$it%" } ?: "—"
        appendLine("جودة التقارير (${snap.reportsCount}): $qualLabel | الخدمات العاملة: ${snap.workingServices}/${snap.totalServices}")
        appendLine("مرصد AI الفعلي: الرئيسي (${snap.aiPrimarySuccesses} نجاح / ${snap.aiPrimaryFailures} خطأ، متوسط ${snap.aiPrimaryAvgLatencyMs}ms) | الاحتياطي (${snap.aiFallbackSuccesses} نجاح)")
    }.trim()
}
