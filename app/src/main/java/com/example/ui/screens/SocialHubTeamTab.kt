package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.data.SocialStepStatus
import com.example.data.SocialTeamRunState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.ui.components.LammaGradientCtaButton
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

internal fun LazyListScope.socialHubTeamItems(
    runState: SocialTeamRunState,
    onRunCommand: (String) -> Unit,
    onOpenApprovalQueue: () -> Unit,
    onOpenStudio: () -> Unit,
) {
    item(key = "team_launcher") {
        var commandText by remember { mutableStateOf("") }
        val quickPrompts = listOf(
            "أنشئ فيديو إعلانياً لمنتج، أضف الصوت والنصوص، راجعه، ثم اعرضه عليّ للموافقة قبل نشره في TikTok، وبعد النشر تابع النتائج",
            "أنشئ منشوراً تسويقياً لفيسبوك، صمم الصورة، اكتب النص، اعرضه عليّ، ثم انشره وتابع التفاعل",
            "جهز إعلان Instagram Reels لمتجر لَمّة مع تعليق صوتي وعنوان جذاب واطلب موافقتي",
        )
        NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.78f), cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .shadow(14.dp, CircleShape, ambientColor = LammaMagentaGlow, spotColor = LammaNeonPurple)
                            .clip(CircleShape)
                            .border(1.5.dp, LammaMagentaGlow, CircleShape),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.lamma_robot_avatar),
                            contentDescription = "فريق الوكلاء الذكي",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "فريق الوكلاء الذكي",
                            style = MaterialTheme.typography.titleMedium.copy(color = Color.White, fontWeight = FontWeight.ExtraBold),
                        )
                        Text(
                            "أعطِ أمراً واحداً .. ودع الوكلاء يعملون من أجلك",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                        )
                    }
                }

                // Glowing purple checklist mirroring Screen 2 reference
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "وكيل التصميم وإنتاج PNG",
                        "وكيل إنشاء الفيديو MP4",
                        "وكيل التسويق وكتابة الإعلانات",
                        "وكيل النشر وبوابة الموافقة",
                        "وكيل المتابعة والتحليل",
                    ).forEach { roleLabel ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(LammaNeonPurple),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                            Text(roleLabel, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.SemiBold))
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickPrompts) { prompt ->
                        FilterChip(
                            selected = commandText == prompt,
                            onClick = { commandText = prompt },
                            label = {
                                Text(
                                    if (prompt.contains("TikTok")) "مثال فيديو TikTok"
                                    else if (prompt.contains("فيسبوك")) "مثال منشور Facebook"
                                    else "مثال Reels",
                                )
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { if (it.length <= 800) commandText = it },
                    label = { Text("اكتب أمر الحملة الواحدة للفريق...") },
                    minLines = 2,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("social_team_command_input"),
                )
                LammaGradientCtaButton(
                    text = if (runState.running) "الفريق ينفذ الحملة الآن..." else "ابدأ مهمة جديدة",
                    icon = Icons.Filled.PlayArrow,
                    enabled = commandText.trim().length >= 5 && !runState.running,
                    onClick = { onRunCommand(commandText) },
                    modifier = Modifier.testTag("social_team_run_button"),
                )
            }
        }
    }

    item(key = "team_steps_header") {
        Text(
            "مسار تنفيذ الوكلاء الـ8",
            style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary),
        )
    }

    items(runState.steps, key = { it.role.key }) { step ->
        val (accent, icon) = when (step.status) {
            SocialStepStatus.DONE -> LammaSuccessNeon to Icons.Filled.CheckCircle
            SocialStepStatus.RUNNING -> LammaCyanPulse to Icons.Filled.HourglassTop
            SocialStepStatus.WAITING_OWNER -> LammaWarningAmber to Icons.Filled.PendingActions
            SocialStepStatus.NEEDS_SETUP -> LammaNeonPurple to Icons.Filled.PendingActions
            SocialStepStatus.FAILED -> LammaErrorNeon to Icons.Filled.ErrorOutline
            SocialStepStatus.PENDING -> LammaTextMuted to Icons.Filled.PendingActions
        }
        NeonGlassCard(borderColor = accent.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, contentDescription = step.status.labelAr, tint = accent, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${step.role.order}. ${step.role.titleAr}",
                            style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        )
                        NeonPillBadge(text = step.status.labelAr, accent = accent)
                    }
                    Text(
                        step.summaryAr.ifBlank { step.role.responsibilityAr },
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            }
        }
    }

    if (runState.producedVideoPath.isNotBlank() || runState.producedPosterPath.isNotBlank()) {
        item(key = "team_output_preview") {
            NeonGlassCard(borderColor = LammaSuccessNeon.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "المخرجات الفعلية الجاهزة لموافقتك",
                        style = MaterialTheme.typography.titleSmall.copy(color = LammaSuccessNeon, fontWeight = FontWeight.Bold),
                    )
                    if (runState.producedVideoPath.isNotBlank()) {
                        LocalVideoPlayerPreview(runState.producedVideoPath, runState.producedAudioNote)
                    } else {
                        LocalPosterPreview(runState.producedPosterPath)
                    }
                    if (runState.finalReportAr.isNotBlank()) {
                        Text(runState.finalReportAr, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenApprovalQueue,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaSuccessNeon, contentColor = Color(0xFF041C14)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("social_team_open_approval"),
                        ) { Text("مراجعة والموافقة", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = onOpenStudio,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("social_team_open_studio"),
                        ) { Text("تعديل في الاستوديو", color = LammaSoftLavender) }
                    }
                }
            }
        }
    }

    if (runState.errorMessage.isNotBlank()) {
        item(key = "team_error") {
            Text(runState.errorMessage, style = MaterialTheme.typography.bodySmall.copy(color = LammaErrorNeon))
        }
    }
}
