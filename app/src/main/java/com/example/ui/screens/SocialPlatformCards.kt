package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import coil.compose.AsyncImage
import com.example.data.BrokerCommentItem
import com.example.data.BrokerInsightsResult
import com.example.data.BrokerLogEntry
import com.example.data.ManagedAccountOption
import com.example.data.SocialConnectionRecord
import com.example.data.SocialConnectionStatus
import com.example.data.SocialPlatform
import com.example.data.SystemDiagnostics
import com.example.ui.YouTubeAccountUiState
import com.example.ui.components.LammaPlatformLogoBadge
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

/**
 * Extracted platform cards for SocialPermissionsScreen:
 * YouTube native OAuth card and Broker-backed FB/IG/TikTok cards with
 * multi-account selection chips, comments preview, and publishing/error log summary.
 */
@Composable
internal fun YouTubeAccountCard(
    record: SocialConnectionRecord?,
    ytState: YouTubeAccountUiState,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
    onOpenUpload: () -> Unit,
    onOpenDisconnect: () -> Unit,
) {
    val ch = ytState.channel
    val connected = ch != null
    val borderColor = when {
        connected -> LammaSuccessNeon
        !ytState.lastError.isNullOrBlank() -> LammaErrorNeon
        else -> LammaWarningAmber
    }
    val required = SystemDiagnostics.requiredPermissionsFor(SocialPlatform.YOUTUBE)
    val grantedShort = ytState.grantedScopes.map { it.substringAfterLast('/') }.distinct()

    NeonGlassCard(borderColor = borderColor.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LammaPlatformLogoBadge(platform = SocialPlatform.YOUTUBE, size = 44.dp)
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (connected) LammaSuccessNeon else borderColor.copy(alpha = 0.65f)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "YouTube • القناة الرسمية",
                        style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        when {
                            connected -> "متصل • ${ch?.title.orEmpty()}"
                            ytState.authorizedLocally -> "تم التفويض محلياً — جارٍ التحقق من YouTube Data API v3"
                            else -> "غير متصل — ربط مباشر عبر Google OAuth (بدون أسرار في APK)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(color = borderColor),
                    )
                }
                if (ch != null && ch.thumbnailUrl.startsWith("https://")) {
                    AsyncImage(
                        model = ch.thumbnailUrl,
                        contentDescription = ch.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(42.dp).clip(CircleShape),
                    )
                }
            }

            if (ch != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("المشتركون: ${ch.subscriberCount}", style = MaterialTheme.typography.labelMedium.copy(color = LammaCyanPulse))
                    Text("المشاهدات: ${ch.viewCount}", style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender))
                    Text("الفيديوهات: ${ch.videoCount}", style = MaterialTheme.typography.labelMedium.copy(color = LammaSuccessNeon))
                }
            }

            Text("الصلاحيات المطلوبة: ${required.joinToString("، ")}", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
            Text(
                "الصلاحيات الممنوحة: ${if (grantedShort.isEmpty()) "لم تُمنح بعد" else grantedShort.joinToString("، ")}",
                style = MaterialTheme.typography.bodySmall.copy(color = if (grantedShort.isEmpty()) LammaTextMuted else LammaSuccessNeon),
            )

            if (ytState.loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = LammaCyanPulse)
            }
            if (ytState.uploading) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("جارٍ رفع الفيديو... ${ytState.uploadProgressPct}%", style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
                    LinearProgressIndicator(
                        progress = { (ytState.uploadProgressPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = LammaSuccessNeon,
                    )
                }
            }
            ytState.lastUploadResult?.let { up ->
                Text(
                    "آخر رفع ناجح: ${up.title} (${up.privacyStatus}) • ${up.watchUrl}",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon),
                )
            }
            val displayError = ytState.lastError ?: record?.lastError?.takeIf { !connected && it.isNotBlank() }
            if (!displayError.isNullOrBlank()) {
                Text("الحالة / الخطأ: $displayError", style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon))
            }

            if (ytState.videos.isNotEmpty()) {
                Text("أحدث الفيديوهات (${ytState.videos.size}):", style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender, fontWeight = FontWeight.Bold))
                ytState.videos.take(4).forEach { v ->
                    Text(
                        "• ${v.title} — ${v.viewCount} مشاهدة • ${v.likeCount} إعجاب (${v.privacyStatus})",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            }

            if (ytState.comments.isNotEmpty()) {
                CommentsPreviewSection(ytState.comments)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onConnect,
                    enabled = !ytState.loading && !ytState.uploading,
                    colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("social_connect_youtube"),
                ) {
                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (connected) "تجديد التفويض" else "ربط YouTube", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = ytState.authorizedLocally && !ytState.loading,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("social_test_youtube"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp), tint = LammaCyanPulse)
                    Spacer(Modifier.width(4.dp))
                    Text("تحديث الإحصائيات", color = LammaCyanPulse)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenUpload,
                    enabled = connected && !ytState.uploading,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("youtube_open_upload_button"),
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp), tint = LammaSuccessNeon)
                    Spacer(Modifier.width(4.dp))
                    Text("رفع فيديو", color = if (connected) LammaSuccessNeon else LammaTextMuted)
                }
                OutlinedButton(
                    onClick = onOpenDisconnect,
                    enabled = connected || ytState.authorizedLocally,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("social_disconnect_youtube"),
                ) {
                    Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaErrorNeon)
                    Spacer(Modifier.width(4.dp))
                    Text("فصل وسحب", color = LammaErrorNeon)
                }
            }
        }
    }
}

