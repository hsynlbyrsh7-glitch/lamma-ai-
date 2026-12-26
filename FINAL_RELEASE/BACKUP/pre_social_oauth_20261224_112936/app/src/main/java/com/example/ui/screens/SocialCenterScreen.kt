package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.SocialDraft
import com.example.data.SocialPlatform
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun SocialCenterScreen(
    isBusy: Boolean,
    generatedCaption: String,
    drafts: List<SocialDraft>,
    onGenerateCaption: (SocialPlatform, String) -> Unit,
    onSaveDraft: (SocialPlatform, String, String, String, Long) -> Unit,
    onMarkShared: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    xGeneratedCaption: String = "",
    onGenerateXCaption: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var platform by remember { mutableStateOf(SocialPlatform.FACEBOOK) }
    var xMode by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var idea by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var mediaNote by remember { mutableStateOf("") }
    var scheduleMinutes by remember { mutableLongStateOf(0L) }
    var notifNotice by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifNotice = if (granted) null else "تم رفض إذن الإشعارات؛ ستُحفظ المهمة لكن قد لا يظهر التنبيه عند اكتمالها."
        onSaveDraft(platform, title, caption, mediaNote, scheduleMinutes)
    }

    LaunchedEffect(generatedCaption) {
        if (generatedCaption.isNotBlank() && !xMode) caption = generatedCaption
    }
    LaunchedEffect(xGeneratedCaption) {
        if (xGeneratedCaption.isNotBlank() && xMode) caption = xGeneratedCaption
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = LammaSuccessNeon, modifier = Modifier.size(32.dp))
                Column {
                    Text("مركز التواصل الاجتماعي", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("مسودات، صياغة ذكية، تذكير جدولة محلي، ومشاركة رسمية بدون كلمات مرور.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        // Platform selector + honest OAuth/API status matrix (including X preview mode)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SocialPlatform.entries) { p ->
                    FilterChip(
                        selected = !xMode && platform == p,
                        onClick = {
                            xMode = false
                            platform = p
                        },
                        label = { Text(p.labelAr) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaSoftLavender,
                        ),
                    )
                }
                item {
                    FilterChip(
                        selected = xMode,
                        onClick = { xMode = true },
                        label = { Text("X (Twitter)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaSoftLavender,
                        ),
                        modifier = Modifier.testTag("social_chip_x"),
                    )
                }
            }
        }

        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (xMode) {
                        Text("X (Twitter) • يحتاج X API v2 OAuth 2.0 + تحديث قواعد Firestore", style = MaterialTheme.typography.labelLarge.copy(color = LammaWarningAmber, fontWeight = FontWeight.Bold))
                        Text(
                            "الصياغة والمشاركة المباشرة عبر تطبيق X متاحتان الآن. الحفظ السحابي لمسودات X والنشر التلقائي ينتظران موافقة المالك لتحديث firestore.rules وإعداد OAuth خلفي.",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                        )
                    } else {
                        Text("${platform.labelAr} • ${platform.apiStatusAr}", style = MaterialTheme.typography.labelLarge.copy(color = LammaWarningAmber, fontWeight = FontWeight.Bold))
                        Text(platform.capabilityNoteAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    }
                }
            }
        }

        // Composer
        item {
            NeonGlassCard(borderColor = LammaSuccessNeon.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { if (it.length <= 140) title = it }, label = { Text("عنوان الحملة / المسودة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = idea, onValueChange = { idea = it }, label = { Text(if (xMode) "فكرة التغريدة (≤ 260 حرفاً)" else "فكرة المنشور لتوليد كابشن مخصص") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = {
                            if (xMode) onGenerateXCaption(idea)
                            else onGenerateCaption(platform, idea)
                        },
                        enabled = idea.isNotBlank() && !isBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LammaNeonPurple)
                        else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = LammaNeonPurple)
                            Spacer(Modifier.width(6.dp))
                            Text(if (xMode) "صياغة منشور لـ X" else "صياغة المنشور لـ ${platform.labelAr}", color = LammaSoftLavender)
                        }
                    }
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { if (it.length <= 5000) caption = it },
                        label = { Text("نص المنشور النهائي") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("social_caption_input"),
                    )
                    OutlinedTextField(
                        value = mediaNote,
                        onValueChange = { if (it.length <= 500) mediaNote = it },
                        label = { Text("ملاحظة وسائط (صورة/فيديو مقترح)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                        listOf(0L to "مسودة", 15L to "15 د", 60L to "ساعة", 1440L to "غداً").forEach { (mins, lbl) ->
                            FilterChip(
                                selected = scheduleMinutes == mins,
                                onClick = { scheduleMinutes = mins },
                                label = { Text(lbl) },
                            )
                        }
                    }
                    if (notifNotice != null) {
                        Text(notifNotice.orEmpty(), style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (xMode) {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, caption.take(280))
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "مشاركة إلى X"))
                                    return@Button
                                }
                                if (scheduleMinutes > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        return@Button
                                    }
                                }
                                onSaveDraft(platform, title, caption, mediaNote, scheduleMinutes)
                            },
                            enabled = caption.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = LammaSuccessNeon, contentColor = Color(0xFF031B12)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_social_draft_button"),
                        ) { Text(if (xMode) "مشاركة إلى X" else if (scheduleMinutes > 0) "حفظ وجدولة تذكير" else "حفظ المسودة", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, caption)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, if (xMode) "مشاركة إلى X" else "مشاركة إلى ${platform.labelAr}"))
                            },
                            enabled = caption.isNotBlank(),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "مشاركة", tint = LammaSoftLavender)
                        }
                    }
                }
            }
        }

        // Drafts list
        item { Text("المسودات والسجل (${drafts.size})", style = MaterialTheme.typography.titleMedium) }
        if (drafts.isEmpty()) {
            item { Text("لا توجد مسودات اجتماعية بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
        } else {
            items(drafts, key = { it.id }) { draft ->
                NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${draft.platformEnum.labelAr} • ${draft.title}", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                                Text(
                                    "${draft.statusEnum.labelAr}" + if (draft.scheduledAtLabel.isNotBlank()) " — ${draft.scheduledAtLabel}" else "",
                                    style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon),
                                )
                            }
                            IconButton(onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, draft.caption)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "مشاركة"))
                                onMarkShared(draft.id)
                            }) { Icon(Icons.Filled.Share, contentDescription = "مشاركة رسمية", tint = LammaSoftLavender) }
                            IconButton(onClick = { onDeleteDraft(draft.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = LammaErrorNeon)
                            }
                        }
                        Text(draft.caption, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}
