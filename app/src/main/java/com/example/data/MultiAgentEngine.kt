package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Real sequential 9-role multi-agent orchestration engine.
 *
 * Features:
 * - Resolves all 9 specialist personas via AgentRoster while staying compatible
 *   with Firestore-validated agent IDs.
 * - Hands off structured outputs from previous agents to each next agent.
 * - Automatically retries transient failures up to `maxRetries` per agent.
 * - Tracks attempts and durationMs for every agent step.
 * - Produces a final unified Orchestrator synthesis grounded in actual outputs.
 */
class MultiAgentEngine(
    private val aiService: LammaAiService,
    private val maxRetriesPerAgent: Int = 1,
) {
    suspend fun runTeam(
        teamName: String,
        goal: String,
        members: List<TeamMemberConfig>,
        dialect: DialectMode,
        memories: List<MemoryItem>,
        onStateUpdate: (TeamRunState) -> Unit,
    ): TeamRunState {
        val activeMembers = members.ifEmpty { AgentRoster.asCoreTeamMembers() }

        var state = TeamRunState(
            teamName = teamName,
            goal = goal,
            steps = activeMembers.map { AgentStepState(it.roleId, it.nameAr, TaskStatus.PENDING) },
            running = true,
        )
        onStateUpdate(state)

        val handoffLog = StringBuilder()

        for ((index, member) in activeMembers.withIndex()) {
            currentCoroutineContext().ensureActive()
            val roleProfile = AgentRoster.resolve(member.roleId)
            val prompt = buildString {
                appendLine("الهدف العام للمشروع / المهمة:")
                appendLine(goal)
                if (member.instructions.isNotBlank()) {
                    appendLine("\nتوجيهاتك الخاصة كعضو في الفريق (${member.nameAr}):")
                    appendLine(member.instructions)
                } else {
                    appendLine("\nدورك المتخصص (${roleProfile.titleAr}): ${roleProfile.instructionsAr}")
                }
                if (handoffLog.isNotEmpty()) {
                    appendLine("\nمخرجات الوكلاء السابقين (ابنِ عليها دون تكرار):")
                    appendLine(handoffLog.toString().take(5500))
                }
                appendLine("\nقدّم مساهمتك المركزة في 4-6 نقاط عملية واضحة.")
            }

            val stepStart = System.currentTimeMillis()
            var succeeded = false
            var finalOutput = ""
            var lastError = ""
            var attempts = 0
            val maxAttempts = 1 + maxRetriesPerAgent.coerceIn(0, 2)

            while (attempts < maxAttempts && !succeeded) {
                attempts++
                val updatedRunning = state.steps.toMutableList()
                updatedRunning[index] = updatedRunning[index].copy(
                    status = TaskStatus.RUNNING,
                    error = if (attempts > 1) "إعادة المحاولة ($attempts/$maxAttempts)..." else "",
                    attempts = attempts,
                )
                state = state.copy(steps = updatedRunning)
                onStateUpdate(state)

                try {
                    val output = aiService.generateSingleTurn(
                        prompt = prompt,
                        agent = roleProfile.firestoreAgent,
                        dialect = dialect,
                        memories = memories,
                        customInstructions = if (roleProfile.roleKey == "social_manager") roleProfile.instructionsAr else "",
                    )
                    if (output.isBlank()) {
                        lastError = "لم يرجع الوكيل نصاً."
                    } else {
                        finalOutput = output
                        succeeded = true
                    }
                } catch (e: CancellationException) {
                    val updatedCancel = state.steps.toMutableList()
                    updatedCancel[index] = updatedCancel[index].copy(
                        status = TaskStatus.CANCELLED,
                        attempts = attempts,
                        durationMs = System.currentTimeMillis() - stepStart,
                    )
                    state = state.copy(steps = updatedCancel, running = false, error = "تم إلغاء تشغيل الفريق.")
                    onStateUpdate(state)
                    throw e
                } catch (e: Exception) {
                    lastError = e.localizedMessage ?: "فشل هذا الوكيل."
                }
            }

            val elapsed = (System.currentTimeMillis() - stepStart).coerceAtLeast(0L)
            val updatedFinal = state.steps.toMutableList()
            if (succeeded) {
                updatedFinal[index] = updatedFinal[index].copy(
                    status = TaskStatus.DONE,
                    output = finalOutput,
                    error = "",
                    attempts = attempts,
                    durationMs = elapsed,
                )
                handoffLog.appendLine("\n### ${member.nameAr}\n$finalOutput")
            } else {
                updatedFinal[index] = updatedFinal[index].copy(
                    status = TaskStatus.FAILED,
                    error = lastError.ifBlank { "فشل هذا الوكيل." },
                    attempts = attempts,
                    durationMs = elapsed,
                )
            }
            state = state.copy(steps = updatedFinal)
            onStateUpdate(state)
        }

        // Final Orchestrator synthesis if at least one step succeeded
        val succeededCount = state.steps.count { it.status == TaskStatus.DONE }
        val synthesis = if (succeededCount > 0) {
            try {
                aiService.generateSingleTurn(
                    prompt = """
                        بصفتك المدير الرئيسي (Orchestrator)، ادمج مخرجات فريق "$teamName" في خطة نهائية تنفيذية واحدة مرتبة ومختصرة:
                        الهدف: $goal
                        المخرجات الموثقة ($succeededCount/${activeMembers.size}):
                        ${handoffLog.toString().take(8500)}
                    """.trimIndent(),
                    agent = LammaAgent.ORCHESTRATOR,
                    dialect = dialect,
                    memories = memories,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "اكتملت مساهمات $succeededCount من أصل ${activeMembers.size} وكلاء. راجع المخرجات الفردية أعلاه."
            }
        } else {
            ""
        }

        state = state.copy(
            finalSynthesis = synthesis,
            running = false,
            error = if (succeededCount == 0) "تعذر إكمال مهام الفريق. تحقق من الاتصال وحاول مجدداً." else null,
        )
        onStateUpdate(state)
        return state
    }

    suspend fun retrySingleStep(
        currentState: TeamRunState,
        stepIndex: Int,
        member: TeamMemberConfig,
        dialect: DialectMode,
        memories: List<MemoryItem>,
        onStateUpdate: (TeamRunState) -> Unit,
    ): TeamRunState {
        if (stepIndex !in currentState.steps.indices) return currentState
        val roleProfile = AgentRoster.resolve(member.roleId)
        val stepStart = System.currentTimeMillis()
        var state = currentState.copy(running = true, error = null)
        val runningSteps = state.steps.toMutableList()
        val prevAttempts = runningSteps[stepIndex].attempts
        runningSteps[stepIndex] = runningSteps[stepIndex].copy(
            status = TaskStatus.RUNNING,
            error = "",
            attempts = prevAttempts + 1,
        )
        state = state.copy(steps = runningSteps)
        onStateUpdate(state)

        val priorContext = state.steps
            .filterIndexed { idx, s -> idx != stepIndex && s.status == TaskStatus.DONE && s.output.isNotBlank() }
            .joinToString("\n") { "### ${it.nameAr}\n${it.output.take(900)}" }

        val prompt = buildString {
            appendLine("إعادة تنفيذ مهمة الوكيل (${member.nameAr}) للهدف التالي:")
            appendLine(state.goal)
            if (member.instructions.isNotBlank()) appendLine("\nالتعليمات: ${member.instructions}")
            if (priorContext.isNotBlank()) appendLine("\nمخرجات زملائك في الفريق:\n${priorContext.take(4500)}")
            appendLine("\nقدّم مساهمة مركزة من 4-6 نقاط عملية واضحة.")
        }

        return try {
            val output = aiService.generateSingleTurn(
                prompt = prompt,
                agent = roleProfile.firestoreAgent,
                dialect = dialect,
                memories = memories,
                customInstructions = if (roleProfile.roleKey == "social_manager") roleProfile.instructionsAr else "",
            )
            val updated = state.steps.toMutableList()
            updated[stepIndex] = updated[stepIndex].copy(
                status = if (output.isNotBlank()) TaskStatus.DONE else TaskStatus.FAILED,
                output = output,
                error = if (output.isBlank()) "لم يرجع الوكيل نصاً." else "",
                durationMs = (System.currentTimeMillis() - stepStart).coerceAtLeast(0L),
            )
            state.copy(steps = updated, running = false).also(onStateUpdate)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val updated = state.steps.toMutableList()
            updated[stepIndex] = updated[stepIndex].copy(
                status = TaskStatus.FAILED,
                error = e.localizedMessage ?: "تعذرت إعادة المحاولة.",
                durationMs = (System.currentTimeMillis() - stepStart).coerceAtLeast(0L),
            )
            state.copy(steps = updated, running = false).also(onStateUpdate)
        }
    }
}