@Composable
internal fun BrokerPlatformCard(
    platform: SocialPlatform,
    record: SocialConnectionRecord?,
    brokerConfigured: Boolean,
    isBrokerBusy: Boolean,
    availableAccounts: List<ManagedAccountOption>,
    selectedAccountId: String?,
    insights: BrokerInsightsResult?,
    comments: List<BrokerCommentItem>,
    logs: List<BrokerLogEntry>,
    brokerError: String?,
    onConnect: () -> Unit,
    onCheck: () -> Unit,
    onFetchInsights: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onOpenPublish: () -> Unit,
    onOpenDisconnect: () -> Unit,
) {
    val status = record?.statusEnum ?: SocialConnectionStatus.NEEDS_OAUTH_SETUP
    val connected = status == SocialConnectionStatus.CONNECTED
    val required = SystemDiagnostics.requiredPermissionsFor(platform)
    val granted = record?.grantedPermissions.orEmpty()
    val missing = required.filterNot { it in granted }

    val (statusColor, statusIcon) = when (status) {
        SocialConnectionStatus.CONNECTED -> LammaSuccessNeon to Icons.Filled.CheckCircle
        SocialConnectionStatus.ERROR -> LammaErrorNeon to Icons.Filled.ErrorOutline
        SocialConnectionStatus.NEEDS_OAUTH_SETUP -> LammaWarningAmber to Icons.Filled.WarningAmber
        else -> LammaTextMuted to Icons.Filled.Share
    }

    NeonGlassCard(borderColor = statusColor.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LammaPlatformLogoBadge(platform = platform, size = 44.dp)
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (connected) LammaSuccessNeon else statusColor.copy(alpha = 0.55f)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(platform.labelAr, style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text(
                        when {
                            !brokerConfigured -> "بانتظار نشر وربط خادم OAuth Broker"
                            connected && !record?.accountLabel.isNullOrBlank() -> "متصل • ${record?.accountLabel}"
                            else -> status.labelAr
                        },
                        style = MaterialTheme.typography.labelSmall.copy(color = statusColor),
                    )
                }
                if (isBrokerBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LammaCyanPulse)
            }

            if (platform == SocialPlatform.TIKTOK) {
                Text(
                    "ملاحظة رسمية: التطبيق غير المدقق يعمل بخصوصية SELF_ONLY (خاص) أو مسودة Inbox فقط حتى إكمال مراجعة TikTok.",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber),
                )
            } else if (platform == SocialPlatform.INSTAGRAM) {
                Text(
                    "ملاحظة رسمية: يتطلب حساب Instagram Business/Creator ورابط وسائط HTTPS عام (صورة أو Reels).",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber),
                )
            }

            if (availableAccounts.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "اختيار الصفحة / الحساب النشط (${availableAccounts.size}):",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender, fontWeight = FontWeight.Bold),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableAccounts.forEach { acc ->
                            val isSelected = if (!selectedAccountId.isNullOrBlank()) {
                                selectedAccountId == acc.accountId
                            } else {
                                record?.accountLabel == acc.label
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { if (!isSelected && !isBrokerBusy) onSelectAccount(acc.accountId) },
                                label = { Text(acc.label) },
                                modifier = Modifier.testTag("select_account_${platform.name.lowercase()}_${acc.accountId}"),
                            )
                        }
                    }
                }
            }

            Text("المطلوب: ${required.joinToString("، ")}", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
            Text(
                "الممنوح: ${if (granted.isEmpty()) "لا توجد صلاحيات OAuth ممنوحة بعد" else granted.joinToString("، ")}",
                style = MaterialTheme.typography.bodySmall.copy(color = if (granted.isEmpty()) LammaTextMuted else LammaSuccessNeon),
            )
            if (missing.isNotEmpty()) {
                Text("الناقصة: ${missing.joinToString("، ")}", style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber))
            }

            if (insights != null && insights.metrics.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("الإحصائيات الرسمية:", style = MaterialTheme.typography.labelMedium.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                    insights.metrics.forEach { (k, v) ->
                        Text("• $k: $v", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    }
                }
            }

            if (comments.isNotEmpty()) {
                CommentsPreviewSection(comments)
            }

            if (logs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "سجل النشر والأخطاء (${logs.size}):",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender, fontWeight = FontWeight.Bold),
                    )
                    logs.take(3).forEach { entry ->
                        val ok = entry.status.equals("OK", ignoreCase = true)
                        Text(
                            "• [${entry.action}] ${entry.detail.take(80)}${if (entry.postId.isNotBlank()) " (#${entry.postId.take(12)})" else ""}",
                            style = MaterialTheme.typography.labelSmall.copy(color = if (ok) LammaSuccessNeon else LammaWarningAmber),
                        )
                    }
                }
            }

            val errText = brokerError ?: record?.lastError
            if (!errText.isNullOrBlank()) {
                Text("الحالة / الخطأ: $errText", style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onConnect,
                    enabled = brokerConfigured && !isBrokerBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = statusColor.copy(alpha = 0.22f), contentColor = statusColor),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("social_connect_${platform.name.lowercase()}"),
                ) { Text(if (connected) "تجديد الربط" else "ربط OAuth", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = {
                        onCheck()
                        if (brokerConfigured && connected) onFetchInsights()
                    },
                    enabled = !isBrokerBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("social_test_${platform.name.lowercase()}"),
                ) {
                    Icon(Icons.Filled.BarChart, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                    Spacer(Modifier.width(4.dp))
                    Text("فحص وإحصائيات", color = LammaSoftLavender)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenPublish,
                    enabled = brokerConfigured && connected && !isBrokerBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("social_publish_${platform.name.lowercase()}"),
                ) { Text("تجهيز ونشر", color = if (brokerConfigured && connected) LammaSuccessNeon else LammaTextMuted) }
                OutlinedButton(
                    onClick = onOpenDisconnect,
                    enabled = connected || brokerConfigured,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("social_disconnect_${platform.name.lowercase()}"),
                ) {
                    Icon(Icons.Filled.LinkOff, contentDescription = null, tint = LammaErrorNeon, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("فصل وسحب", color = LammaErrorNeon)
                }
            }
        }
    }
}

@Composable
private fun CommentsPreviewSection(comments: List<BrokerCommentItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "أحدث التعليقات (${comments.size}):",
            style = MaterialTheme.typography.labelMedium.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold),
        )
        comments.take(3).forEach { c ->
            Text(
                "• ${c.author}: ${c.text.take(90)}",
                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
            )
        }
    }
}
