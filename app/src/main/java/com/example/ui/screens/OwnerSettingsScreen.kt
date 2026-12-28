package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.data.AppCheckDebugTokenSource
import com.example.data.AppCheckDiagnosticState
import com.example.data.AppCheckProviderMode
import com.example.data.DialectMode
import com.example.data.readAppCheckDebugSecretForOwnerCopy
import com.example.ui.AppTab
import com.example.ui.components.NeonCommandModuleCard
import com.example.ui.components.NeonGlassCard
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import com.example.data.AdminStatus
import com.example.ui.components.CreatorVerifiedBadge
import com.example.ui.components.NeonPillBadge
import com.example.R
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaVoidBlack
import com.example.ui.theme.LammaWarningAmber

@Composable
fun OwnerSettingsScreen(
    displayName: String,
    email: String?,
    photoUrl: String?,
    isOwner: Boolean,
    dialectMode: DialectMode,
    voiceEnabled: Boolean,
    memoryCount: Int,
    appCheckState: AppCheckDiagnosticState,
    isProbingAppCheck: Boolean,
    onProbeAppCheck: () -> Unit,
    onSelectDialect: (DialectMode) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onOpenTab: (AppTab) -> Unit,
    onSaveBackupNow: () -> Unit,
    onSignOut: () -> Unit,
    onShowMessage: (String) -> Unit,
    adminStatus: AdminStatus = AdminStatus(isOwner = isOwner, checked = true),
    currentUserUid: String = "",
    onRefreshAdminStatus: () -> Unit = {},
    authTokenVerified: Boolean = true,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(30.dp))
                Column {
                    Text("إعدادات الصانع والأمان", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text("تخصيص النظام، الصلاحيات، النسخ الاحتياطي، وحساب Google.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        // «هلا» Section — Purple & Void-Black Neon Welcome Card
        item {
            var halaGreeted by remember { mutableStateOf(false) }
            val halaGreetingFeedback = stringResource(R.string.settings_hala_greet_feedback)
            NeonGlassCard(
                borderColor = LammaMagentaGlow.copy(alpha = 0.78f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_hala_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    LammaDeepPurpleContainer.copy(alpha = 0.92f),
                                    LammaDeepObsidian.copy(alpha = 0.96f),
                                    LammaVoidBlack.copy(alpha = 0.98f),
                                ),
                            ),
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            LammaMagentaGlow.copy(alpha = 0.42f),
                                            LammaNeonPurple.copy(alpha = 0.16f),
                                        ),
                                    ),
                                )
                                .border(1.5.dp, LammaMagentaGlow.copy(alpha = 0.85f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = stringResource(R.string.cd_settings_hala_icon),
                                tint = LammaSoftLavender,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_hala_title),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = LammaTextPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                modifier = Modifier.testTag("settings_hala_title"),
                            )
                            Text(
                                text = stringResource(R.string.settings_hala_subtitle),
                                style = MaterialTheme.typography.bodySmall.copy(color = LammaSoftLavender),
                            )
                        }
                        NeonPillBadge(
                            text = stringResource(R.string.settings_hala_badge),
                            icon = Icons.Filled.Check,
                            accent = LammaMagentaGlow,
                        )
                    }

                    Text(
                        text = stringResource(R.string.settings_hala_body),
                        style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextSecondary),
                    )

                    AnimatedVisibility(visible = halaGreeted) {
                        NeonPillBadge(
                            text = stringResource(R.string.settings_hala_greet_chip),
                            icon = Icons.Filled.AutoAwesome,
                            accent = LammaSuccessNeon,
                            modifier = Modifier.testTag("settings_hala_greet_chip"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                halaGreeted = true
                                onShowMessage(halaGreetingFeedback)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LammaNeonPurple.copy(alpha = 0.34f),
                                contentColor = LammaTextPrimary,
                            ),
                            border = BorderStroke(1.dp, LammaMagentaGlow.copy(alpha = 0.8f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_hala_greet_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = LammaMagentaGlow,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_hala_greet_button),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }

                        OutlinedButton(
                            onClick = { onOpenTab(AppTab.CHAT) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_hala_open_chat_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ChatBubbleOutline,
                                contentDescription = null,
                                tint = LammaSoftLavender,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_hala_open_chat_button),
                                color = LammaSoftLavender,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Account & Owner Verification Card (shows real Firestore status & errors honestly)
        item {
            val effectiveOwner = adminStatus.isOwner
            val hasError = !adminStatus.error.isNullOrBlank()
            val ownerAccent = when {
                effectiveOwner -> LammaNeonPurple
                hasError -> LammaErrorNeon
                !adminStatus.checked || adminStatus.isRefreshing -> LammaCyanPulse
                else -> LammaWarningAmber
            }
            val ownerBadgeText = when {
                effectiveOwner && adminStatus.role.isNotBlank() ->
                    "صانع ✓ توثيق • ${adminStatus.role}"
                effectiveOwner ->
                    "صانع ✓ توثيق • admins/{uid}"
                !adminStatus.checked || adminStatus.isRefreshing ->
                    "جاري التحقق من admins/{uid}..."
                hasError ->
                    "فشل التحقق (${adminStatus.errorCode ?: "ERROR"})"
                adminStatus.fromCache ->
                    "رد Cache غير مؤكد — أعد الفحص"
                else ->
                    "غير موجود على الخادم • admins/{uid}"
            }
            val readSourceLabel = when {
                !adminStatus.checked || adminStatus.isRefreshing -> "جاري القراءة..."
                hasError -> "فشلت القراءة من Firestore"
                adminStatus.fromCache -> "ذاكرة محلية مؤقتة (Cache)"
                else -> "خادم Firestore المباشر (Server)"
            }
            NeonGlassCard(
                borderColor = ownerAccent.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth().testTag("settings_owner_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, LammaMagentaGlow, CircleShape),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(LammaNeonPurple.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(34.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(displayName, style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                            if (!email.isNullOrBlank()) {
                                Text(email, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted))
                            }
                            if (effectiveOwner) {
                                val roleSuffix = if (adminStatus.role.isNotBlank()) " • ${adminStatus.role}" else " • admins/{uid}"
                                CreatorVerifiedBadge(
                                    suffixText = roleSuffix,
                                    modifier = Modifier.testTag("settings_creator_verified_badge"),
                                )
                            } else {
                                NeonPillBadge(
                                    text = ownerBadgeText,
                                    icon = Icons.Filled.Security,
                                    accent = ownerAccent,
                                )
                            }
                        }
                    }

                    // Honest Firestore owner-check telemetry (databaseId, path, source, timestamp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .background(LammaSurfaceDark.copy(alpha = 0.7f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "جلسة Firebase Auth: " + when {
                                currentUserUid.isBlank() -> "غير موثقة (currentUser = null)"
                                authTokenVerified -> "موثقة • ID Token جاهز"
                                else -> "مستعادة محلياً • بانتظار تجديد ID Token"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = when {
                                    currentUserUid.isBlank() -> LammaErrorNeon
                                    authTokenVerified -> LammaSuccessNeon
                                    else -> LammaWarningAmber
                                }
                            ),
                            modifier = Modifier.testTag("settings_auth_session_status"),
                        )
                        if (adminStatus.databaseId.isNotBlank()) {
                            Text(
                                "قاعدة البيانات: ${adminStatus.databaseId}",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse),
                            )
                        }
                        if (adminStatus.documentPath.isNotBlank()) {
                            Text(
                                "المسار المفحوص: ${adminStatus.documentPath}",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                            )
                        }
                        Text(
                            "مصدر النتيجة: $readSourceLabel" + if (adminStatus.checkedAtLabel.isNotBlank()) " • ${adminStatus.checkedAtLabel}" else "",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                        )
                        if (hasError) {
                            Text(
                                "الخطأ الفعلي من Firestore: ${adminStatus.error.orEmpty()}",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.testTag("settings_owner_error_text"),
                            )
                        } else if (!effectiveOwner && adminStatus.checked && !adminStatus.isRefreshing) {
                            Text(
                                adminStatus.denialMessageAr(),
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber),
                            )
                        }
                    }

                    // Temporary read-only server diagnostic block (exact runtime values)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LammaSurfaceDark.copy(alpha = 0.92f))
                            .border(1.dp, LammaCyanPulse.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .testTag("settings_owner_diagnostic_box"),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            "تشخيص مؤقت للقراءة فقط (خادم Firestore):",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold),
                        )
                        Text(
                            "projectId: ${adminStatus.projectId.ifBlank { "<empty>" }}",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextPrimary),
                            modifier = Modifier.testTag("diag_project_id"),
                        )
                        Text(
                            "databaseId: ${adminStatus.databaseId.ifBlank { "<empty>" }}",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextPrimary),
                            modifier = Modifier.testTag("diag_database_id"),
                        )
                        val shownUid = if (adminStatus.checked) {
                            adminStatus.runtimeUid.ifBlank { "<null>" }
                        } else {
                            adminStatus.runtimeUid.ifBlank { currentUserUid.ifBlank { "<null>" } }
                        }
                        Text(
                            "currentUser.uid: $shownUid",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextPrimary),
                            modifier = Modifier.testTag("diag_current_uid"),
                        )
                        Text(
                            "fullReadPath: ${adminStatus.fullReadPath.ifBlank { adminStatus.documentPath.ifBlank { "<unknown>" } }}",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                            modifier = Modifier.testTag("diag_full_path"),
                        )
                        Text(
                            "snap.exists(): ${adminStatus.snapExists?.toString() ?: "<not_read>"} (fromCache=${adminStatus.fromCache})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = when (adminStatus.snapExists) {
                                    true -> LammaSuccessNeon
                                    false -> LammaWarningAmber
                                    null -> LammaTextSecondary
                                }
                            ),
                            modifier = Modifier.testTag("diag_snap_exists"),
                        )
                        if (adminStatus.snapExists == true) {
                            Text(
                                "عدد الحقول: ${adminStatus.fieldCount ?: 0} • الأسماء: ${if (adminStatus.fieldNames.isEmpty()) "<none>" else adminStatus.fieldNames.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon),
                                modifier = Modifier.testTag("diag_fields"),
                            )
                        } else {
                            Text(
                                "عدد الحقول: غير متاح • الأسماء: غير متاح",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                                modifier = Modifier.testTag("diag_fields"),
                            )
                        }
                        Text(
                            "الخطأ الأصلي والرمز: ${adminStatus.errorCode ?: "<none>"} | ${adminStatus.rawFirebaseError ?: "<none>"}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (!adminStatus.rawFirebaseError.isNullOrBlank() || !adminStatus.errorCode.isNullOrBlank()) LammaErrorNeon else LammaTextSecondary
                            ),
                            modifier = Modifier.testTag("diag_raw_error"),
                        )
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("lamma_owner_diagnostic", adminStatus.buildDiagnosticReport()))
                                onShowMessage("تم نسخ تقرير التشخيص الكامل.")
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).padding(top = 4.dp).testTag("settings_copy_diagnostic_button"),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ التشخيص", modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                            Spacer(Modifier.width(6.dp))
                            Text("نسخ تقرير التشخيص الكامل", color = LammaCyanPulse, maxLines = 1)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRefreshAdminStatus,
                            enabled = !adminStatus.isRefreshing,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_refresh_owner_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp), tint = LammaCyanPulse)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (adminStatus.isRefreshing) "جاري الفحص..." else "إعادة فحص الصانع",
                                color = LammaCyanPulse,
                                maxLines = 1,
                            )
                        }
                        if (currentUserUid.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("lamma_uid", currentUserUid))
                                    onShowMessage("تم نسخ UID الخاص بالحساب الحالي للمقارنة في Firebase Console.")
                                },
                                modifier = Modifier.height(48.dp).testTag("settings_copy_uid_button"),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ UID", modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                                Spacer(Modifier.width(4.dp))
                                Text("نسخ UID", color = LammaSoftLavender, maxLines = 1)
                            }
                        }
                    }

                    Text(
                        "تسجيل الدخول عبر Google فقط (Credential Manager). قاعدة البيانات المخصصة: LAMMA AI فقط — تطبيق LAMMA Marketplace معزول تماماً.",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            }
        }

        // App Protection (Firebase App Check) — placed prominently at the top of Owner Settings
        item {
            var tokenCopied by remember { mutableStateOf(false) }
            val hasStoredToken = appCheckState.debugTokenSource == AppCheckDebugTokenSource.INTENT_EXTRA ||
                appCheckState.debugTokenSource == AppCheckDebugTokenSource.LOCAL_STORE_ONLY
            val probeColor = when (appCheckState.lastTokenProbeOk) {
                true -> LammaSuccessNeon
                false -> LammaErrorNeon
                null -> if (appCheckState.providerMode == AppCheckProviderMode.ERROR) LammaErrorNeon else LammaWarningAmber
            }
            val registrationStatusText = when {
                appCheckState.lastTokenProbeOk == true -> "حالة تسجيل الرمز: مسجّل ومقبول في Firebase"
                appCheckState.lastTokenProbeOk == false && appCheckState.lastTokenProbeError.contains("403") ->
                    "حالة تسجيل الرمز: غير مسجّل أو مرفوض (403)"
                appCheckState.lastTokenProbeOk == false -> "حالة تسجيل الرمز: فشل التحقق — راجع السبب"
                appCheckState.providerMode == AppCheckProviderMode.RECAPTCHA ->
                    "حالة تسجيل الرمز: وضع Release (reCAPTCHA) — اضغط فحص للتحقق"
                appCheckState.debugTokenSource == AppCheckDebugTokenSource.INTENT_EXTRA ->
                    "حالة تسجيل الرمز: تم استلامه من بيئة الاختبار — اضغط فحص للتحقق"
                appCheckState.debugTokenSource == AppCheckDebugTokenSource.LOCAL_STORE_ONLY ->
                    "حالة تسجيل الرمز: موجود محلياً — اضغط فحص للتحقق من تسجيله"
                else -> "حالة تسجيل الرمز: غير متوفر بعد — اضغط «فحص App Check» أولاً"
            }
            NeonGlassCard(
                borderColor = probeColor.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth().testTag("settings_app_protection_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = probeColor, modifier = Modifier.size(22.dp))
                        Text(
                            "حماية التطبيق",
                            style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        )
                    }
                    Text(
                        "وضع Firebase App Check: ${appCheckState.providerMode.labelAr}",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                    )
                    NeonPillBadge(
                        text = registrationStatusText,
                        icon = if (appCheckState.lastTokenProbeOk == true) Icons.Filled.VerifiedUser else Icons.Filled.Security,
                        accent = probeColor,
                    )
                    if (appCheckState.lastInitError.isNotBlank()) {
                        Text(
                            "خطأ التهيئة: ${appCheckState.lastInitError}",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon),
                        )
                    }
                    if (appCheckState.lastTokenProbeError.isNotBlank()) {
                        Text(
                            appCheckState.lastTokenProbeError,
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon),
                        )
                    }
                    if (appCheckState.lastTokenProbeAtLabel.isNotBlank()) {
                        Text(
                            "آخر فحص: ${appCheckState.lastTokenProbeAtLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                        )
                    }
                    Button(
                        onClick = {
                            tokenCopied = false
                            onProbeAppCheck()
                        },
                        enabled = !isProbingAppCheck,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LammaNeonPurple.copy(alpha = 0.25f),
                            contentColor = LammaSoftLavender,
                        ),
                        border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_probe_appcheck_button"),
                    ) {
                        if (isProbingAppCheck) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = LammaSoftLavender)
                            Spacer(Modifier.width(8.dp))
                            Text("جارٍ الفحص...")
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("فحص App Check")
                        }
                    }
                    if (BuildConfig.DEBUG) {
                        OutlinedButton(
                            onClick = {
                                val secret = readAppCheckDebugSecretForOwnerCopy(context)
                                if (secret.isNullOrBlank()) {
                                    tokenCopied = false
                                    onShowMessage("لم ينشئ Firebase رمز Debug بعد. اضغط «فحص App Check» أولاً.")
                                } else {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", secret))
                                    tokenCopied = true
                                    onShowMessage("تم نسخ Debug Token إلى الحافظة دون عرضه على الشاشة.")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LammaCyanPulse.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_copy_appcheck_debug_token"),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp), tint = LammaCyanPulse)
                            Spacer(Modifier.width(8.dp))
                            Text("نسخ Debug Token", color = LammaCyanPulse)
                        }
                        if (tokenCopied) {
                            Text(
                                "تم نسخ الرمز بأمان إلى الحافظة وهو مخفي على الشاشة. أضفه في Firebase Console → App Check → Apps → com.aistudio.lammaai.qzkmrx → Manage debug tokens.",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon),
                            )
                        } else {
                            Text(
                                if (hasStoredToken) {
                                    "الرمز محفوظ محلياً ومخفي لأسباب أمنية — استخدم زر النسخ لإضافته في Firebase Console."
                                } else {
                                    "لا يُخزَّن أي رمز ثابت داخل APK. اضغط «فحص App Check» لتهيئة الرمز الرسمي ثم انسخه عند الحاجة."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                            )
                        }
                    }
                }
            }
        }

        // Dialect & Voice Preferences
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أسلوب الحديث واللهجة", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    DialectMode.entries.forEach { mode ->
                        val selected = dialectMode == mode
                        Surface(
                            onClick = { onSelectDialect(mode) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) LammaNeonPurple.copy(alpha = 0.18f) else LammaSurfaceDark,
                            border = BorderStroke(1.dp, if (selected) LammaNeonPurple else LammaNeonPurple.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    mode.labelAr,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = if (selected) LammaSoftLavender else LammaTextSecondary,
                                    ),
                                )
                                if (selected) Icon(Icons.Filled.Check, contentDescription = "مختار", tint = LammaNeonPurple)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("قراءة الردود صوتياً تلقائياً", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                            Text("استخدام محرك النطق المحلي (Android TTS)", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                        }
                        Switch(
                            checked = voiceEnabled,
                            onCheckedChange = onToggleVoice,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF140024),
                                checkedTrackColor = LammaNeonPurple,
                            ),
                        )
                    }
                }
            }
        }

        // Owner Advanced Control Shortcuts
        item {
            Text("إدارة الصانع المتقدمة", style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonCommandModuleCard(
                    titleAr = "عقل الصانع • OWNER BRAIN",
                    subtitleAr = "محرك التنفيذ الموحد (10 مراحل) وسجل التدقيق",
                    icon = Icons.Filled.AdminPanelSettings,
                    accent = LammaMagentaGlow,
                    tag = "settings_nav_owner_brain",
                    badgeText = if (isOwner) "مفعل" else "للصانع",
                    onClick = {
                        if (isOwner) onOpenTab(AppTab.OWNER_BRAIN)
                        else onShowMessage(adminStatus.denialMessageAr())
                    },
                )
                NeonCommandModuleCard(
                    titleAr = "مركز التحكم بالخدمات (11)",
                    subtitleAr = "تشغيل/إيقاف الخدمات وفحص الاتصال والأذونات",
                    icon = Icons.Filled.Tune,
                    accent = LammaCyanPulse,
                    tag = "settings_nav_services",
                    badgeText = if (isOwner) "مفعل" else "للصانع",
                    onClick = {
                        if (isOwner) onOpenTab(AppTab.OWNER_SERVICE_CENTER)
                        else onShowMessage(adminStatus.denialMessageAr())
                    },
                )
                NeonCommandModuleCard(
                    titleAr = "صلاحيات منصات التواصل",
                    subtitleAr = "FB • IG • TT • YT • TG • X (OAuth رسمي بدون كلمات مرور)",
                    icon = Icons.Filled.Share,
                    accent = LammaSuccessNeon,
                    tag = "settings_nav_social_perms",
                    badgeText = if (isOwner) "مفعل" else "للصانع",
                    onClick = {
                        if (isOwner) onOpenTab(AppTab.OWNER_SOCIAL_PERMS)
                        else onShowMessage(adminStatus.denialMessageAr())
                    },
                )
                NeonCommandModuleCard(
                    titleAr = "تقارير الأداء والأخطاء",
                    subtitleAr = "متابعة المهام المكتملة والفاشلة والتوصيات",
                    icon = Icons.Filled.Assessment,
                    accent = LammaNeonPurple,
                    tag = "settings_nav_reports",
                    badgeText = if (isOwner) "مفعل" else "للصانع",
                    onClick = {
                        if (isOwner) onOpenTab(AppTab.OWNER_REPORTS)
                        else onShowMessage(adminStatus.denialMessageAr())
                    },
                )
            }
        }

        // Memory & Safe Local Backup
        item {
            NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الذاكرة والنسخ الاحتياطي", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                    Text("عدد السجلات الحالية في LAMMA_BRAIN: $memoryCount", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onSaveBackupNow,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_backup_now"),
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp), tint = LammaSuccessNeon)
                            Spacer(Modifier.width(4.dp))
                            Text("نسخة احتياطية", color = LammaSuccessNeon)
                        }
                        OutlinedButton(
                            onClick = { onOpenTab(AppTab.MEMORY) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_open_memory"),
                        ) {
                            Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(18.dp), tint = LammaSoftLavender)
                            Spacer(Modifier.width(4.dp))
                            Text("إدارة الذاكرة", color = LammaSoftLavender)
                        }
                    }
                }
            }
        }

        // System Version & Honest Security Notes
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                        Text("معلومات الإصدار والأمان", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    }
                    Text("الإصدار: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    Text("Application ID: ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    Text("• خطة Firebase Spark (دون تفعيل Blaze أو خدمات مدفوعة).", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                    Text("• لا توجد مفاتيح سرية داخل APK، ولم يتم تعديل firestore.rules.", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                }
            }
        }

        // Sign Out
        item {
            Button(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LammaErrorNeon.copy(alpha = 0.18f),
                    contentColor = LammaErrorNeon,
                ),
                border = BorderStroke(1.dp, LammaErrorNeon.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("settings_sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("تسجيل الخروج بأمان", fontWeight = FontWeight.Bold, color = LammaErrorNeon)
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
