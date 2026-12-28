package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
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
import androidx.core.content.ContextCompat
import com.example.data.BrokerPublishRequest
import com.example.data.SocialApprovalItem
import com.example.data.SocialApprovalStatus
import com.example.data.SocialComplianceHelper
import com.example.data.SocialConnectionRecord
import com.example.data.SocialDraft
import com.example.data.SocialHubSubTab
import com.example.data.SocialPlatform
import com.example.data.SocialStudioSpec
import com.example.ui.SocialHubUiState
import com.example.ui.SocialOAuthUiState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import com.example.data.SocialConnectionStatus
import com.example.ui.components.LammaPlatformLogoBadge
import com.example.ui.components.LammaScreenTopBar
import com.example.ui.components.LammaSegmentedToggle
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

/**
 * Unified Social Management Hub combining all 4 capabilities inside ONE screen:
 * 1) Accounts (YouTube, Facebook, Instagram, TikTok OAuth, avatars, disconnect/reconnect)
 * 2) Automated 8-Agent Social Team (one command -> real PNG/MP4 + copy + approval gate)
 * 3) Real Design & MP4 Video Studio (templates, photos, logo, TTS/audio, preview, SAF export)
 * 4) Publishing & Follow-up Queue (approval gate, schedule, drafts, compliance, metrics)
 */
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
    isOwner: Boolean = false,
    onOpenAccountsManager: () -> Unit = {},
    // Unified Hub integrations (all defaulted so existing previews/tests remain compatible)
    hubState: SocialHubUiState = SocialHubUiState(),
    connections: List<SocialConnectionRecord> = emptyList(),
    oauthState: SocialOAuthUiState = SocialOAuthUiState(),
    isOAuthBusy: Boolean = false,
    onHydrateHub: () -> Unit = {},
    onSelectSubTab: (SocialHubSubTab) -> Unit = {},
    onRunTeamCommand: (String) -> Unit = {},
    onUpdateStudioSpec: ((SocialStudioSpec) -> SocialStudioSpec) -> Unit = {},
    onGeneratePoster: () -> Unit = {},
    onGenerateVideo: () -> Unit = {},
    onExportMediaFile: suspend (sourcePath: String, targetUri: Uri) -> Boolean = { _, _ -> false },
    onSendStudioToApproval: () -> Unit = {},
    onApproveAndPublish: (SocialApprovalItem) -> Unit = {},
    onScheduleApproval: (SocialApprovalItem, Long) -> Unit = { _, _ -> },
    onRejectApproval: (SocialApprovalItem) -> Unit = {},
    onDeleteApproval: (SocialApprovalItem) -> Unit = {},
    onToast: (String) -> Unit = {},
    // Embedded OAuth account management callbacks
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
    onCheckPlatform: (SocialPlatform) -> Unit = {},
    onCheckAllPlatforms: () -> Unit = {},
    onDisconnectPlatform: (SocialPlatform) -> Unit = {},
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

    LaunchedEffect(Unit) {
        onHydrateHub()
    }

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

    val waitingCount = remember(hubState.approvalQueue) {
        hubState.approvalQueue.count { it.statusEnum == SocialApprovalStatus.WAITING_APPROVAL }
    }

    Column(modifier = Modifier.fillMaxSize().widthIn(max = 820.dp)) {
        // Exact Reference Screen 2 Header + Glowing 4-Platform Row + Sleek Tab Toggle
        val connectedPlatforms = remember(connections, oauthState.youtube.channel) {
            connections
                .filter { it.statusEnum == SocialConnectionStatus.CONNECTED }
                .mapNotNull { runCatching { SocialPlatform.fromRaw(it.platform) }.getOrNull() }
                .toSet() + (if (oauthState.youtube.channel != null) setOf(SocialPlatform.YOUTUBE) else emptySet())
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LammaScreenTopBar(
                title = "إدارة السوشيال ميديا",
                subtitle = "كل حساباتك في مكان واحد مع فريق الوكلاء الذكي",
                showCrown = true,
            )

            // Glowing bordered 4-platform horizontal status bar (REAL live status only!)
            val rowShape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(14.dp, rowShape, ambientColor = LammaNeonPurple, spotColor = LammaMagentaGlow)
                    .clip(rowShape)
                    .background(Color(0xFF120624).copy(alpha = 0.92f))
                    .border(1.4.dp, LammaNeonPurple.copy(alpha = 0.85f), rowShape)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(
                    SocialPlatform.YOUTUBE,
                    SocialPlatform.TIKTOK,
                    SocialPlatform.INSTAGRAM,
                    SocialPlatform.FACEBOOK,
                ).forEach { plat ->
                    val isConn = plat in connectedPlatforms
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectSubTab(SocialHubSubTab.ACCOUNTS) }
                            .padding(vertical = 4.dp)
                            .testTag("social_quick_badge_${plat.name.lowercase()}"),
                    ) {
                        LammaPlatformLogoBadge(platform = plat, size = 42.dp)
                        Text(
                            text = plat.labelAr,
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        Text(
                            text = if (isConn) "متصل" else "غير متصل",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isConn) LammaSuccessNeon else LammaTextMuted,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Sleek 4-tab pill toggle
            val subTabs = SocialHubSubTab.entries
            val labels = subTabs.map { st ->
                if (st == SocialHubSubTab.PUBLISH && waitingCount > 0) "${st.labelAr} ($waitingCount)"
                else st.labelAr
            }
            LammaSegmentedToggle(
                options = labels,
                selectedIndex = subTabs.indexOf(hubState.activeSubTab).coerceAtLeast(0),
                onSelect = { idx -> onSelectSubTab(subTabs[idx]) },
            )
        }

        // Body per selected unified section
        when (hubState.activeSubTab) {
            SocialHubSubTab.ACCOUNTS -> {
                if (isOwner) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        SocialPermissionsScreen(
                            isOwner = true,
                            isBusy = isOAuthBusy,
                            connections = connections,
                            oauthState = oauthState,
                            onBack = { onSelectSubTab(SocialHubSubTab.PUBLISH) },
                            onHydrateOAuth = onHydrateOAuth,
                            onYouTubeAuthorized = onYouTubeAuthorized,
                            onYouTubeAuthError = onYouTubeAuthError,
                            onRefreshYouTube = onRefreshYouTube,
                            onUploadYouTubeVideo = onUploadYouTubeVideo,
                            onSaveBrokerUrl = onSaveBrokerUrl,
                            onClearBrokerUrl = onClearBrokerUrl,
                            onStartBrokerOAuth = onStartBrokerOAuth,
                            onFetchBrokerInsights = onFetchBrokerInsights,
                            onSelectBrokerAccount = onSelectBrokerAccount,
                            onPublishViaBroker = onPublishViaBroker,
                            onCheckPlatform = onCheckPlatform,
                            onCheckAll = onCheckAllPlatforms,
                            onDisconnect = onDisconnectPlatform,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = LammaWarningAmber, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("إدارة ربط الحسابات متاحة للصانع المعتمد فقط", style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary))
                        Spacer(Modifier.height(6.dp))
                        Text("يمكنك استخدام فريق الوكلاء واستوديو التصميم والفيديو وتجهيز المسودات بحرية.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { onSelectSubTab(SocialHubSubTab.STUDIO) }) { Text("فتح استوديو التصميم والفيديو") }
                    }
                }
            }

            SocialHubSubTab.TEAM -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    socialHubTeamItems(
                        runState = hubState.teamRun,
                        onRunCommand = onRunTeamCommand,
                        onOpenApprovalQueue = { onSelectSubTab(SocialHubSubTab.PUBLISH) },
                        onOpenStudio = { onSelectSubTab(SocialHubSubTab.STUDIO) },
                    )
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }

            SocialHubSubTab.STUDIO -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    socialHubStudioItems(
                        state = hubState,
                        onUpdateSpec = onUpdateStudioSpec,
                        onGeneratePoster = onGeneratePoster,
                        onGenerateVideo = onGenerateVideo,
                        onExportFile = onExportMediaFile,
                        onSendToApproval = onSendStudioToApproval,
                        onToast = onToast,
                    )
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }

            SocialHubSubTab.PUBLISH -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    socialHubApprovalQueueItems(
                        queue = hubState.approvalQueue,
                        connections = connections,
                        onApproveAndPublish = onApproveAndPublish,
                        onScheduleReminder = onScheduleApproval,
                        onReject = onRejectApproval,
                        onDelete = onDeleteApproval,
                        onRefreshMetrics = { plat ->
                            if (plat == SocialPlatform.YOUTUBE) onRefreshYouTube()
                            else onFetchBrokerInsights(plat)
                            onSelectSubTab(SocialHubSubTab.ACCOUNTS)
                        },
                    )

                    // Preserved full existing composer & compliance checker & Firestore calendar drafts
                    item {
                        Text("تجهيز مسودة نصية سريعة", style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary))
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(SocialPlatform.entries) { p ->
                                FilterChip(
                                    selected = !xMode && platform == p,
                                    onClick = { xMode = false; platform = p },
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
                        NeonGlassCard(borderColor = LammaSuccessNeon.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(value = title, onValueChange = { if (it.length <= 140) title = it }, label = { Text("عنوان الحملة / المسودة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = idea, onValueChange = { idea = it }, label = { Text(if (xMode) "فكرة التغريدة (≤ 260 حرفاً)" else "فكرة المنشور لتوليد كابشن مخصص") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedButton(
                                    onClick = { if (xMode) onGenerateXCaption(idea) else onGenerateCaption(platform, idea) },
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
                                if (caption.isNotBlank()) {
                                    val comp = remember(xMode, platform, caption) {
                                        SocialComplianceHelper.evaluateCaption(if (xMode) "X" else platform.name, caption)
                                    }
                                    val statusColor = if (comp.withinLimit && comp.warningsAr.isEmpty()) LammaSuccessNeon else LammaWarningAmber
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            "فحص الجاهزية: ${comp.charCount}/${comp.maxChars} حرف • هاشتاق: ${comp.hashtagCount} • CTA: ${if (comp.hasCta) "نعم" else "لا"}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = statusColor, fontWeight = FontWeight.Bold),
                                        )
                                        comp.warningsAr.forEach { w ->
                                            Text("• $w", style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber))
                                        }
                                    }
                                }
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
                                        FilterChip(selected = scheduleMinutes == mins, onClick = { scheduleMinutes = mins }, label = { Text(lbl) })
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
                                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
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
                                    ) { Icon(Icons.Filled.Share, contentDescription = "مشاركة", tint = LammaSoftLavender) }
                                }
                            }
                        }
                    }

                    item {
                        val calendarCounts = remember(drafts) { SocialComplianceHelper.summarizeCalendarCounts(drafts) }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("المسودات والتقويم الفعلي (${drafts.size})", style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(calendarCounts.entries.toList(), key = { it.key.name }) { (st, count) ->
                                    NeonPillBadge(text = "${st.labelAr}: $count", accent = if (count > 0) LammaSuccessNeon else LammaSoftLavender)
                                }
                            }
                        }
                    }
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
                                                draft.statusEnum.labelAr + if (draft.scheduledAtLabel.isNotBlank()) " — ${draft.scheduledAtLabel}" else "",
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
        }
    }
}
