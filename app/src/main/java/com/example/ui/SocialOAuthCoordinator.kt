package com.example.ui

import android.content.Context
import android.net.Uri
import com.example.data.BrokerPublishRequest
import com.example.data.LammaOwnerRepository
import com.example.data.LammaPlatformRepository
import com.example.data.SecureTokenStore
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.SocialBrokerClient
import com.example.data.SocialConnectionRecord
import com.example.data.SocialConnectionStatus
import com.example.data.SocialPlatform
import com.example.data.StoredOAuthSession
import com.example.data.SystemDiagnostics
import com.example.data.TaskReportEvaluator
import com.example.data.YouTubeApiClient
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Extracted coordinator for all 4-platform OAuth, encrypted token persistence,
 * YouTube Data API v3 operations, Cloudflare Workers OAuth Broker calls,
 * account selection, comments, logs, and permission revocation.
 */
class SocialOAuthCoordinator(
    private val scope: CoroutineScope,
    private val repo: LammaPlatformRepository,
    private val ownerRepo: LammaOwnerRepository,
    private val currentUserId: String,
    private val isOwnerProvider: () -> Boolean,
    private val serviceControlsProvider: () -> Map<String, ServiceControlRecord>,
    private val onCheckPlatform: (Context, SocialPlatform) -> Unit,
    private val onToast: (String) -> Unit,
) {
    private val _state = MutableStateFlow(SocialOAuthUiState())
    val state: StateFlow<SocialOAuthUiState> = _state.asStateFlow()

    fun hydrate(context: Context) {
        val store = SecureTokenStore(context)
        val brokerUrl = store.getBrokerBaseUrl()
        val ytSession = store.readSession(SocialPlatform.YOUTUBE)
        val hasValidYt = ytSession != null && !ytSession.isExpired()
        _state.update { st ->
            st.copy(
                brokerBaseUrl = brokerUrl,
                youtube = st.youtube.copy(
                    authorizedLocally = hasValidYt,
                    grantedScopes = ytSession?.grantedScopes.orEmpty(),
                    lastError = if (ytSession != null && ytSession.isExpired()) {
                        "انتهت صلاحية جلسة YouTube المحلية. أعد ربط الحساب."
                    } else st.youtube.lastError,
                ),
            )
        }
        if (hasValidYt && _state.value.youtube.channel == null && !_state.value.youtube.loading) {
            refreshYouTube(context)
        }
    }

    fun saveBrokerBaseUrl(context: Context, rawUrl: String) {
        if (!isOwnerProvider()) return
        SecureTokenStore(context).saveBrokerBaseUrl(rawUrl)
            .onSuccess { normalized ->
                _state.update { it.copy(brokerBaseUrl = normalized) }
                scope.launch { repo.addAuditLog(currentUserId, "BROKER_URL_SAVED", "SOCIAL", "OK", normalized) }
                onToast("تم حفظ رابط خادم OAuth Broker الآمن.")
            }
            .onFailure { err -> onToast(err.message ?: "رابط غير صالح.") }
    }

    fun clearBrokerBaseUrl(context: Context) {
        if (!isOwnerProvider()) return
        SecureTokenStore(context).clearBrokerBaseUrl()
        _state.update {
            it.copy(
                brokerBaseUrl = "",
                availableAccounts = emptyMap(),
                selectedAccountIds = emptyMap(),
                commentsByPlatform = emptyMap(),
                logsByPlatform = emptyMap(),
                brokerErrors = emptyMap(),
            )
        }
        onToast("تمت إزالة رابط خادم OAuth Broker.")
    }

    fun onYouTubeAuthorized(context: Context, accessToken: String, grantedScopes: List<String>) {
        if (!isOwnerProvider()) return
        val store = SecureTokenStore(context)
        val normalizedScopes = grantedScopes.ifEmpty { YouTubeApiClient.REQUIRED_SCOPES }
        val session = StoredOAuthSession(
            platform = SocialPlatform.YOUTUBE,
            accessToken = accessToken,
            grantedScopes = normalizedScopes,
            expiresAtEpochMs = System.currentTimeMillis() + 55L * 60L * 1000L,
        )
        store.saveSession(session)
            .onSuccess {
                _state.update { st ->
                    st.copy(youtube = st.youtube.copy(authorizedLocally = true, grantedScopes = normalizedScopes, lastError = null))
                }
                refreshYouTube(context)
            }
            .onFailure { err ->
                _state.update { st -> st.copy(youtube = st.youtube.copy(lastError = "تعذر تشفير رمز YouTube: ${err.message}")) }
                onToast("تعذر حفظ تفويض YouTube بشكل مشفر.")
            }
    }

    fun onYouTubeAuthError(message: String) {
        _state.update { st -> st.copy(youtube = st.youtube.copy(loading = false, lastError = message)) }
        onToast(message)
    }

    fun refreshYouTube(context: Context) {
        if (!isOwnerProvider()) return
        val store = SecureTokenStore(context)
        val session = store.readSession(SocialPlatform.YOUTUBE)
        if (session == null || session.isExpired()) {
            _state.update { st ->
                st.copy(
                    youtube = st.youtube.copy(
                        authorizedLocally = false,
                        loading = false,
                        lastError = "لا توجد جلسة YouTube صالحة. اضغط ربط YouTube لمنح التفويض.",
                    ),
                )
            }
            return
        }
        scope.launch {
            _state.update { st -> st.copy(youtube = st.youtube.copy(loading = true, lastError = null)) }
            val channelRes = YouTubeApiClient.fetchMyChannel(session.accessToken)
            val now = TaskReportEvaluator.currentTimestampLabel()
            val required = SystemDiagnostics.requiredPermissionsFor(SocialPlatform.YOUTUBE)
            val grantedShort = session.grantedScopes.map { it.substringAfterLast('/') }.distinct()
            val missing = required.filterNot { it in grantedShort }

            channelRes.fold(
                onSuccess = { ch ->
                    val videos = YouTubeApiClient.fetchMyVideos(session.accessToken, ch.uploadsPlaylistId, 8)
                        .getOrDefault(emptyList())
                    val comments = videos.firstOrNull()?.let { latest ->
                        YouTubeApiClient.fetchVideoComments(session.accessToken, latest.videoId, 8)
                            .getOrDefault(emptyList())
                    }.orEmpty()
                    store.saveSession(session.copy(accountId = ch.channelId, accountLabel = ch.title))
                    _state.update { st ->
                        st.copy(
                            youtube = st.youtube.copy(
                                authorizedLocally = true,
                                loading = false,
                                channel = ch,
                                videos = videos,
                                comments = comments,
                                grantedScopes = session.grantedScopes,
                                lastError = null,
                            ),
                        )
                    }
                    ownerRepo.upsertSocialConnection(
                        currentUserId,
                        SocialConnectionRecord(
                            id = SocialPlatform.YOUTUBE.name,
                            userId = currentUserId,
                            platform = SocialPlatform.YOUTUBE.name,
                            connectionStatus = SocialConnectionStatus.CONNECTED.name,
                            accountLabel = ch.title.ifBlank { ch.customUrl }.take(120),
                            requiredPermissions = required,
                            grantedPermissions = grantedShort,
                            missingPermissions = missing,
                            lastError = "",
                            lastCheckedAtLabel = now,
                        ),
                    )
                    repo.addAuditLog(currentUserId, "YOUTUBE_CONNECTED", "SOCIAL", "OK", ch.title.take(100))
                    onToast("تم ربط قناة YouTube بنجاح: ${ch.title}")
                },
                onFailure = { err ->
                    val errMsg = err.message ?: "تعذر قراءة بيانات قناة YouTube."
                    _state.update { st ->
                        st.copy(youtube = st.youtube.copy(loading = false, channel = null, videos = emptyList(), comments = emptyList(), lastError = errMsg))
                    }
                    ownerRepo.upsertSocialConnection(
                        currentUserId,
                        SocialConnectionRecord(
                            id = SocialPlatform.YOUTUBE.name,
                            userId = currentUserId,
                            platform = SocialPlatform.YOUTUBE.name,
                            connectionStatus = SocialConnectionStatus.ERROR.name,
                            accountLabel = session.accountLabel,
                            requiredPermissions = required,
                            grantedPermissions = grantedShort,
                            missingPermissions = missing,
                            lastError = errMsg,
                            lastCheckedAtLabel = now,
                        ),
                    )
                    repo.addAuditLog(currentUserId, "YOUTUBE_ERROR", "SOCIAL", "WARN", errMsg.take(180))
                    onToast(errMsg)
                },
            )
        }
    }

    fun uploadYouTubeVideo(
        context: Context,
        videoUri: Uri,
        title: String,
        description: String,
        privacyStatus: String,
        ownerApproved: Boolean,
    ) {
        if (!isOwnerProvider()) return
        if (!ownerApproved) {
            onToast("يجب تأكيد موافقة الصانع قبل رفع الفيديو إلى YouTube.")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.SOCIAL_MEDIA, serviceControlsProvider())
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        val session = SecureTokenStore(context).readSession(SocialPlatform.YOUTUBE)
        if (session == null || session.isExpired()) {
            onToast("أعد ربط حساب YouTube أولاً (انتهت صلاحية الجلسة).")
            return
        }
        scope.launch {
            _state.update { st ->
                st.copy(youtube = st.youtube.copy(uploading = true, uploadProgressPct = 0, lastError = null, lastUploadResult = null))
            }
            YouTubeApiClient.uploadVideoResumable(
                context = context,
                accessToken = session.accessToken,
                videoUri = videoUri,
                title = title,
                description = description,
                privacyStatus = privacyStatus,
                onProgress = { pct -> _state.update { st -> st.copy(youtube = st.youtube.copy(uploadProgressPct = pct)) } },
            ).fold(
                onSuccess = { uploaded ->
                    _state.update { st ->
                        st.copy(youtube = st.youtube.copy(uploading = false, uploadProgressPct = 100, lastUploadResult = uploaded))
                    }
                    repo.addAuditLog(currentUserId, "YOUTUBE_UPLOAD", "SOCIAL", "OK", "${uploaded.title} (${uploaded.privacyStatus}) -> ${uploaded.videoId}")
                    onToast("تم رفع الفيديو إلى YouTube: ${uploaded.title}")
                    refreshYouTube(context)
                },
                onFailure = { err ->
                    val errMsg = err.message ?: "فشل رفع الفيديو إلى YouTube."
                    _state.update { st -> st.copy(youtube = st.youtube.copy(uploading = false, lastError = errMsg)) }
                    repo.addAuditLog(currentUserId, "YOUTUBE_UPLOAD_FAILED", "SOCIAL", "WARN", errMsg.take(180))
                    onToast(errMsg)
                },
            )
        }
    }

    fun startBrokerOAuth(context: Context, platform: SocialPlatform, onOpenAuthorizeUrl: (String) -> Unit) {
        if (!isOwnerProvider()) return
        val brokerUrl = SecureTokenStore(context).getBrokerBaseUrl()
        if (brokerUrl.isBlank()) {
            onToast("أضف رابط خادم Cloudflare Worker OAuth Broker أولاً.")
            return
        }
        scope.launch {
            _state.update { it.copy(brokerBusyPlatform = platform) }
            try {
                val idToken = fetchIdToken() ?: return@launch
                SocialBrokerClient.initOAuth(brokerUrl, idToken, platform)
                    .onSuccess { authUrl ->
                        repo.addAuditLog(currentUserId, "BROKER_OAUTH_INIT_${platform.name}", "SOCIAL", "OK", "بدء التفويض الرسمي.")
                        onOpenAuthorizeUrl(authUrl)
                    }
                    .onFailure { err -> setBrokerError(platform, err.message ?: "تعذر بدء ربط ${platform.labelAr}.") }
            } finally {
                _state.update { it.copy(brokerBusyPlatform = null) }
            }
        }
    }

    fun fetchBrokerDetails(context: Context, platform: SocialPlatform) {
        if (!isOwnerProvider()) return
        val brokerUrl = SecureTokenStore(context).getBrokerBaseUrl()
        if (brokerUrl.isBlank()) {
            onToast("خادم OAuth Broker غير مهيأ بعد.")
            return
        }
        scope.launch {
            _state.update { it.copy(brokerBusyPlatform = platform) }
            try {
                val idToken = fetchIdToken() ?: return@launch
                SocialBrokerClient.getStatus(brokerUrl, idToken, platform).onSuccess { st ->
                    _state.update { ui ->
                        ui.copy(
                            availableAccounts = ui.availableAccounts + (platform to st.availableAccounts),
                            selectedAccountIds = if (st.accountId.isNotBlank()) {
                                ui.selectedAccountIds + (platform to st.accountId)
                            } else {
                                ui.selectedAccountIds - platform
                            },
                        )
                    }
                }
                SocialBrokerClient.getInsights(brokerUrl, idToken, platform)
                    .onSuccess { insights ->
                        _state.update { ui ->
                            ui.copy(insightsByPlatform = ui.insightsByPlatform + (platform to insights), brokerErrors = ui.brokerErrors - platform)
                        }
                    }
                    .onFailure { err -> setBrokerError(platform, err.message ?: "تعذر جلب إحصائيات ${platform.labelAr}.") }
                if (platform != SocialPlatform.TIKTOK) {
                    SocialBrokerClient.getComments(brokerUrl, idToken, platform).onSuccess { list ->
                        _state.update { ui -> ui.copy(commentsByPlatform = ui.commentsByPlatform + (platform to list)) }
                    }
                }
                SocialBrokerClient.getLogs(brokerUrl, idToken, platform).onSuccess { logs ->
                    _state.update { ui -> ui.copy(logsByPlatform = ui.logsByPlatform + (platform to logs)) }
                }
            } finally {
                _state.update { it.copy(brokerBusyPlatform = null) }
            }
        }
    }

    fun selectBrokerAccount(context: Context, platform: SocialPlatform, accountId: String) {
        if (!isOwnerProvider()) return
        val brokerUrl = SecureTokenStore(context).getBrokerBaseUrl()
        if (brokerUrl.isBlank()) return
        scope.launch {
            _state.update { it.copy(brokerBusyPlatform = platform) }
            try {
                val idToken = fetchIdToken() ?: return@launch
                SocialBrokerClient.selectAccount(brokerUrl, idToken, platform, accountId)
                    .onSuccess { selected ->
                        _state.update { ui ->
                            ui.copy(selectedAccountIds = ui.selectedAccountIds + (platform to selected.accountId))
                        }
                        onToast("تم التبديل إلى الحساب: ${selected.label}")
                        onCheckPlatform(context, platform)
                        fetchBrokerDetails(context, platform)
                    }
                    .onFailure { err -> setBrokerError(platform, err.message ?: "تعذر تبديل الحساب.") }
            } finally {
                _state.update { it.copy(brokerBusyPlatform = null) }
            }
        }
    }

    fun publishViaBroker(context: Context, platform: SocialPlatform, request: BrokerPublishRequest, ownerApproved: Boolean) {
        if (!isOwnerProvider()) return
        if (!ownerApproved) {
            onToast("موافقة الصانع الصريحة مطلوبة قبل النشر.")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.SOCIAL_MEDIA, serviceControlsProvider())
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        val brokerUrl = SecureTokenStore(context).getBrokerBaseUrl()
        if (brokerUrl.isBlank()) {
            onToast("أضف رابط خادم OAuth Broker أولاً.")
            return
        }
        scope.launch {
            _state.update { it.copy(brokerBusyPlatform = platform) }
            try {
                val idToken = fetchIdToken() ?: return@launch
                SocialBrokerClient.publishPost(brokerUrl, idToken, platform, request, ownerApproved = true)
                    .onSuccess { pub ->
                        repo.addAuditLog(currentUserId, "SOCIAL_PUBLISH_${platform.name}", "SOCIAL", "OK", pub.postId.ifBlank { pub.statusText })
                        onToast("تم إرسال المنشور إلى ${platform.labelAr}: ${pub.statusText}")
                        SocialBrokerClient.getLogs(brokerUrl, idToken, platform).onSuccess { logs ->
                            _state.update { ui -> ui.copy(logsByPlatform = ui.logsByPlatform + (platform to logs)) }
                        }
                    }
                    .onFailure { err -> setBrokerError(platform, err.message ?: "فشل النشر على ${platform.labelAr}.") }
            } finally {
                _state.update { it.copy(brokerBusyPlatform = null) }
            }
        }
    }

    fun handleCallbackUri(context: Context, uri: Uri?) {
        if (uri == null || uri.scheme != "lammaai" || uri.host != "oauth") return
        val path = uri.path.orEmpty()
        if (path.isNotEmpty() && !path.startsWith("/callback")) return
        val rawPlat = uri.getQueryParameter("platform").orEmpty().uppercase()
        val status = uri.getQueryParameter("status").orEmpty().lowercase()
        val err = uri.getQueryParameter("error")
            .orEmpty()
            .replace(Regex("[\\r\\n\\t\\p{Cntrl}]"), " ")
            .trim()
            .take(180)
        val platform = SocialPlatform.entries.firstOrNull { it.name == rawPlat }
        if (platform != null && status == "connected") {
            onToast("اكتمل تفويض ${platform.labelAr}. جارٍ التحقق من الحالة والصلاحيات...")
            onCheckPlatform(context, platform)
            if (platform in setOf(SocialPlatform.FACEBOOK, SocialPlatform.INSTAGRAM, SocialPlatform.TIKTOK)) {
                fetchBrokerDetails(context, platform)
            }
        } else if (err.isNotBlank()) {
            onToast("لم يكتمل ربط ${platform?.labelAr ?: "المنصة"}: $err")
        }
    }

    fun disconnectAndRevoke(platform: SocialPlatform, context: Context? = null) {
        if (!isOwnerProvider()) return
        scope.launch {
            var revokeNote = "تم فصل السجل بطلب الصانع."
            if (context != null) {
                val store = SecureTokenStore(context)
                if (platform == SocialPlatform.YOUTUBE) {
                    val existing = store.readSession(SocialPlatform.YOUTUBE)
                    if (existing != null) {
                        YouTubeApiClient.revokeToken(existing.accessToken)
                            .onSuccess { revokeNote = "تم سحب تفويض YouTube من Google وحذف الرمز المشفر محلياً." }
                            .onFailure { err -> revokeNote = "حُذف الرمز محلياً. تنبيه السحب: ${err.message}" }
                    }
                    store.clearSession(SocialPlatform.YOUTUBE)
                    _state.update { it.copy(youtube = YouTubeAccountUiState()) }
                } else if (platform in setOf(SocialPlatform.FACEBOOK, SocialPlatform.INSTAGRAM, SocialPlatform.TIKTOK)) {
                    val brokerUrl = store.getBrokerBaseUrl()
                    if (brokerUrl.isNotBlank()) {
                        val idToken = runCatching { Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty() }.getOrDefault("")
                        if (idToken.isNotBlank()) {
                            SocialBrokerClient.revokePlatform(brokerUrl, idToken, platform)
                                .onSuccess { revokeNote = "تم سحب التفويض من ${platform.labelAr} عبر خادم OAuth Broker." }
                                .onFailure { err -> revokeNote = "فُصل السجل محلياً. تنبيه: ${err.message}" }
                        }
                    }
                    _state.update { st ->
                        st.copy(
                            availableAccounts = st.availableAccounts - platform,
                            selectedAccountIds = st.selectedAccountIds - platform,
                            insightsByPlatform = st.insightsByPlatform - platform,
                            commentsByPlatform = st.commentsByPlatform - platform,
                            brokerErrors = st.brokerErrors - platform,
                        )
                    }
                }
            }
            val required = SystemDiagnostics.requiredPermissionsFor(platform)
            val cleared = SocialConnectionRecord(
                id = platform.name,
                userId = currentUserId,
                platform = platform.name,
                connectionStatus = SocialConnectionStatus.DISCONNECTED.name,
                accountLabel = "",
                requiredPermissions = required,
                grantedPermissions = emptyList(),
                missingPermissions = required,
                lastError = revokeNote,
                lastCheckedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
            )
            ownerRepo.upsertSocialConnection(currentUserId, cleared).onSuccess {
                repo.addAuditLog(currentUserId, "SOCIAL_DISCONNECT_${platform.name}", "SOCIAL", "OK", revokeNote.take(180))
                onToast("تم فصل حساب ${platform.labelAr}: $revokeNote")
            }
        }
    }

    private suspend fun fetchIdToken(): String? {
        val token = Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
        if (token.isBlank()) {
            onToast("تعذر التحقق من جلسة Google للصانع.")
            return null
        }
        return token
    }

    private fun setBrokerError(platform: SocialPlatform, message: String) {
        _state.update { it.copy(brokerErrors = it.brokerErrors + (platform to message)) }
        onToast(message)
    }
}
