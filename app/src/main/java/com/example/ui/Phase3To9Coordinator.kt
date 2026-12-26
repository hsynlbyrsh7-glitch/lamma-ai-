package com.example.ui

import android.content.Context
import com.example.data.BusinessToolMode
import com.example.data.CodeLanguage
import com.example.data.CodeStudioHelper
import com.example.data.CodeStudioMode
import com.example.data.DialectMode
import com.example.data.LammaAiService
import com.example.data.LammaPlatformRepository
import com.example.data.LammaRepository
import com.example.data.LammaTaskWorker
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.Phase3To9AiService
import com.example.data.Phase3To9UiState
import com.example.data.ProjectType
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.TaskKind
import com.example.data.TaskStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Modular coordinator for Phases 3–9:
 * Business/Projects/Tasks Hub, Code Studio + Static Scanner,
 * Automations Hub (WorkManager), Executive Dashboard, and Security Audit.
 */
class Phase3To9Coordinator(
    private val scope: CoroutineScope,
    private val coreRepo: LammaRepository,
    private val platformRepo: LammaPlatformRepository,
    private val aiService: LammaAiService,
    private val currentUserId: String,
    private val controlsProvider: () -> Map<String, ServiceControlRecord>,
    private val onToast: (String) -> Unit,
) {
    private val ai = Phase3To9AiService(aiService)

    private val _uiState = MutableStateFlow(Phase3To9UiState())
    val uiState: StateFlow<Phase3To9UiState> = _uiState.asStateFlow()

    // ---- Phase 3: Business & Project Management ----
    fun createProject(name: String, type: ProjectType, summary: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            onToast("أدخل اسم المشروع أولاً.")
            return
        }
        scope.launch {
            platformRepo.addProject(currentUserId, cleanName, type, "ACTIVE", summary.trim())
                .onSuccess { onToast("تم حفظ المشروع «$cleanName» بنجاح.") }
                .onFailure { onToast("تعذر إنشاء المشروع.") }
        }
    }

    fun deleteProject(projectId: String) {
        scope.launch {
            platformRepo.deleteProject(currentUserId, projectId)
                .onSuccess { onToast("تم حذف المشروع.") }
                .onFailure { onToast("تعذر حذف المشروع.") }
        }
    }

    fun createManualTask(title: String, detail: String, kind: TaskKind) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            onToast("أدخل عنوان المهمة.")
            return
        }
        scope.launch {
            platformRepo.createTask(currentUserId, cleanTitle.take(120), kind, TaskStatus.PENDING, 0L, detail.trim().take(500))
                .onSuccess { onToast("تمت إضافة المهمة لقائمة التنفيذ.") }
                .onFailure { onToast("تعذر إضافة المهمة.") }
        }
    }

    fun markTaskStatus(taskId: String, status: TaskStatus) {
        val progress = when (status) {
            TaskStatus.DONE -> 100L
            TaskStatus.RUNNING -> 50L
            else -> 0L
        }
        scope.launch {
            platformRepo.updateTaskStatus(currentUserId, taskId, status, progress, "تم تحديث الحالة إلى: ${status.labelAr}")
                .onSuccess { onToast("حالة المهمة: ${status.labelAr}") }
                .onFailure { onToast("تعذر تحديث المهمة.") }
        }
    }

    fun runBusinessAssistant(
        mode: BusinessToolMode,
        input: String,
        extraContext: String,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        if (input.trim().length < 6) {
            onToast("اشرح طلب الأعمال أو تفاصيل المشروع بوضوح.")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.MAIN_AI, controlsProvider(), requiresAi = true)
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        scope.launch {
            _uiState.update { it.copy(isBusinessBusy = true, businessMode = mode, businessOutput = "") }
            try {
                val out = ai.runBusinessAssistant(mode, input.trim(), extraContext.trim(), dialect, memories)
                _uiState.update { it.copy(isBusinessBusy = false, businessOutput = out) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusinessBusy = false, businessOutput = "تعذر التنفيذ: ${e.localizedMessage.orEmpty()}") }
                onToast(e.localizedMessage ?: "تعذر تنفيذ طلب الأعمال.")
            }
        }
    }

    fun saveToMemory(title: String, content: String, category: MemoryCategory = MemoryCategory.DECISION) {
        if (content.isBlank()) return
        scope.launch {
            coreRepo.addMemory(currentUserId, title.take(90), content.take(4000), category)
                .onSuccess { onToast("تم الحفظ في ذاكرة LAMMA_BRAIN.") }
                .onFailure { onToast("تعذر الحفظ في الذاكرة.") }
        }
    }

    // ---- Phase 4: Code Studio & Local Static Scanner ----
    fun runLocalCodeScan(code: String) {
        val findings = CodeStudioHelper.scanSnippet(code)
        _uiState.update { it.copy(localCodeFindings = findings) }
        onToast(CodeStudioHelper.summarizeFindingsAr(findings))
    }

    fun runSecurityConfigScan(text: String) {
        val findings = CodeStudioHelper.scanSnippet(text)
        _uiState.update { it.copy(securityScanFindings = findings) }
        onToast(CodeStudioHelper.summarizeFindingsAr(findings))
    }

    fun runCodeAssistant(
        mode: CodeStudioMode,
        language: CodeLanguage,
        input: String,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        if (input.trim().length < 5) {
            onToast("أدخل وصف الكود أو المقطع البرمجي أولاً.")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.APK_BUILDER, controlsProvider(), requiresAi = true)
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        val localFindings = CodeStudioHelper.scanSnippet(input)
        scope.launch {
            _uiState.update {
                it.copy(
                    isCodeBusy = true,
                    codeMode = mode,
                    codeLanguage = language,
                    codeOutput = "",
                    localCodeFindings = localFindings,
                )
            }
            try {
                val out = ai.runCodeAssistant(mode, language, input.trim(), localFindings, dialect, memories)
                _uiState.update { it.copy(isCodeBusy = false, codeOutput = out) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isCodeBusy = false, codeOutput = "تعذر تحليل الكود: ${e.localizedMessage.orEmpty()}") }
                onToast(e.localizedMessage ?: "تعذر تشغيل استوديو الكود.")
            }
        }
    }

    // ---- Phase 6: Automations Hub (Real WorkManager Workflows) ----
    fun scheduleWorkflow(
        context: Context,
        title: String,
        detail: String,
        mode: String,
        delayMinutes: Long,
        targetUrl: String = "",
    ) {
        val gate = ServiceGate.checkExecution(ServiceGate.BACKGROUND_TASKS, controlsProvider())
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        val safeDelay = delayMinutes.coerceIn(0L, 1440L)
        scope.launch {
            val taskId = platformRepo.createTask(
                currentUserId,
                title.take(110),
                TaskKind.BACKGROUND,
                TaskStatus.PENDING,
                0L,
                detail.take(500),
            ).getOrNull()
            if (taskId == null) {
                onToast("تعذر تسجيل الأتمتة في قائمة المهام.")
                return@launch
            }
            LammaTaskWorker.scheduleBackgroundJob(
                context = context,
                userId = currentUserId,
                taskId = taskId,
                title = title,
                detail = detail,
                mode = mode,
                delayMinutes = safeDelay,
                targetUrl = targetUrl.trim(),
            )
            val delayMsg = if (safeDelay == 0L) "الآن" else "بعد $safeDelay دقيقة"
            onToast("تمت جدولة «$title» عبر WorkManager ($delayMsg).")
        }
    }
}
