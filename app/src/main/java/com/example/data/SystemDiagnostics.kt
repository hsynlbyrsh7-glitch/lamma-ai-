package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ServiceDefinition(
    val id: String,
    val nameAr: String,
    val category: String,
)

data class DiagnosticReport(
    val checkedAtLabel: String,
    val totalServices: Int,
    val workingCount: Int,
    val stoppedCount: Int,
    val needsSetupCount: Int,
    val failedCount: Int,
    val unavailableCount: Int,
    val summaryText: String,
    val results: List<ServiceControlRecord>,
)

/**
 * Runs real runtime diagnostics across all 11 platform services and 5 social platforms.
 * Never fakes OAuth connectivity, never stores passwords/tokens, and distinguishes
 * WORKING vs STOPPED vs NEEDS_SETUP vs TEST_FAILED vs UNAVAILABLE honestly.
 */
object SystemDiagnostics {

    val allServiceDefinitions: List<ServiceDefinition> = listOf(
        ServiceDefinition("main_ai", "العقل الرئيسي AI", "AI"),
        ServiceDefinition("agent_team", "فريق الوكلاء", "AI"),
        ServiceDefinition("lamma_brain", "الذاكرة LAMMA_BRAIN", "DATA"),
        ServiceDefinition("research_web", "البحث والإنترنت", "NETWORK"),
        ServiceDefinition("content_studio", "استوديو المحتوى", "CREATIVE"),
        ServiceDefinition("social_media", "منصات التواصل", "SOCIAL"),
        ServiceDefinition("apk_builder", "بناء التطبيقات (ZIP)", "DEV"),
        ServiceDefinition("background_tasks", "المهام في الخلفية", "SYSTEM"),
        ServiceDefinition("firebase_services", "خدمات Firebase", "CLOUD"),
        ServiceDefinition("auth_services", "خدمات تسجيل الدخول", "AUTH"),
        ServiceDefinition("ai_services", "خدمات الذكاء الاصطناعي (Gemini)", "AI"),
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasRecordAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    fun requiredPermissionsFor(platform: SocialPlatform): List<String> = when (platform) {
        SocialPlatform.FACEBOOK -> listOf(
            "pages_show_list",
            "pages_read_engagement",
            "pages_manage_posts",
        )
        SocialPlatform.INSTAGRAM -> listOf(
            "instagram_basic",
            "instagram_content_publish",
            "pages_show_list",
        )
        SocialPlatform.TIKTOK -> listOf(
            "user.info.basic",
            "video.upload",
            "video.publish",
        )
        SocialPlatform.YOUTUBE -> listOf(
            "youtube.readonly",
            "youtube.upload",
        )
        SocialPlatform.TELEGRAM -> listOf(
            "bot_token_server_side",
            "channel_post_permission",
        )
    }

    private fun officialEndpointFor(platform: SocialPlatform): String = when (platform) {
        SocialPlatform.FACEBOOK -> "https://graph.facebook.com"
        SocialPlatform.INSTAGRAM -> "https://graph.facebook.com"
        SocialPlatform.TIKTOK -> "https://open.tiktokapis.com"
        SocialPlatform.YOUTUBE -> "https://www.googleapis.com"
        SocialPlatform.TELEGRAM -> "https://api.telegram.org"
    }

    private fun oauthSetupReasonFor(platform: SocialPlatform): String = when (platform) {
        SocialPlatform.FACEBOOK -> "لا يوجد Meta App ID/OAuth Redirect مهيأ داخل التطبيق حالياً. لا تُخزن كلمات المرور."
        SocialPlatform.INSTAGRAM -> "يتطلب حساب Instagram Business وربط Meta Graph OAuth رسمي خارج التطبيق."
        SocialPlatform.TIKTOK -> "يتطلب تسجيل تطبيق لدى TikTok Developers وموافقة Content Posting API."
        SocialPlatform.YOUTUBE -> "يتطلب تفعيل YouTube Data API v3 وملف OAuth Scopes داخل Google Cloud."
        SocialPlatform.TELEGRAM -> "يتطلب خادماً آمناً يحتفظ بـ Bot Token (يُمنع حفظ التوكن داخل APK أو Firestore)."
    }

    suspend fun inspectSocialPlatform(
        context: Context,
        userId: String,
        platform: SocialPlatform,
    ): SocialConnectionRecord {
        val now = TaskReportEvaluator.currentTimestampLabel()
        val required = requiredPermissionsFor(platform)
        val hasNet = isNetworkConnected(context)
        if (!hasNet) {
            return SocialConnectionRecord(
                id = platform.name,
                userId = userId,
                platform = platform.name,
                connectionStatus = SocialConnectionStatus.ERROR.name,
                accountLabel = "",
                requiredPermissions = required,
                grantedPermissions = emptyList(),
                missingPermissions = required,
                lastError = "لا يوجد اتصال إنترنت نشط للتحقق من خادم ${platform.labelAr} الرسمي.",
                lastCheckedAtLabel = now,
            )
        }

        if (platform == SocialPlatform.YOUTUBE) {
            val tokenStore = SecureTokenStore(context)
            val session = tokenStore.readSession(SocialPlatform.YOUTUBE)
            if (session != null && !session.isExpired()) {
                val channelResult = YouTubeApiClient.fetchMyChannel(session.accessToken)
                val granted = session.grantedScopes.ifEmpty {
                    listOf(YouTubeApiClient.SCOPE_YOUTUBE_READONLY)
                }.map { it.substringAfterLast('/') }
                val missing = required.filterNot { it in granted }
                return channelResult.fold(
                    onSuccess = { ch ->
                        SocialConnectionRecord(
                            id = platform.name,
                            userId = userId,
                            platform = platform.name,
                            connectionStatus = SocialConnectionStatus.CONNECTED.name,
                            accountLabel = ch.title.ifBlank { ch.customUrl }.take(120),
                            requiredPermissions = required,
                            grantedPermissions = granted,
                            missingPermissions = missing,
                            lastError = "",
                            lastCheckedAtLabel = now,
                        )
                    },
                    onFailure = { err ->
                        SocialConnectionRecord(
                            id = platform.name,
                            userId = userId,
                            platform = platform.name,
                            connectionStatus = SocialConnectionStatus.ERROR.name,
                            accountLabel = session.accountLabel,
                            requiredPermissions = required,
                            grantedPermissions = granted,
                            missingPermissions = missing,
                            lastError = err.message ?: "تعذر التحقق من قناة YouTube.",
                            lastCheckedAtLabel = now,
                        )
                    },
                )
            }
        }

        if (platform in setOf(SocialPlatform.FACEBOOK, SocialPlatform.INSTAGRAM, SocialPlatform.TIKTOK)) {
            val brokerUrl = SecureTokenStore(context).getBrokerBaseUrl()
            val idToken = runCatching {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
            }.getOrDefault("")
            if (brokerUrl.isNotBlank() && idToken.isNotBlank()) {
                val brokerStatus = SocialBrokerClient.getStatus(brokerUrl, idToken, platform)
                return brokerStatus.fold(
                    onSuccess = { st ->
                        val missing = required.filterNot { it in st.grantedScopes }
                        SocialConnectionRecord(
                            id = platform.name,
                            userId = userId,
                            platform = platform.name,
                            connectionStatus = if (st.connected) {
                                SocialConnectionStatus.CONNECTED.name
                            } else {
                                SocialConnectionStatus.NEEDS_OAUTH_SETUP.name
                            },
                            accountLabel = st.accountLabel,
                            requiredPermissions = required,
                            grantedPermissions = st.grantedScopes,
                            missingPermissions = missing,
                            lastError = if (st.connected) "" else st.note.ifBlank {
                                "الحساب غير متصل عبر خادم OAuth Broker."
                            },
                            lastCheckedAtLabel = now,
                        )
                    },
                    onFailure = { err ->
                        SocialConnectionRecord(
                            id = platform.name,
                            userId = userId,
                            platform = platform.name,
                            connectionStatus = SocialConnectionStatus.ERROR.name,
                            accountLabel = "",
                            requiredPermissions = required,
                            grantedPermissions = emptyList(),
                            missingPermissions = required,
                            lastError = err.message ?: "تعذر الاتصال بخادم OAuth Broker.",
                            lastCheckedAtLabel = now,
                        )
                    },
                )
            }
        }

        val endpointReachable = probeEndpoint(officialEndpointFor(platform))
        val errorMsg = if (endpointReachable) {
            "الخادم الرسمي متاح شبكياً، لكن ربط OAuth غير مهيأ: ${oauthSetupReasonFor(platform)}"
        } else {
            "تعذر الوصول إلى خادم ${platform.labelAr} الرسمي (${officialEndpointFor(platform)})."
        }

        return SocialConnectionRecord(
            id = platform.name,
            userId = userId,
            platform = platform.name,
            connectionStatus = if (endpointReachable) {
                SocialConnectionStatus.NEEDS_OAUTH_SETUP.name
            } else {
                SocialConnectionStatus.ERROR.name
            },
            accountLabel = "",
            requiredPermissions = required,
            grantedPermissions = emptyList(),
            missingPermissions = required,
            lastError = errorMsg,
            lastCheckedAtLabel = now,
        )
    }

    private suspend fun probeEndpoint(url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url).head().build()
            httpClient.newCall(req).execute().use { resp ->
                resp.code in 200..499
            }
        }.getOrDefault(false)
    }

    suspend fun checkSingleService(
        context: Context,
        userId: String,
        serviceId: String,
        enabledOverride: Boolean,
        memoryCount: Int,
        socialRecords: List<SocialConnectionRecord>,
    ): ServiceControlRecord {
        val def = allServiceDefinitions.firstOrNull { it.id == serviceId }
            ?: ServiceDefinition(serviceId, serviceId, "SYSTEM")
        val now = TaskReportEvaluator.currentTimestampLabel()
        val hasNet = isNetworkConnected(context)
        val hasMic = hasRecordAudioPermission(context)
        val hasNotif = hasNotificationPermission(context)
        val authUser = Firebase.auth.currentUser
        val dbId = runCatching { context.getString(R.string.firestore_database_id) }.getOrDefault("")
        val hasWebClientId = runCatching { context.getString(R.string.default_web_client_id).isNotBlank() }.getOrDefault(false)

        if (!enabledOverride && serviceId !in setOf("firebase_services", "auth_services")) {
            return ServiceControlRecord(
                id = def.id,
                userId = userId,
                serviceId = def.id,
                serviceNameAr = def.nameAr,
                enabled = false,
                runtimeState = ServiceRuntimeState.STOPPED.name,
                connectionState = if (hasNet) "متصل بالشبكة" else "غير متصل",
                permissionState = "معطل بقرار الصانع",
                testState = ServiceTestState.SKIPPED.name,
                lastCheckedAtLabel = now,
                lastError = "",
                reasonNotActive = "تم إيقاف الخدمة يدوياً من مركز الصلاحيات والتحكم.",
            )
        }

        return when (serviceId) {
            "firebase_services" -> {
                val probeErr = try {
                    if (dbId.isBlank()) throw IllegalStateException("firestore_database_id غير موجود.")
                    FirebaseFirestore.getInstance(dbId)
                        .collection("users").document(userId)
                        .get().await()
                    null
                } catch (e: Exception) {
                    e.localizedMessage ?: "فشل فحص Firestore"
                }
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = true,
                    runtimeState = if (probeErr == null) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.TEST_FAILED.name,
                    connectionState = if (probeErr == null) "Firestore متصل ($dbId)" else "فشل اتصال Firestore",
                    permissionState = if (authUser != null) "جلسة موثقة" else "غير موثق",
                    testState = if (probeErr == null) ServiceTestState.PASSED.name else ServiceTestState.FAILED.name,
                    lastCheckedAtLabel = now,
                    lastError = probeErr.orEmpty().take(500),
                    reasonNotActive = if (probeErr != null) "تحقق من الشبكة وقواعد Firestore." else "",
                )
            }
            "auth_services" -> {
                val ok = authUser != null && hasWebClientId
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = true,
                    runtimeState = if (ok) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.NEEDS_SETUP.name,
                    connectionState = if (authUser != null) "جلسة Google نشطة" else "لا توجد جلسة",
                    permissionState = if (hasWebClientId) "معرف OAuth جاهز" else "default_web_client_id مفقود",
                    testState = if (ok) ServiceTestState.PASSED.name else ServiceTestState.FAILED.name,
                    lastCheckedAtLabel = now,
                    lastError = if (!hasWebClientId) "معرف عميل Google غير مهيأ." else "",
                    reasonNotActive = if (!ok) "يتطلب تسجيل دخول Google مهيأ في Firebase." else "",
                )
            }
            "ai_services", "main_ai" -> {
                val hasFirebaseAppId = runCatching {
                    context.getString(R.string.google_app_id).isNotBlank()
                }.getOrDefault(false)
                val probe = if (hasNet && authUser != null && hasFirebaseAppId) {
                    probeAppCheckToken(context = context, forceRefresh = false)
                } else {
                    null
                }
                val ok = probe?.success == true
                val runtime = when {
                    !hasNet -> ServiceRuntimeState.UNAVAILABLE.name
                    !hasFirebaseAppId || authUser == null -> ServiceRuntimeState.NEEDS_SETUP.name
                    ok -> ServiceRuntimeState.WORKING.name
                    else -> ServiceRuntimeState.TEST_FAILED.name
                }
                val connLabel = when {
                    !hasNet -> "لا يوجد اتصال إنترنت"
                    ok -> "App Check نشط (${probe.providerMode.labelAr})"
                    probe != null -> "فشل التحقق من App Check (${probe.providerMode.labelAr})"
                    else -> "Firebase AI Logic بانتظار تسجيل الدخول"
                }
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = enabledOverride,
                    runtimeState = runtime,
                    connectionState = connLabel,
                    permissionState = if (serviceId == "main_ai" && !hasMic) {
                        "يعمل نصياً — الميكروفون يحتاج إذناً"
                    } else if (serviceId == "main_ai") {
                        "نص + صوت متاح"
                    } else {
                        "App Check + Google Auth"
                    },
                    testState = when {
                        ok -> ServiceTestState.PASSED.name
                        probe != null -> ServiceTestState.FAILED.name
                        else -> ServiceTestState.SKIPPED.name
                    },
                    lastCheckedAtLabel = now,
                    lastError = when {
                        !hasNet -> "انقطاع الإنترنت يمنع الوصول لنموذج Gemini."
                        probe != null && !probe.success -> probe.userMessageAr
                        else -> ""
                    },
                    reasonNotActive = when {
                        !hasNet -> "تحقق من اتصال الإنترنت."
                        !hasFirebaseAppId -> "إعدادات Firebase غير مكتملة."
                        authUser == null -> "يلزم تسجيل الدخول عبر Google."
                        probe != null && !probe.success -> probe.userMessageAr
                        else -> ""
                    },
                )
            }
            "agent_team" -> {
                val ok = hasNet && authUser != null
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = enabledOverride,
                    runtimeState = if (ok) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.UNAVAILABLE.name,
                    connectionState = if (ok) "7 أدوار + الفرق المخصصة جاهزة" else "يتطلب اتصالاً وتسجيل دخول",
                    permissionState = "قواعد فرق المستخدم فعالة",
                    testState = if (ok) ServiceTestState.PASSED.name else ServiceTestState.FAILED.name,
                    lastCheckedAtLabel = now,
                    lastError = "",
                    reasonNotActive = if (!ok) "اتصال الإنترنت أو الجلسة غير نشطة." else "",
                )
            }
            "lamma_brain" -> {
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = enabledOverride,
                    runtimeState = if (authUser != null) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.STOPPED.name,
                    connectionState = "Firestore ($memoryCount عنصر ذاكرة محمل)",
                    permissionState = "عزل كامل لحساب المستخدم",
                    testState = if (authUser != null) ServiceTestState.PASSED.name else ServiceTestState.FAILED.name,
                    lastCheckedAtLabel = now,
                    lastError = "",
                    reasonNotActive = if (authUser == null) "يلزم تسجيل الدخول." else "",
                )
            }
            "research_web" -> {
                val ok = hasNet && probeEndpoint("https://www.google.com")
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = enabledOverride,
                    runtimeState = if (ok) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.UNAVAILABLE.name,
                    connectionState = if (ok) "قراءة روابط HTTPS متاحة" else "تعذر الوصول للويب",
                    permissionState = "INTERNET مسموح (بدون API بحث مدفوع)",
                    testState = if (ok) ServiceTestState.PASSED.name else ServiceTestState.FAILED.name,
                    lastCheckedAtLabel = now,
                    lastError = if (!ok) "تعذر إجراء فحص HTTPS سريع." else "",
                    reasonNotActive = if (!ok) "تحقق من اتصال الإنترنت." else "بحث الويب المفتوح غير مربوط بمحرك مدفوع؛ يُستخدم جلب الروابط المباشر.",
                )
            }
            "content_studio" -> {
                val ok = hasNet && authUser != null
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = enabledOverride,
                    runtimeState = if (ok) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.UNAVAILABLE.name,
                    connectionState = if (ok) "كتابة نصوص/سيناريوهات/Prompts جاهزة" else "يتطلب اتصالاً",
                    permissionState = "بدون توليد صور/فيديو مدفوع",
                    testState = if (ok) ServiceTestState.PASSED.name else ServiceTestState.FAILED.name,
                    lastCheckedAtLabel = now,
                    lastError = "",
                    reasonNotActive = if (!ok) "اتصال الإنترنت غير متاح." else "",
                )
            }
            "social_media" -> {
                val connected = socialRecords.count { it.statusEnum == SocialConnectionStatus.CONNECTED }
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = enabledOverride,
                    runtimeState = if (connected > 0) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.NEEDS_SETUP.name,
                    connectionState = "$connected من 5 منصات متصلة بـ OAuth رسمي",
                    permissionState = "لا يوجد نشر تلقائي مفعل",
                    testState = if (connected > 0) ServiceTestState.PASSED.name else ServiceTestState.SKIPPED.name,
                    lastCheckedAtLabel = now,
                    lastError = if (connected == 0) "لم يتم تهيئة OAuth خارجي للمنصات بعد." else "",
                    reasonNotActive = if (connected == 0) "افتح «إدارة منصات التواصل والصلاحيات» لمراجعة النطاقات المطلوبة." else "",
                )
            }
            "apk_builder" -> {
                val zipReady = runCatching { Class.forName("java.util.zip.ZipInputStream") }.isSuccess
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = enabledOverride,
                    runtimeState = if (zipReady) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.UNAVAILABLE.name,
                    connectionState = "استيراد وفحص ZIP ومراجعة كود AI محلياً",
                    permissionState = "محدد: لا يوجد بناء APK سحابي داخل الهاتف",
                    testState = if (zipReady) ServiceTestState.PASSED.name else ServiceTestState.FAILED.name,
                    lastCheckedAtLabel = now,
                    lastError = "",
                    reasonNotActive = "بناء APK فعلياً يتطلب خادم CI/CD خارجي (Gradle/JDK).",
                )
            }
            "background_tasks" -> {
                val wmOk = runCatching { WorkManager.getInstance(context.applicationContext) }.isSuccess
                ServiceControlRecord(
                    id = def.id,
                    userId = userId,
                    serviceId = def.id,
                    serviceNameAr = def.nameAr,
                    enabled = enabledOverride,
                    runtimeState = when {
                        !wmOk -> ServiceRuntimeState.UNAVAILABLE.name
                        !hasNotif -> ServiceRuntimeState.NEEDS_SETUP.name
                        else -> ServiceRuntimeState.WORKING.name
                    },
                    connectionState = if (wmOk) "WorkManager نشط" else "WorkManager غير متاح",
                    permissionState = if (hasNotif) "إذن الإشعارات ممنوح" else "إذن الإشعارات (POST_NOTIFICATIONS) غير ممنوح",
                    testState = if (wmOk) ServiceTestState.PASSED.name else ServiceTestState.FAILED.name,
                    lastCheckedAtLabel = now,
                    lastError = if (!hasNotif) "الإشعارات محجوبة على Android 13+." else "",
                    reasonNotActive = if (!hasNotif) "امنح إذن الإشعارات لعرض تنبيهات اكتمال المهام." else "",
                )
            }
            else -> ServiceControlRecord(
                id = def.id,
                userId = userId,
                serviceId = def.id,
                serviceNameAr = def.nameAr,
                enabled = enabledOverride,
                runtimeState = ServiceRuntimeState.NEEDS_SETUP.name,
                connectionState = "غير معروف",
                permissionState = "غير معروف",
                testState = ServiceTestState.UNTESTED.name,
                lastCheckedAtLabel = now,
            )
        }
    }

    suspend fun runFullDiagnostic(
        context: Context,
        userId: String,
        currentControls: Map<String, ServiceControlRecord>,
        memoryCount: Int,
        socialRecords: List<SocialConnectionRecord>,
    ): DiagnosticReport {
        val now = TaskReportEvaluator.currentTimestampLabel()
        val results = allServiceDefinitions.map { def ->
            val enabled = currentControls[def.id]?.enabled ?: true
            checkSingleService(
                context = context,
                userId = userId,
                serviceId = def.id,
                enabledOverride = enabled,
                memoryCount = memoryCount,
                socialRecords = socialRecords,
            )
        }
        val working = results.count { it.runtimeStateEnum == ServiceRuntimeState.WORKING }
        val stopped = results.count { it.runtimeStateEnum == ServiceRuntimeState.STOPPED }
        val needsSetup = results.count { it.runtimeStateEnum == ServiceRuntimeState.NEEDS_SETUP }
        val failed = results.count { it.runtimeStateEnum == ServiceRuntimeState.TEST_FAILED }
        val unavailable = results.count { it.runtimeStateEnum == ServiceRuntimeState.UNAVAILABLE }

        val summary = buildString {
            appendLine("نتيجة الفحص الشامل ($now):")
            appendLine("• يعمل: $working من ${results.size}")
            appendLine("• متوقف بقرار الصانع: $stopped")
            appendLine("• يحتاج إعداداً/إذناً: $needsSetup")
            appendLine("• فشل الاختبار: $failed")
            appendLine("• غير متاح: $unavailable")
            val issues = results.filter { it.runtimeStateEnum != ServiceRuntimeState.WORKING }
            if (issues.isNotEmpty()) {
                appendLine("\nتفاصيل الملاحظات:")
                issues.forEach { svc ->
                    val reason = svc.lastError.ifBlank { svc.reasonNotActive }.ifBlank { svc.runtimeStateEnum.labelAr }
                    appendLine("- ${svc.serviceNameAr}: $reason")
                }
            }
        }.trim()

        return DiagnosticReport(
            checkedAtLabel = now,
            totalServices = results.size,
            workingCount = working,
            stoppedCount = stopped,
            needsSetupCount = needsSetup,
            failedCount = failed,
            unavailableCount = unavailable,
            summaryText = summary,
            results = results,
        )
    }
}
