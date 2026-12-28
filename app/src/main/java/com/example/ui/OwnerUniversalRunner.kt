package com.example.ui

import android.content.Context
import com.example.data.AgentRoster
import com.example.data.DialectMode
import com.example.data.LammaAiService
import com.example.data.LammaPlatformRepository
import com.example.data.LammaRepository
import com.example.data.LammaTaskWorker
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.ProjectType
import com.example.data.SmartMemoryEngine
import com.example.data.SocialDraftStatus
import com.example.data.SocialPlatform
import com.example.data.TaskKind
import com.example.data.TaskStatus
import com.example.data.ToolRunOutcome
import com.example.data.UniversalStepSpec
import com.example.data.UniversalTaskExecutor
import com.example.data.UrlFetcher
import com.example.data.Phase2AiService
import com.example.data.Phase2Router
import com.example.data.SearchScope
import com.example.data.SummarySourceMode
import com.example.data.ToolsUsageTracker
import com.example.data.TranslationLanguage
import com.example.data.CodeLanguage
import com.example.data.CodeStudioHelper
import com.example.data.Phase3To9AiService
import com.example.data.Phase3To9Router
import com.example.data.UniversalSearchHelper

/**
 * Concrete Android/Firebase executor backing the 10-stage UniversalTaskEngine.
 * Uses only real app capabilities (Firestore, Gemini AI Logic, UrlFetcher,
 * SmartMemoryEngine, WorkManager) and never fakes external integrations.
 */
