package com.example.ui.screens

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SocialConnectionRecord
import com.example.data.SocialConnectionStatus
import com.example.data.SocialPlatform
import com.example.data.SystemDiagnostics
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun SocialPermissionsScreen(
    isOwner: Boolean,
    isBusy: Boolean,
    connections: List<SocialConnectionRecord>,
    onBack: () -> Unit,
    onCheckPlatform: (SocialPlatform) -> Unit,
    onCheckAll: () -> Unit,
    onDisconnect: (SocialPlatform) -> Unit,
) {
    if (!isOwner) {
        OwnerOnlyDeniedView(onBack)
        return
    }

    var oauthGuidePlatform by remember { mutableStateOf<SocialPlatform?>(null) }
    val byPlatform = remember(connections) {
        connections.associateBy { SocialPlatform.fromRaw(it.platform) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("social_perms_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("إدارة منصات التواصل والصلاحيات", style = MaterialTheme.typography.titleLarge.copy(color = LammaTextPrimary))
                    Text("OAuth رسمي فقط • بدون كلمات مرور • بدون نشر تلقائي حالياً", style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber))
                }
            }
        }

        item {
            NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "لا يخزّن التطبيق كلمات مرور أو رموز وصول سرية. يتم هنا فحص جاهزية الخادم الرسمي لكل منصة وعرض الصلاحيات المطلوبة والمفقودة بصدق.",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                    )
                    Button(
                        onClick = onCheckAll,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("social_check_all_button"),
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF140024))
                        else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فحص اتصال وصلاحيات جميع المنصات", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        items(SocialPlatform.entries) { platform ->
            val rec = byPlatform[platform]
            val status = rec?.statusEnum ?: SocialConnectionStatus.NEEDS_OAUTH_SETUP
            val required = rec?.requiredPermissions?.takeIf { it.isNotEmpty() }
                ?: SystemDiagnostics.requiredPermissionsFor(platform)
            val granted = rec?.grantedPermissions.orEmpty()
            val missing = rec?.missingPermissions?.takeIf { it.isNotEmpty() }
                ?: required.filterNot { it in granted }

            val (statusColor, statusIcon) = when (status) {
                SocialConnectionStatus.CONNECTED -> LammaSuccessNeon to Icons.Filled.CheckCircle
                SocialConnectionStatus.ERROR -> LammaErrorNeon to Icons.Filled.ErrorOutline
                SocialConnectionStatus.NEEDS_OAUTH_SETUP -> LammaWarningAmber to Icons.Filled.WarningAmber
                else -> LammaTextMuted to Icons.Filled.Share
            }

            NeonGlassCard(borderColor = statusColor.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(statusIcon, contentDescription = status.labelAr, tint = statusColor, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(platform.labelAr, style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                            Text(
                                "${status.labelAr}" + if (!rec?.lastCheckedAtLabel.isNullOrBlank()) " • آخر فحص: ${rec?.lastCheckedAtLabel}" else "",
                                style = MaterialTheme.typography.labelSmall.copy(color = statusColor),
                            )
                        }
                    }

                    Text("الحالة الفنية: ${platform.apiStatusAr}", style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender))
                    Text("المطلوب: ${required.joinToString("، ")}", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    Text(
                        "الممنوح: ${if (granted.isEmpty()) "لا توجد صلاحيات OAuth ممنوحة بعد" else granted.joinToString("، ")}",
                        style = MaterialTheme.typography.bodySmall.copy(color = if (granted.isEmpty()) LammaTextMuted else LammaSuccessNeon),
                    )
                    if (missing.isNotEmpty()) {
                        Text("الناقصة: ${missing.joinToString("، ")}", style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber))
                    }
                    if (!rec?.lastError.isNullOrBlank()) {
                        Text("سبب عدم الاتصال / الخطأ: ${rec?.lastError}", style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { oauthGuidePlatform = platform },
                            colors = ButtonDefaults.buttonColors(containerColor = statusColor.copy(alpha = 0.22f), contentColor = statusColor),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("social_connect_${platform.name.lowercase()}"),
                        ) { Text("ربط OAuth", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { onCheckPlatform(platform) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("social_test_${platform.name.lowercase()}"),
                        ) { Text("فحص واختبار", color = LammaSoftLavender) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCheckPlatform(platform) },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("تحديث الصلاحيات", color = LammaCyanPulse) }
                        OutlinedButton(
                            onClick = { onDisconnect(platform) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("social_disconnect_${platform.name.lowercase()}"),
                        ) {
                            Icon(Icons.Filled.LinkOff, contentDescription = null, tint = LammaErrorNeon, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("فصل الحساب", color = LammaErrorNeon)
                        }
                    }
                }
            }
        }
        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.WarningAmber, contentDescription = "X يحتاج إعداداً", tint = LammaWarningAmber, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("X (Twitter)", style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                            Text("غير متصل — بانتظار X API v2 OAuth 2.0 وتحديث قواعد Firestore", style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber))
                        }
                    }
                    Text("النطاقات المطلوبة: tweet.read، tweet.write، users.read، offline.access", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    Text(
                        "الملاحظة: لم يُضف حفظ سحابي لـ X داخل Firestore حفاظاً على قواعد الأمان الحالية المنشورة دون موافقة المالك.",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }

    if (oauthGuidePlatform != null) {
        val plat = oauthGuidePlatform!!
        AlertDialog(
            onDismissRequest = { oauthGuidePlatform = null },
            containerColor = LammaSurfaceElevated,
            title = { Text("ربط ${plat.labelAr} عبر OAuth الرسمي") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "لم يتم تهيئة تطبيق OAuth أو خادم Backend لهذه المنصة في بيئة التشغيل الحالية (لا توجد مفاتيح/Redirect URI رسمية بعد).",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber),
                    )
                    Text("النطاقات المطلوبة عند التهيئة الرسمية:", fontWeight = FontWeight.Bold)
                    Text(SystemDiagnostics.requiredPermissionsFor(plat).joinToString("\n• ", prefix = "• "), style = MaterialTheme.typography.bodySmall)
                    Text(
                        "حماية أمنية: يُمنع إدخال كلمة المرور أو تخزين Bot Token داخل الهاتف. بعد إعداد OAuth خارجياً سيُفعل زر التفويض الرسمي هنا.",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCheckPlatform(plat)
                        oauthGuidePlatform = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                ) { Text("تسجيل الفحص الرسمي", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { oauthGuidePlatform = null }) { Text("إغلاق") }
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
        Text("متاح للمالك المعتمد فقط", style = MaterialTheme.typography.titleLarge.copy(color = LammaErrorNeon))
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onBack, modifier = Modifier.height(48.dp)) {
            Text("رجوع")
        }
    }
}
