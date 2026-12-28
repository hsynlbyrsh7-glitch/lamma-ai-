package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BrokerPublishRequest
import com.example.data.SocialConnectionRecord
import com.example.data.SocialPlatform
import com.example.data.YouTubeApiClient
import com.example.ui.SocialOAuthUiState
import androidx.compose.material.icons.filled.Person
import com.example.ui.components.LammaGradientCtaButton
import com.example.ui.components.LammaScreenTopBar
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

@Composable
fun SocialPermissionsScreen(
    isOwner: Boolean,
    isBusy: Boolean,
    connections: List<SocialConnectionRecord>,
    oauthState: SocialOAuthUiState = SocialOAuthUiState(),
    onBack: () -> Unit,
    onHydrateOAuth: () -> Unit = {},
    onYouTubeAuthorized: (String, List<String>) -> Unit = { _, _ -> },
    onYouTubeAuthError: (String) -> Unit = {},
    onRefreshYouTube: () -> Unit = {},
    onUploadYouTubeVideo: (Uri, String, String, String) -> Unit = { _, _, _, _ -> },
    onSaveBrokerUrl: (String) -> Unit = {},
    onClearBrokerUrl: () -> Unit = {},
    onStartBrokerOAuth: (SocialPlatform, (String) -> Unit) -> Unit = { _, _ -> },
    onFetchBrokerInsights: (SocialPlatform) -> Unit = {},
    onSelectBrokerAccount: (SocialPlatform, String) -> Unit = { _, _ -> },
    onPublishViaBroker: (SocialPlatform, BrokerPublishRequest) -> Unit = { _, _ -> },
    onCheckPlatform: (SocialPlatform) -> Unit,
    onCheckAll: () -> Unit,
    onDisconnect: (SocialPlatform) -> Unit,
) {
    if (!isOwner) {
        OwnerOnlyDeniedView(onBack)
        return
    }

    val context = LocalContext.current
    var brokerDraft by remember(oauthState.brokerBaseUrl) { mutableStateOf(oauthState.brokerBaseUrl) }
    var showYouTubeUploadDialog by remember { mutableStateOf(false) }
    var publishDialogPlatform by remember { mutableStateOf<SocialPlatform?>(null) }
    var disconnectDialogPlatform by remember { mutableStateOf<SocialPlatform?>(null) }

    val byPlatform = remember(connections) {
        connections.associateBy { SocialPlatform.fromRaw(it.platform) }
    }

    LaunchedEffect(Unit) {
        onHydrateOAuth()
    }

    // Native Google AuthorizationClient launcher (zero client_secret inside APK)
    val youtubeAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            runCatching {
                val authResult = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data!!)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    onYouTubeAuthorized(token, authResult.grantedScopes)
                } else {
                    onYouTubeAuthError("لم يُرجع Google رمز وصول لـ YouTube.")
                }
            }.onFailure { err ->
                onYouTubeAuthError("تعذر إتمام تفويض YouTube: ${err.localizedMessage ?: "خطأ غير معروف"}")
            }
        } else {
            onYouTubeAuthError("تم إلغاء تفويض YouTube.")
        }
    }

    fun launchYouTubeOAuth() {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(
                listOf(
                    Scope(YouTubeApiClient.SCOPE_YOUTUBE_READONLY),
                    Scope(YouTubeApiClient.SCOPE_YOUTUBE_UPLOAD),
                ),
            )
            .build()
        Identity.getAuthorizationClient(context)
            .authorize(request)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val pendingIntent = authResult.pendingIntent
                    if (pendingIntent != null) {
                        youtubeAuthLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    } else {
                        onYouTubeAuthError("تعذر فتح شاشة موافقة Google.")
                    }
                } else {
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        onYouTubeAuthorized(token, authResult.grantedScopes)
                    } else {
                        onYouTubeAuthError("لم يتم منح رمز وصول YouTube.")
                    }
                }
            }
            .addOnFailureListener { err ->
                onYouTubeAuthError("تعذر بدء تفويض YouTube: ${err.localizedMessage ?: "تحقق من إعداد Google Cloud"}")
            }
    }

    fun openExternalHttpsUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            onYouTubeAuthError("تعذر فتح المتصفح لإتمام التفويض.")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            LammaScreenTopBar(
                title = "حساباتي المتصلة",
                subtitle = "إدارة حساباتك على المنصات المختلفة",
                trailingIcon = Icons.Filled.Person,
                onBack = onBack,
                backTestTag = "social_perms_back",
            )
        }

        // Security overview & glowing gradient check-all button
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.55f), cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                        Text("حماية الحسابات", style = MaterialTheme.typography.labelLarge.copy(color = LammaSoftLavender, fontWeight = FontWeight.Bold))
                    }
                    Text(
                        "لا يخزن التطبيق كلمات المرور أو أسرار OAuth داخل APK. رموز YouTube تُحفظ مشفرة عبر Android Keystore (AES-GCM)، بينما تتصل منصات Facebook وInstagram وTikTok عبر خادم OAuth Broker الخاص بك.",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                    )
                    LammaGradientCtaButton(
                        text = if (isBusy) "جارٍ فحص الحسابات..." else "فحص اتصال جميع الحسابات",
                        icon = Icons.Filled.Refresh,
                        enabled = !isBusy,
                        onClick = onCheckAll,
                        modifier = Modifier.testTag("social_check_all_button"),
                    )
                }
            }
        }

        // 1) Primary YouTube Native OAuth Card
        item {
            YouTubeAccountCard(
                record = byPlatform[SocialPlatform.YOUTUBE],
                ytState = oauthState.youtube,
                onConnect = { launchYouTubeOAuth() },
                onRefresh = onRefreshYouTube,
                onOpenUpload = { showYouTubeUploadDialog = true },
                onOpenDisconnect = { disconnectDialogPlatform = SocialPlatform.YOUTUBE },
            )
        }

        // 2) Cloudflare Workers OAuth Broker Config Card (Facebook / Instagram / TikTok)
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.CloudQueue, contentDescription = null, tint = LammaNeonPurple, modifier = Modifier.size(20.dp))
                        Text(
                            "خادم OAuth Broker (Facebook / Instagram / TikTok)",
                            style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        )
                    }
                    Text(
                        if (oauthState.brokerBaseUrl.isBlank()) {
                            "الحالة: غير مهيأ بعد — مشروع Cloudflare Workers جاهز محلياً في مجلد oauth-broker/ ولم يُنشر بعد."
                        } else {
                            "الخادم المحفوظ: ${oauthState.brokerBaseUrl}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (oauthState.brokerBaseUrl.isBlank()) LammaWarningAmber else LammaSuccessNeon,
                        ),
                    )
                    OutlinedTextField(
                        value = brokerDraft,
                        onValueChange = { brokerDraft = it },
                        label = { Text("رابط خادم HTTPS (مثال: https://lamma-oauth.workers.dev)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("broker_url_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveBrokerUrl(brokerDraft) },
                            colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("broker_save_button"),
                        ) { Text("حفظ رابط الخادم", fontWeight = FontWeight.Bold) }
                        if (oauthState.brokerBaseUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    brokerDraft = ""
                                    onClearBrokerUrl()
                                },
                                modifier = Modifier.height(48.dp).testTag("broker_clear_button"),
                            ) { Text("مسح", color = LammaErrorNeon) }
                        }
                    }
                }
            }
        }

        // 3) Facebook, Instagram, TikTok cards
        items(listOf(SocialPlatform.FACEBOOK, SocialPlatform.INSTAGRAM, SocialPlatform.TIKTOK)) { platform ->
            BrokerPlatformCard(
                platform = platform,
                record = byPlatform[platform],
                brokerConfigured = oauthState.brokerBaseUrl.isNotBlank(),
                isBrokerBusy = oauthState.brokerBusyPlatform == platform,
                availableAccounts = oauthState.availableAccounts[platform].orEmpty(),
                selectedAccountId = oauthState.selectedAccountIds[platform],
                insights = oauthState.insightsByPlatform[platform],
                comments = oauthState.commentsByPlatform[platform].orEmpty(),
                logs = oauthState.logsByPlatform[platform].orEmpty(),
                brokerError = oauthState.brokerErrors[platform],
                onConnect = { onStartBrokerOAuth(platform) { url -> openExternalHttpsUrl(url) } },
                onCheck = { onCheckPlatform(platform) },
                onFetchInsights = { onFetchBrokerInsights(platform) },
                onSelectAccount = { accId -> onSelectBrokerAccount(platform, accId) },
                onOpenPublish = { publishDialogPlatform = platform },
                onOpenDisconnect = { disconnectDialogPlatform = platform },
            )
        }

        // 4) Telegram & X honest status cards (no fake buttons)
        item {
            val tgRec = byPlatform[SocialPlatform.TELEGRAM]
            NeonGlassCard(borderColor = LammaTextMuted.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Telegram • ${tgRec?.statusEnum?.labelAr ?: "يحتاج إعداداً خارجياً"}", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text(
                        "يتطلب Bot Token محفوظاً على خادم آمن (يُمنع تخزين الرمز داخل الهاتف).",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                    )
                    OutlinedButton(
                        onClick = { onCheckPlatform(SocialPlatform.TELEGRAM) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("social_test_telegram"),
                    ) { Text("فحص توفر خادم Telegram", color = LammaSoftLavender) }
                }
            }
        }
        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("X (Twitter) • خارج النطاق الحالي", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text(
                        "غير متصل — يحتاج X API v2 OAuth 2.0 وتحديث قواعد Firestore بموافقتك.",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }

    if (showYouTubeUploadDialog) {
        YouTubeUploadApprovalDialog(
            onDismiss = { showYouTubeUploadDialog = false },
            onApproveUpload = { uri, title, desc, privacy ->
                showYouTubeUploadDialog = false
                onUploadYouTubeVideo(uri, title, desc, privacy)
            },
        )
    }

    publishDialogPlatform?.let { plat ->
        BrokerPublishApprovalDialog(
            platform = plat,
            onDismiss = { publishDialogPlatform = null },
            onApprovePublish = { req ->
                publishDialogPlatform = null
                onPublishViaBroker(plat, req)
            },
        )
    }

    disconnectDialogPlatform?.let { plat ->
        DisconnectConfirmDialog(
            platform = plat,
            onDismiss = { disconnectDialogPlatform = null },
            onConfirmDisconnect = {
                disconnectDialogPlatform = null
                onDisconnect(plat)
            },
        )
    }
}

@Composable
internal fun OwnerOnlyDeniedView(onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Security, contentDescription = null, tint = LammaErrorNeon, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text("متاح للصانع المعتمد فقط", style = MaterialTheme.typography.titleLarge.copy(color = LammaErrorNeon))
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onBack, modifier = Modifier.height(48.dp)) {
            Text("رجوع")
        }
    }
}
