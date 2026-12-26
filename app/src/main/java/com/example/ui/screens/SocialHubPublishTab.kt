package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SocialApprovalItem
import com.example.data.SocialApprovalStatus
import com.example.data.SocialConnectionRecord
import com.example.data.SocialConnectionStatus
import com.example.data.SocialPlatform
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

internal fun LazyListScope.socialHubApprovalQueueItems(
    queue: List<SocialApprovalItem>,
    connections: List<SocialConnectionRecord>,
    onApproveAndPublish: (SocialApprovalItem) -> Unit,
    onScheduleReminder: (SocialApprovalItem, Long) -> Unit,
    onReject: (SocialApprovalItem) -> Unit,
    onDelete: (SocialApprovalItem) -> Unit,
    onRefreshMetrics: (SocialPlatform) -> Unit,
) {
    val byPlatform = connections.associateBy { SocialPlatform.fromRaw(it.platform) }

    item(key = "approval_header") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "بوابة الموافقة والنشر والمتابعة (${queue.size})",
                style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
            )
            Text(
                "لا يُنشر أي منشور أو فيديو تلقائياً؛ يتطلب كل عنصر موافقتك الصريحة هنا.",
                style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber),
            )
        }
    }

    if (queue.isEmpty()) {
        item(key = "approval_empty") {
            NeonGlassCard(borderColor = LammaTextMuted.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "لا توجد عناصر بانتظار الموافقة حالياً. شغّل فريق الوكلاء أو أنتج تصميماً من الاستوديو لإرساله إلى هنا.",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                )
            }
        }
    } else {
        items(queue, key = { it.id }) { item ->
            val context = LocalContext.current
            val conn = byPlatform[item.platformEnum]
            val isConnected = conn?.statusEnum == SocialConnectionStatus.CONNECTED
            val badgeColor = when (item.statusEnum) {
                SocialApprovalStatus.PUBLISHED -> LammaSuccessNeon
                SocialApprovalStatus.WAITING_APPROVAL -> LammaWarningAmber
                SocialApprovalStatus.SCHEDULED_LOCAL -> LammaCyanPulse
                SocialApprovalStatus.REJECTED -> LammaErrorNeon
                else -> LammaSoftLavender
            }
            NeonGlassCard(borderColor = badgeColor.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${item.platformEnum.labelAr} • ${item.title}",
                                style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                            )
                            Text(
                                "${if (isConnected) "حساب متصل" else "غير متصل بـ OAuth"} • ${item.createdAtLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(color = if (isConnected) LammaSuccessNeon else LammaTextMuted),
                            )
                        }
                        NeonPillBadge(text = item.statusEnum.labelAr, accent = badgeColor)
                    }

                    if (item.isVideo && item.mediaFilePath.isNotBlank()) {
                        LocalVideoPlayerPreview(item.mediaFilePath, item.audioNote, height = 210.dp)
                    } else if (item.posterPreviewPath.isNotBlank()) {
                        LocalPosterPreview(item.posterPreviewPath, height = 180.dp)
                    }

                    Text(item.caption, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    if (item.complianceSummary.isNotBlank()) {
                        Text("الامتثال: ${item.complianceSummary}", style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
                    }
                    if (item.scheduledLabel.isNotBlank()) {
                        Text("الجدولة: ${item.scheduledLabel}", style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
                    }
                    if (item.publishedPostId.isNotBlank()) {
                        Text("معرف المنشور: ${item.publishedPostId}", style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApproveAndPublish(item) },
                            enabled = item.statusEnum != SocialApprovalStatus.PUBLISHED,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaSuccessNeon, contentColor = Color(0xFF041C14)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("approve_publish_${item.id}"),
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isConnected) "أوافق وانشر الآن" else "اعتماد وحفظ", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onScheduleReminder(item, 60L) },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Filled.Schedule, contentDescription = "جدولة ساعة", tint = LammaCyanPulse, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, item.caption)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "مشاركة ${item.platformEnum.labelAr}"))
                        }) {
                            Icon(Icons.Filled.Share, contentDescription = "مشاركة النص", tint = LammaSoftLavender)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isConnected) {
                            OutlinedButton(
                                onClick = { onRefreshMetrics(item.platformEnum) },
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Filled.BarChart, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("متابعة النتائج", color = LammaCyanPulse)
                            }
                        }
                        if (item.statusEnum == SocialApprovalStatus.WAITING_APPROVAL) {
                            OutlinedButton(
                                onClick = { onReject(item) },
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "رفض", tint = LammaErrorNeon, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("رفض", color = LammaErrorNeon)
                            }
                        }
                        IconButton(onClick = { onDelete(item) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = LammaErrorNeon)
                        }
                    }
                }
            }
        }
    }
}
