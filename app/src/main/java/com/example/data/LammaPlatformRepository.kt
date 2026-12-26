package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Handles v2 platform collections: admin owner gate, custom multi-agent teams,
 * imported projects, research records, content studio items, social drafts,
 * background tasks, and immutable audit logs.
 */
class LammaPlatformRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    val databaseId: String = "",
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        databaseId = context.applicationContext.getString(R.string.firestore_database_id),
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google.")
        if (uid != expectedUserId) {
            throw IllegalStateException("تغيّر الحساب؛ تم إلغاء العملية لحماية البيانات.")
        }
        return uid
    }

    private fun unwrapFirestore(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun currentAuthUid(): String? = auth.currentUser?.uid?.takeIf { it.isNotBlank() }

    private fun runtimeProjectId(): String =
        runCatching { db.app.options.projectId.orEmpty() }.getOrDefault("")

    private fun buildFullReadPath(projectId: String, dbId: String, docPath: String): String {
        val proj = projectId.ifBlank { "<unknown-project>" }
        val effectiveDb = dbId.ifBlank { "(default)" }
        return "projects/$proj/databases/$effectiveDb/documents/$docPath"
    }

    /**
     * Explicit server-first owner check bypassing stale Firestore offline caches.
     * Resolves UID exclusively from live FirebaseAuth.currentUser and ALWAYS verifies
     * a non-blank Firebase Auth ID token before querying Firestore.
     */
    suspend fun fetchAdminStatusFromServer(
        userId: String? = null,
        forceTokenRefresh: Boolean = true,
    ): AdminStatus {
        val nowLabel = TaskReportEvaluator.currentTimestampLabel()
        val projectId = runtimeProjectId()
        val currentUser = auth.currentUser
        val liveUid = currentUser?.uid.orEmpty()
        if (currentUser == null || liveUid.isBlank()) {
            val placeholderPath = "admins/{uid}"
            return AdminStatus(
                isOwner = false,
                checked = true,
                error = "لا توجد جلسة FirebaseAuth.currentUser موثقة. أكمل تسجيل الدخول عبر Google أولاً.",
                errorCode = "NO_AUTH_SESSION",
                databaseId = databaseId,
                documentPath = placeholderPath,
                checkedAtLabel = nowLabel,
                projectId = projectId,
                runtimeUid = "",
                fullReadPath = buildFullReadPath(projectId, databaseId, placeholderPath),
                snapExists = null,
                rawFirebaseError = "FirebaseAuth.currentUser is null or blank",
            )
        }
        val verifiedUid = liveUid.trim()
        val docRef = db.collection("admins").document(verifiedUid)
        val path = docRef.path
        val fullPath = buildFullReadPath(projectId, databaseId, path)
        if (!userId.isNullOrBlank() && verifiedUid != userId.trim()) {
            return AdminStatus(
                isOwner = false,
                checked = true,
                error = "تعارض UID بين واجهة التطبيق وجلسة FirebaseAuth.currentUser الحالية.",
                errorCode = "UID_MISMATCH",
                databaseId = databaseId,
                documentPath = path,
                checkedAtLabel = nowLabel,
                projectId = projectId,
                runtimeUid = verifiedUid,
                fullReadPath = fullPath,
                snapExists = null,
                rawFirebaseError = "Expected=$userId, live=$verifiedUid",
            )
        }
        if (!isValidAdminDocId(verifiedUid)) {
            return AdminStatus(
                isOwner = false,
                checked = true,
                error = "تنسيق معرّف المستخدم غير مطابق لقواعد Firestore (isValidId).",
                errorCode = "INVALID_UID_FORMAT",
                databaseId = databaseId,
                documentPath = path,
                checkedAtLabel = nowLabel,
                projectId = projectId,
                runtimeUid = verifiedUid,
                fullReadPath = fullPath,
                snapExists = null,
                rawFirebaseError = "UID failed regex ^[a-zA-Z0-9_\\-]{1,128}$",
            )
        }
        val tokenErr = try {
            val token = currentUser.getIdToken(forceTokenRefresh).await().token.orEmpty().trim()
            if (token.isEmpty()) {
                IllegalStateException("أرجع Firebase Auth رمز ID Token فارغاً.")
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e
        }
        if (tokenErr != null) {
            val code = if (forceTokenRefresh) "TOKEN_REFRESH_FAILED" else "TOKEN_VERIFY_FAILED"
            val rawErr = "${tokenErr.javaClass.simpleName}: ${tokenErr.message ?: tokenErr.localizedMessage.orEmpty()}"
            return AdminStatus(
                isOwner = false,
                checked = true,
                error = "فشل التحقق من رمز جلسة Firebase Auth قبل قراءة المالك: ${tokenErr.localizedMessage ?: tokenErr.javaClass.simpleName}",
                errorCode = code,
                databaseId = databaseId,
                documentPath = path,
                checkedAtLabel = nowLabel,
                projectId = projectId,
                runtimeUid = verifiedUid,
                fullReadPath = fullPath,
                snapExists = null,
                rawFirebaseError = rawErr,
            )
        }
        return try {
            val snap = docRef.get(Source.SERVER).await()
            val exists = snap.exists()
            val dataMap = if (exists) snap.data.orEmpty() else emptyMap()
            val fieldNames = if (exists) dataMap.keys.sorted() else emptyList()
            val roleValue = if (exists) snap.getString("role").orEmpty() else ""
            AdminStatus(
                isOwner = exists,
                checked = true,
                databaseId = databaseId,
                documentPath = path,
                role = roleValue,
                fromCache = snap.metadata.isFromCache,
                checkedAtLabel = nowLabel,
                projectId = projectId,
                runtimeUid = verifiedUid,
                fullReadPath = fullPath,
                snapExists = exists,
                fieldCount = if (exists) dataMap.size else null,
                fieldNames = fieldNames,
                rawFirebaseError = null,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val fe = unwrapFirestore(error)
            val root = fe ?: error
            val codeName = fe?.code?.name ?: root.javaClass.simpleName
            val rawMsg = root.message ?: root.localizedMessage ?: root.toString()
            handleFirestoreError(root, OperationType.GET, path)
            AdminStatus(
                isOwner = false,
                checked = true,
                error = formatAdminFirestoreError(codeName, rawMsg, databaseId, path),
                errorCode = codeName,
                databaseId = databaseId,
                documentPath = path,
                checkedAtLabel = nowLabel,
                projectId = projectId,
                runtimeUid = verifiedUid,
                fullReadPath = fullPath,
                snapExists = null,
                rawFirebaseError = "$codeName: $rawMsg",
            )
        }
    }

    fun observeAdminStatus(userId: String? = null): Flow<AdminStatus> = flow {
        val projectId = runtimeProjectId()
        val currentUser = auth.currentUser
        if (currentUser == null || currentUser.uid.isBlank()) {
            val placeholderPath = "admins/{uid}"
            emit(
                AdminStatus(
                    isOwner = false,
                    checked = true,
                    error = "لا توجد جلسة FirebaseAuth.currentUser موثقة.",
                    errorCode = "NO_AUTH_SESSION",
                    databaseId = databaseId,
                    documentPath = placeholderPath,
                    checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                    projectId = projectId,
                    runtimeUid = "",
                    fullReadPath = buildFullReadPath(projectId, databaseId, placeholderPath),
                    snapExists = null,
                    rawFirebaseError = "FirebaseAuth.currentUser is null or blank",
                )
            )
            return@flow
        }
        val verifiedUid = currentUser.uid.trim()
        val docRef = db.collection("admins").document(verifiedUid)
        val path = docRef.path
        val fullPath = buildFullReadPath(projectId, databaseId, path)
        if (!userId.isNullOrBlank() && verifiedUid != userId.trim()) {
            emit(
                AdminStatus(
                    isOwner = false,
                    checked = true,
                    error = "تعارض UID بين واجهة التطبيق وجلسة FirebaseAuth.currentUser الحالية.",
                    errorCode = "UID_MISMATCH",
                    databaseId = databaseId,
                    documentPath = path,
                    checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                    projectId = projectId,
                    runtimeUid = verifiedUid,
                    fullReadPath = fullPath,
                    snapExists = null,
                    rawFirebaseError = "Expected=$userId, live=$verifiedUid",
                )
            )
            return@flow
        }
        if (!isValidAdminDocId(verifiedUid)) {
            emit(
                AdminStatus(
                    isOwner = false,
                    checked = true,
                    error = "تنسيق معرّف المستخدم غير مطابق لقواعد Firestore (isValidId).",
                    errorCode = "INVALID_UID_FORMAT",
                    databaseId = databaseId,
                    documentPath = path,
                    checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                    projectId = projectId,
                    runtimeUid = verifiedUid,
                    fullReadPath = fullPath,
                    snapExists = null,
                    rawFirebaseError = "UID failed regex ^[a-zA-Z0-9_\\-]{1,128}$",
                )
            )
            return@flow
        }

        // Owner verification relies strictly on /admins/{verifiedUid} inside the dedicated
        // LAMMA AI Firestore database. Client writes to /admins are denied by firestore.rules.
        emitAll(
            docRef
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val exists = snap.exists()
                    val dataMap = if (exists) snap.data.orEmpty() else emptyMap()
                    val fieldNames = if (exists) dataMap.keys.sorted() else emptyList()
                    AdminStatus(
                        isOwner = exists,
                        checked = true,
                        databaseId = databaseId,
                        documentPath = path,
                        role = if (exists) snap.getString("role").orEmpty() else "",
                        fromCache = snap.metadata.isFromCache,
                        checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                        projectId = projectId,
                        runtimeUid = verifiedUid,
                        fullReadPath = fullPath,
                        snapExists = exists,
                        fieldCount = if (exists) dataMap.size else null,
                        fieldNames = fieldNames,
                        rawFirebaseError = null,
                    )
                }
                .catch { error ->
                    val fe = unwrapFirestore(error)
                    if (fe == null && error is CancellationException) throw error
                    val root = fe ?: error
                    val codeName = fe?.code?.name ?: root.javaClass.simpleName
                    val rawMsg = root.message ?: root.localizedMessage ?: root.toString()
                    handleFirestoreError(root, OperationType.GET, path)
                    emit(
                        AdminStatus(
                            isOwner = false,
                            checked = true,
                            error = formatAdminFirestoreError(codeName, rawMsg, databaseId, path),
                            errorCode = codeName,
                            databaseId = databaseId,
                            documentPath = path,
                            checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                            projectId = projectId,
                            runtimeUid = verifiedUid,
                            fullReadPath = fullPath,
                            snapExists = null,
                            rawFirebaseError = "$codeName: $rawMsg",
                        )
                    )
                }
        )
    }

    companion object {
        private val VALID_ADMIN_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

        fun isValidAdminDocId(id: String): Boolean =
            id.length in 1..128 && VALID_ADMIN_ID_REGEX.matches(id)

        fun formatAdminFirestoreError(
            errorCode: String?,
            rawMessage: String?,
            databaseId: String,
            documentPath: String,
        ): String {
            val detail = rawMessage?.takeIf { it.isNotBlank() }?.take(260) ?: "بدون رسالة تفصيلية من الخادم"
            val dbLabel = databaseId.ifBlank { "LAMMA AI" }
            return when (errorCode) {
                "PERMISSION_DENIED" ->
                    "رفضت قواعد Firestore قراءة $documentPath في قاعدة $dbLabel. السبب الفعلي: $detail"
                "NOT_FOUND" ->
                    "قاعدة البيانات $dbLabel أو المسار غير موجود على الخادم. السبب الفعلي: $detail"
                "UNAUTHENTICATED" ->
                    "انتهت صلاحية رمز جلسة Google أو لم يصل بعد للخادم. أعد تسجيل الدخول أو اضغط إعادة الفحص. ($detail)"
                "UNAVAILABLE" ->
                    "تعذر الوصول إلى خادم Firestore حالياً (شبكة/اتصال). ($detail)"
                "DEADLINE_EXCEEDED" ->
                    "انتهت مهلة الاتصال بخادم Firestore أثناء التحقق من المالك. ($detail)"
                "FAILED_PRECONDITION" ->
                    "شرط غير مكتمل في قاعدة Firestore (فحص App Check أو إعدادات القاعدة). ($detail)"
                else -> detail
            }
        }
    }

    private fun <T : Any> observeUserCollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>,
        orderField: String = "updatedAt",
    ): Flow<List<T>> = flow {
        val path = "users/$userId/$collectionName"
        emitAll(
            db.collection("users").document(userId)
                .collection(collectionName)
                .orderBy(orderField, Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fe = unwrapFirestore(error)
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // ---- Custom Agent Teams ----
    fun observeTeams(userId: String): Flow<List<AgentTeam>> =
        observeUserCollection(userId, "teams", AgentTeam::class.java, "updatedAt")

    suspend fun saveTeam(
        userId: String,
        name: String,
        description: String,
        members: List<TeamMemberConfig>,
        editingId: String? = null,
    ): Result<String> {
        val safeName = name.trim().take(100)
        val safeDesc = description.trim().take(500)
        val safeMembers = members.take(12).map { m ->
            mapOf(
                "roleId" to LammaAgent.fromId(m.roleId).id,
                "nameAr" to m.nameAr.trim().ifEmpty { LammaAgent.fromId(m.roleId).titleAr }.take(60),
                "instructions" to m.instructions.trim().take(600),
            )
        }
        var docPath = "users/$userId/teams"
        return try {
            val uid = requireUserId(userId)
            require(safeName.isNotEmpty()) { "اسم الفريق مطلوب." }
            require(safeMembers.isNotEmpty()) { "أضف عضواً واحداً على الأقل." }
            val col = db.collection("users").document(uid).collection("teams")
            if (editingId.isNullOrBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "description" to safeDesc,
                        "members" to safeMembers,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(docRef.id)
            } else {
                val docRef = col.document(editingId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "name" to safeName,
                        "description" to safeDesc,
                        "members" to safeMembers,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(editingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTeam(userId: String, teamId: String): Result<Unit> = deleteDoc(userId, "teams", teamId)

    // ---- Projects / APK Imports ----
    fun observeProjects(userId: String): Flow<List<ProjectRecord>> =
        observeUserCollection(userId, "projects", ProjectRecord::class.java, "updatedAt")

    suspend fun addProject(
        userId: String,
        name: String,
        projectType: ProjectType,
        status: String,
        summary: String,
    ): Result<String> {
        var docPath = "users/$userId/projects"
        return try {
            val uid = requireUserId(userId)
            val safeName = name.trim().ifEmpty { "مشروع جديد" }.take(120)
            val safeStatus = status.takeIf { it in setOf("ACTIVE", "REVIEWED", "ARCHIVED") } ?: "ACTIVE"
            val docRef = db.collection("users").document(uid).collection("projects").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "projectType" to projectType.name,
                    "status" to safeStatus,
                    "summary" to summary.trim().take(4000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(userId: String, projectId: String): Result<Unit> = deleteDoc(userId, "projects", projectId)

    // ---- Research ----
    fun observeResearch(userId: String): Flow<List<ResearchItem>> =
        observeUserCollection(userId, "research", ResearchItem::class.java, "createdAt")

    suspend fun addResearch(
        userId: String,
        title: String,
        url: String,
        summary: String,
        sourceType: String,
    ): Result<String> {
        var docPath = "users/$userId/research"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().ifEmpty { "بحث محفوظ" }.take(160)
            val safeSummary = summary.trim().take(8000)
            require(safeSummary.isNotEmpty()) { "الملخص فارغ." }
            val safeType = sourceType.takeIf { it in setOf("URL_SUMMARY", "IMAGE_ANALYSIS", "COMPARISON", "NOTE") } ?: "NOTE"
            val docRef = db.collection("users").document(uid).collection("research").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "url" to url.trim().take(1000),
                    "summary" to safeSummary,
                    "sourceType" to safeType,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteResearch(userId: String, researchId: String): Result<Unit> = deleteDoc(userId, "research", researchId)

    // ---- Content Studio ----
    fun observeContentItems(userId: String): Flow<List<ContentItem>> =
        observeUserCollection(userId, "content_items", ContentItem::class.java, "updatedAt")

    suspend fun saveContentItem(
        userId: String,
        title: String,
        contentType: ContentType,
        body: String,
    ): Result<String> {
        var docPath = "users/$userId/content_items"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().ifEmpty { contentType.labelAr }.take(140)
            val safeBody = body.trim().take(8000)
            require(safeBody.isNotEmpty()) { "المحتوى فارغ." }
            val docRef = db.collection("users").document(uid).collection("content_items").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "contentType" to contentType.name,
                    "body" to safeBody,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteContentItem(userId: String, itemId: String): Result<Unit> = deleteDoc(userId, "content_items", itemId)

    // ---- Social Center Drafts ----
    fun observeSocialDrafts(userId: String): Flow<List<SocialDraft>> =
        observeUserCollection(userId, "social_drafts", SocialDraft::class.java, "updatedAt")

    suspend fun saveSocialDraft(
        userId: String,
        platform: SocialPlatform,
        title: String,
        caption: String,
        mediaNote: String,
        status: SocialDraftStatus,
        scheduledAtLabel: String,
    ): Result<String> {
        var docPath = "users/$userId/social_drafts"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().ifEmpty { platform.labelAr }.take(140)
            val safeCaption = caption.trim().take(5000)
            require(safeCaption.isNotEmpty()) { "نص المنشور مطلوب." }
            val docRef = db.collection("users").document(uid).collection("social_drafts").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "platform" to platform.name,
                    "title" to safeTitle,
                    "caption" to safeCaption,
                    "mediaNote" to mediaNote.trim().take(500),
                    "status" to status.name,
                    "scheduledAtLabel" to scheduledAtLabel.trim().take(80),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSocialDraftStatus(
        userId: String,
        draftId: String,
        status: SocialDraftStatus,
        scheduledAtLabel: String? = null,
    ): Result<Unit> {
        val docPath = "users/$userId/social_drafts/$draftId"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (scheduledAtLabel != null) {
                updates["scheduledAtLabel"] = scheduledAtLabel.trim().take(80)
            }
            db.collection("users").document(uid).collection("social_drafts").document(draftId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSocialDraft(userId: String, draftId: String): Result<Unit> = deleteDoc(userId, "social_drafts", draftId)

    // ---- Background Tasks ----
    fun observeTasks(userId: String): Flow<List<LammaTask>> =
        observeUserCollection(userId, "tasks", LammaTask::class.java, "updatedAt")

    suspend fun createTask(
        userId: String,
        title: String,
        kind: TaskKind,
        status: TaskStatus = TaskStatus.PENDING,
        progress: Long = 0L,
        resultSummary: String = "",
    ): Result<String> {
        var docPath = "users/$userId/tasks"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("tasks").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifEmpty { "مهمة" }.take(160),
                    "kind" to kind.name,
                    "status" to status.name,
                    "progress" to progress.coerceIn(0L, 100L),
                    "resultSummary" to resultSummary.trim().take(6000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTaskStatus(
        userId: String,
        taskId: String,
        status: TaskStatus,
        progress: Long,
        resultSummary: String,
    ): Result<Unit> {
        val docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "progress" to progress.coerceIn(0L, 100L),
                        "resultSummary" to resultSummary.trim().take(6000),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> = deleteDoc(userId, "tasks", taskId)

    // ---- Audit Logs ----
    fun observeAuditLogs(userId: String): Flow<List<AuditLogEntry>> =
        observeUserCollection(userId, "audit_logs", AuditLogEntry::class.java, "createdAt")

    suspend fun addAuditLog(
        userId: String,
        action: String,
        section: String,
        status: String,
        detail: String,
    ): Result<Unit> {
        var docPath = "users/$userId/audit_logs"
        return try {
            val uid = requireUserId(userId)
            val safeStatus = status.takeIf { it in setOf("OK", "WARN", "ERROR", "PENDING_APPROVAL") } ?: "OK"
            val docRef = db.collection("users").document(uid).collection("audit_logs").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "action" to action.trim().ifEmpty { "ACTION" }.take(140),
                    "section" to section.trim().ifEmpty { "SYSTEM" }.take(60),
                    "status" to safeStatus,
                    "detail" to detail.trim().take(1000),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAuditLog(userId: String, logId: String): Result<Unit> = deleteDoc(userId, "audit_logs", logId)

    private suspend fun deleteDoc(userId: String, collection: String, id: String): Result<Unit> {
        val docPath = "users/$userId/$collection/$id"
        return try {
            val uid = requireUserId(userId)
            require(id.isNotBlank())
            db.collection("users").document(uid).collection(collection).document(id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
