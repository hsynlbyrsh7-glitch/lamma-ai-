package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * V2.1 repository covering owner-only social connection states, service controls,
 * and immutable deterministic task performance reports.
 * Strictly aligned 1:1 with firestore.rules.
 */
class LammaOwnerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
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

    private fun <T : Any> observeSubcollection(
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

    // ---- Social Connections & Permissions (owner-only in Firestore rules) ----
    fun observeSocialConnections(userId: String): Flow<List<SocialConnectionRecord>> =
        observeSubcollection(userId, "social_connections", SocialConnectionRecord::class.java, "updatedAt")

    suspend fun upsertSocialConnection(
        userId: String,
        record: SocialConnectionRecord,
    ): Result<Unit> {
        val platform = SocialPlatform.fromRaw(record.platform)
        val docPath = "users/$userId/social_connections/${platform.name}"
        return try {
            val uid = requireUserId(userId)
            val status = SocialConnectionStatus.fromRaw(record.connectionStatus)
            val payload = mapOf(
                "userId" to uid,
                "platform" to platform.name,
                "connectionStatus" to status.name,
                "accountLabel" to record.accountLabel.trim().take(120),
                "requiredPermissions" to record.requiredPermissions.take(12).map { it.take(80) },
                "grantedPermissions" to record.grantedPermissions.take(12).map { it.take(80) },
                "missingPermissions" to record.missingPermissions.take(12).map { it.take(80) },
                "lastError" to record.lastError.trim().take(600),
                "lastCheckedAtLabel" to record.lastCheckedAtLabel.trim().take(80),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(uid)
                .collection("social_connections").document(platform.name)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSocialConnection(userId: String, platform: SocialPlatform): Result<Unit> {
        val docPath = "users/$userId/social_connections/${platform.name}"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("social_connections").document(platform.name)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Service Control Center (owner-only in Firestore rules) ----
    fun observeServiceControls(userId: String): Flow<List<ServiceControlRecord>> =
        observeSubcollection(userId, "service_controls", ServiceControlRecord::class.java, "updatedAt")

    suspend fun upsertServiceControl(
        userId: String,
        record: ServiceControlRecord,
    ): Result<Unit> {
        val safeId = record.serviceId.trim().take(60)
        val docPath = "users/$userId/service_controls/$safeId"
        return try {
            val uid = requireUserId(userId)
            require(safeId.isNotEmpty()) { "معرف الخدمة فارغ." }
            val payload = mapOf(
                "userId" to uid,
                "serviceId" to safeId,
                "serviceNameAr" to record.serviceNameAr.trim().take(120),
                "enabled" to record.enabled,
                "runtimeState" to ServiceRuntimeState.fromRaw(record.runtimeState).name,
                "connectionState" to record.connectionState.trim().take(100),
                "permissionState" to record.permissionState.trim().take(140),
                "testState" to ServiceTestState.fromRaw(record.testState).name,
                "lastCheckedAtLabel" to record.lastCheckedAtLabel.trim().take(80),
                "lastError" to record.lastError.trim().take(600),
                "reasonNotActive" to record.reasonNotActive.trim().take(400),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(uid)
                .collection("service_controls").document(safeId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // ---- Deterministic Task Performance Reports (immutable after create) ----
    fun observeTaskReports(userId: String): Flow<List<TaskReport>> =
        observeSubcollection(userId, "task_reports", TaskReport::class.java, "createdAt")

    suspend fun saveTaskReport(
        userId: String,
        evaluated: EvaluatedTaskReport,
    ): Result<String> {
        var docPath = "users/$userId/task_reports"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("task_reports").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "taskName" to evaluated.taskName.trim().ifBlank { "مهمة" }.take(160),
                "taskType" to evaluated.taskType.name,
                "section" to evaluated.section.trim().ifBlank { "SYSTEM" }.take(60),
                "agentId" to evaluated.agentId.trim().ifBlank { LammaAgent.ASSISTANT.id }.take(40),
                "durationMs" to evaluated.durationMs.coerceIn(0L, 3_600_000L),
                "status" to evaluated.status.name,
                "qualityScore" to evaluated.qualityScore.coerceIn(0, 100),
                "accuracyScore" to evaluated.accuracyScore.coerceIn(-1, 100),
                "completionScore" to evaluated.completionScore.coerceIn(0, 100),
                "finalGrade" to evaluated.finalGrade.name,
                "errorsText" to evaluated.errorsText.trim().take(2000),
                "sourcesText" to evaluated.sourcesText.trim().take(2000),
                "toolsUsedText" to evaluated.toolsUsedText.trim().take(1000),
                "completedWork" to evaluated.completedWork.trim().take(2000),
                "incompleteWork" to evaluated.incompleteWork.trim().take(2000),
                "suggestions" to evaluated.suggestions.trim().take(1500),
                "dateLabel" to evaluated.dateLabel.trim().take(40),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTaskReport(userId: String, reportId: String): Result<Unit> {
        val docPath = "users/$userId/task_reports/$reportId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("task_reports").document(reportId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