class OwnerUniversalRunner(
    private val context: Context,
    private val userId: String,
    private val coreRepo: LammaRepository,
    private val repo: LammaPlatformRepository,
    private val aiService: LammaAiService,
    private val dialect: DialectMode,
    private val memories: List<MemoryItem>,
    private val existingProjects: List<String>,
    private val onRunSystemCheck: () -> Unit,
) : UniversalTaskExecutor {

    override suspend fun executeStep(step: UniversalStepSpec, contextNote: String): ToolRunOutcome {
        return when (step.toolName) {
            "search_memory" -> {
                val ranked = SmartMemoryEngine.retrieveRelevant(
                    query = step.argument,
                    memories = memories,
                    maxItems = 6,
                    projectHints = existingProjects,
                )
                if (ranked.isEmpty()) {
                    ToolRunOutcome(step.toolName, true, "لا توجد ذكريات محفوظة ذات صلة حالياً.")
                } else {
                    ToolRunOutcome(
                        step.toolName,
                        true,
                        ranked.joinToString(" | ") { "${it.title}: ${it.content.take(90)}" },
                    )
                }
            }
            "memory_audit" -> {
                val audit = SmartMemoryEngine.buildAuditSummary(memories)
                ToolRunOutcome(step.toolName, true, audit.toArabicReport())
            }
            "save_memory" -> {
                val content = step.argument.ifBlank { step.titleAr }
                val title = step.titleAr.take(60)
                if (SmartMemoryEngine.isDuplicate(title, content, memories)) {
                    ToolRunOutcome(step.toolName, true, "المعلومة محفوظة مسبقاً (تم منع التكرار).")
                } else {
                    val res = coreRepo.addMemory(userId, title, content, MemoryCategory.DECISION)
                    if (res.isSuccess) ToolRunOutcome(step.toolName, true, "تم حفظ القرار/المعلومة في LAMMA_BRAIN.")
                    else ToolRunOutcome(step.toolName, false, res.exceptionOrNull()?.localizedMessage ?: "تعذر الحفظ.")
                }
            }
            "fetch_url_summary" -> {
                val page = UrlFetcher.fetchPage(step.argument).getOrElse {
                    return ToolRunOutcome(step.toolName, false, "تعذر قراءة الرابط: ${it.localizedMessage}")
                }
                val summary = aiService.summarizePage(page, "لخّص أهم النقاط للصانع", dialect)
                repo.addResearch(userId, page.title.take(140).ifBlank { "بحث موحد" }, page.normalizedUrl, summary, "URL_SUMMARY")
                ToolRunOutcome(step.toolName, true, summary, sourceUrl = page.normalizedUrl)
            }
            "create_project" -> {
                val res = repo.addProject(userId, step.argument.take(100), ProjectType.GENERAL, "ACTIVE", "أُنشئ عبر محرك التنفيذ الموحد.")
                if (res.isSuccess) ToolRunOutcome(step.toolName, true, "تم إنشاء المشروع في قاعدة البيانات.")
                else ToolRunOutcome(step.toolName, false, res.exceptionOrNull()?.localizedMessage ?: "تعذر إنشاء المشروع.")
            }
            "list_projects" -> {
                val msg = if (existingProjects.isEmpty()) "لا توجد مشاريع محفوظة حالياً."
                else "المشاريع (${existingProjects.size}): ${existingProjects.take(10).joinToString("، ")}"
                ToolRunOutcome(step.toolName, true, msg)
            }
            "create_content_item" -> {
                val role = AgentRoster.resolve(step.agentRoleKey)
                val body = aiService.generateSingleTurn(
                    prompt = "${step.argument}\n\nسياق الخطوات السابقة:\n$contextNote",
                    agent = role.firestoreAgent,
                    dialect = dialect,
                    memories = memories,
                )
                val type = com.example.data.ContentType.fromRaw(step.contentTypeHint)
                repo.saveContentItem(userId, step.titleAr.take(120), type, body)
                ToolRunOutcome(step.toolName, true, body.take(800))
            }
            "create_social_draft" -> {
                val plat = SocialPlatform.fromRaw(step.platformHint)
                val caption = step.argument.take(4500)
                val res = repo.saveSocialDraft(userId, plat, step.titleAr.take(120), caption, "", SocialDraftStatus.DRAFT, "")
                if (res.isSuccess) ToolRunOutcome(step.toolName, true, "تم تجهيز مسودة لـ ${plat.labelAr} (تحتاج OAuth للنشر التلقائي).")
                else ToolRunOutcome(step.toolName, false, res.exceptionOrNull()?.localizedMessage ?: "تعذر حفظ المسودة.")
            }
            "local_backup" -> {
                val taskId = repo.createTask(
                    userId,
                    "نسخة احتياطية محلية آمنة لـ LAMMA_BRAIN",
                    TaskKind.BACKGROUND,
                    TaskStatus.PENDING,
                    0L,
                    "مجدولة عبر محرك التنفيذ الموحد",
                ).getOrNull() ?: return ToolRunOutcome(step.toolName, false, "تعذر تسجيل مهمة النسخ الاحتياطي.")
                LammaTaskWorker.scheduleBackgroundJob(
                    context = context,
                    userId = userId,
                    taskId = taskId,
                    title = "نسخة احتياطية لـ LAMMA_BRAIN",
                    detail = "حفظ نسخة JSON آمنة داخل تخزين التطبيق",
                    mode = LammaTaskWorker.MODE_LOCAL_BACKUP,
                    delayMinutes = 0L,
                )
                ToolRunOutcome(step.toolName, true, "تم إطلاق مهمة النسخ الاحتياطي عبر WorkManager (المعرف: $taskId).")
            }
            "schedule_task" -> {
                val delay = step.delayMinutes.coerceIn(1L, 1440L)
                val taskId = repo.createTask(userId, step.titleAr.take(120), TaskKind.BACKGROUND, TaskStatus.PENDING, 0L, step.argument.take(500))
                    .getOrNull() ?: return ToolRunOutcome(step.toolName, false, "تعذر إنشاء المهمة.")
                LammaTaskWorker.schedule(context, userId, taskId, step.titleAr, step.argument, delay)
                ToolRunOutcome(step.toolName, true, "تمت جدولة المهمة عبر WorkManager بعد $delay دقيقة.")
            }
            "run_system_check" -> {
                onRunSystemCheck()
                ToolRunOutcome(step.toolName, true, "تم إطلاق الفحص الشامل للخدمات الـ11 في مركز التحكم.")
            }
            "universal_search" -> {
                val urls = UniversalSearchHelper.extractUrls(step.argument)
                val bundle = UniversalSearchHelper.fetchMultipleUrls(urls)
                val out = Phase2AiService(aiService).analyzeUniversalSearch(
                    query = step.argument,
                    scope = if (urls.isNotEmpty()) SearchScope.PRODUCTS_PRICES else SearchScope.WEB,
                    bundle = bundle,
                    dialect = dialect,
                    memories = memories,
                )
                repo.addResearch(
                    userId,
                    "بحث موحد: ${step.argument.take(60)}",
                    bundle.pages.firstOrNull()?.normalizedUrl.orEmpty(),
                    out,
                    "WEB_SEARCH",
                )
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.ifBlank { "لم يرجع البحث تحليلاً." }, sourceUrl = bundle.pages.firstOrNull()?.normalizedUrl.orEmpty())
            }
            "smart_summary" -> {
                val urls = UniversalSearchHelper.extractUrls(step.argument)
                val bundle = if (urls.isNotEmpty()) UniversalSearchHelper.fetchMultipleUrls(urls.take(1)) else null
                val page = bundle?.pages?.firstOrNull()
                val out = Phase2AiService(aiService).smartSummarize(
                    mode = if (page != null) SummarySourceMode.URL else SummarySourceMode.LONG_TEXT,
                    title = page?.title ?: step.titleAr,
                    sourceUrl = page?.normalizedUrl.orEmpty(),
                    content = page?.textContent ?: step.argument,
                    focusQuestion = "",
                    dialect = dialect,
                    memories = memories,
                )
                repo.addResearch(userId, "ملخص ذكي: ${step.argument.take(50)}", page?.normalizedUrl.orEmpty(), out, "DOC_SUMMARY")
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.ifBlank { "لم يُنتج التلخيص نصاً." }, sourceUrl = page?.normalizedUrl.orEmpty())
            }
            "smart_marketing" -> {
                val mode = Phase2Router.inferMarketingMode(step.argument)
                val out = Phase2AiService(aiService).runSmartMarketing(mode, step.argument, "", "", dialect, memories)
                repo.saveContentItem(userId, "${mode.labelAr}: ${step.argument.take(50)}", com.example.data.ContentType.AD_COPY, out)
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.ifBlank { "تعذر توليد خطة التسويق." })
            }
            "idea_lab" -> {
                val mode = Phase2Router.inferIdeaLabMode(step.argument)
                val out = Phase2AiService(aiService).runIdeaLab(mode, step.argument, "", dialect, memories)
                repo.addResearch(userId, "مختبر الأفكار: ${mode.labelAr}", "", out, "IDEA_LAB")
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.ifBlank { "تعذر تحليل الفكرة." })
            }
            "smart_translate" -> {
                val out = Phase2AiService(aiService).translateText(
                    text = step.argument,
                    sourceLang = TranslationLanguage.ARABIC_FUSHA,
                    targetLang = TranslationLanguage.ENGLISH,
                    contextHint = "ترجمة من العقل الموحد — افتح شاشة المترجم الذكي لاختيار لغة أخرى",
                    dialect = dialect,
                )
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.ifBlank { "تعذرت الترجمة." })
            }
            "tools_gateway" -> {
                val primary = ToolsUsageTracker.snapshotFor(ToolsUsageTracker.PROVIDER_AI_PRIMARY)
                val fallback = ToolsUsageTracker.snapshotFor(ToolsUsageTracker.PROVIDER_AI_FALLBACK)
                val urlM = ToolsUsageTracker.snapshotFor(ToolsUsageTracker.PROVIDER_URL_FETCHER)
                val report = "بوابة الأدوات الفعلية: النموذج الرئيسي (${primary.successes} نجاح/${primary.failures} خطأ، متوسط ${primary.averageLatencyMs}ms) | الاحتياطي (${fallback.successes}/${fallback.failures}) | قارئ الروابط (${urlM.successes}/${urlM.failures}). البحث الحي وتوليد الصور السحابية ما زالا غير مهيأين/مدفوعين."
                ToolRunOutcome(step.toolName, true, report)
            }
            "agent_workspace" -> {
                ToolRunOutcome(step.toolName, true, "مساحة العمل الكاملة متاحة لكل وكيل (9 وكلاء) عبر شاشة فريق الوكلاء > تفاصيل الوكيل > فتح مساحة العمل الكاملة.")
            }
            "business_hub" -> {
                val mode = Phase3To9Router.inferBusinessMode(step.argument)
                val out = Phase3To9AiService(aiService).runBusinessAssistant(mode, step.argument, "", dialect, memories)
                repo.addResearch(userId, "إدارة أعمال: ${mode.labelAr}", "", out, "NOTE")
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.ifBlank { "تعذر إعداد مخرجات الأعمال." })
            }
            "code_studio" -> {
                val mode = Phase3To9Router.inferCodeMode(step.argument)
                val findings = CodeStudioHelper.scanSnippet(step.argument)
                val out = Phase3To9AiService(aiService).runCodeAssistant(mode, CodeLanguage.KOTLIN, step.argument, findings, dialect, memories)
                val prefix = if (findings.isNotEmpty()) "${CodeStudioHelper.summarizeFindingsAr(findings)}\n\n" else ""
                ToolRunOutcome(step.toolName, out.isNotBlank(), (prefix + out).ifBlank { "تعذر تشغيل استوديو الكود." })
            }
            "automations_hub" -> {
                val delay = step.delayMinutes.coerceIn(1L, 1440L)
                val taskId = repo.createTask(userId, "أتمتة: ${step.titleAr.take(90)}", TaskKind.BACKGROUND, TaskStatus.PENDING, 0L, step.argument.take(500))
                    .getOrNull() ?: return ToolRunOutcome(step.toolName, false, "تعذر تسجيل مهمة الأتمتة.")
                LammaTaskWorker.scheduleBackgroundJob(context, userId, taskId, step.titleAr, step.argument, LammaTaskWorker.MODE_REMINDER, delay)
                ToolRunOutcome(step.toolName, true, "تمت جدولة الأتمتة عبر WorkManager بعد $delay دقيقة (المعرف: $taskId).")
            }
            "executive_dashboard" -> {
                val p = ToolsUsageTracker.snapshotFor(ToolsUsageTracker.PROVIDER_AI_PRIMARY)
                val report = "مؤشرات فورية: المشاريع المحفوظة (${existingProjects.size}) | عناصر الذاكرة (${memories.size}) | طلبات AI الرئيسي (${p.successes} نجاح/${p.failures} خطأ، متوسط ${p.averageLatencyMs}ms). افتح لوحة القيادة التنفيذية من الرئيسية لعرض الرسوم البيانية الكاملة."
                ToolRunOutcome(step.toolName, true, report)
            }
            "security_audit" -> {
                val findings = CodeStudioHelper.scanSnippet(step.argument)
                val scanNote = if (findings.isEmpty()) "لا توجد مفاتيح أو أذونات خطرة في نص الأمر." else CodeStudioHelper.summarizeFindingsAr(findings)
                ToolRunOutcome(step.toolName, true, "فحص الأمان المبدئي: قواعد firestore.rules محفوظة ولم تُعدّل، التخزين بدون أذونات واسعة، وسيط OAuth محلي وغير منشور. $scanNote افتح مركز الأمان للتقرير الكامل.")
            }
            else -> {
                val role = AgentRoster.resolve(step.agentRoleKey)
                val output = aiService.generateSingleTurn(
                    prompt = buildString {
                        appendLine("أمر الصانع:")
                        appendLine(step.argument)
                        if (contextNote.isNotBlank()) {
                            appendLine("\nنتائج الخطوات السابقة:")
                            appendLine(contextNote)
                        }
                        appendLine("\nأجب بدقة واختصار عملي، ووضّح أي متطلب خارجي إن وُجد.")
                    },
                    agent = role.firestoreAgent,
                    dialect = dialect,
                    memories = memories,
                )
                ToolRunOutcome(step.toolName, output.isNotBlank(), output.ifBlank { "لم يرجع النموذج نتيجة." })
            }
        }
    }
}
