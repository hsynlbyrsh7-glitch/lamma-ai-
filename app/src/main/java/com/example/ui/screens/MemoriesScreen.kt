package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.LocalBackupInfo
import com.example.data.LocalBackupStore
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.SafeFileSharing
import com.example.data.SmartMemoryEngine
import com.example.data.UiState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.components.LammaBrainAvatar
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun MemoriesScreen(
    memoriesState: UiState<List<MemoryItem>>,
    onSaveMemory: (title: String, content: String, category: MemoryCategory, editingId: String?) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onExportJson: (List<MemoryItem>) -> String,
    onImportJson: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    localBackups: List<LocalBackupInfo> = emptyList(),
    onSaveLocalBackup: (List<MemoryItem>) -> Unit = {},
    onRestoreLocalBackup: (String) -> Unit = {},
    onRefreshBackups: () -> Unit = {},
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<MemoryCategory?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MemoryItem?>(null) }
    var pendingExportBackupName by remember { mutableStateOf<String?>(null) }
    val backupDateFormat = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }

    val memoriesList = (memoriesState as? UiState.Success)?.data.orEmpty()
    val auditSummary = remember(memoriesList) { SmartMemoryEngine.buildAuditSummary(memoriesList) }
    androidx.compose.runtime.LaunchedEffect(Unit) { onRefreshBackups() }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val json = onExportJson(memoriesList)
            if (json.isBlank()) return@rememberLauncherForActivityResult
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("تعذر فتح ملف التصدير.")
            }.onSuccess {
                onShowMessage("تم تصدير ملف LAMMA_BRAIN.json بنجاح.")
            }.onFailure {
                onShowMessage("تعذر تصدير الملف: ${it.localizedMessage}")
            }
        }
    }

    val exportSingleBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val backupName = pendingExportBackupName
        pendingExportBackupName = null
        if (uri != null && !backupName.isNullOrBlank()) {
            LocalBackupStore.readBackup(context, backupName).fold(
                onSuccess = { json ->
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("تعذر فتح مسار الحفظ المختار.")
                    }.onSuccess {
                        onShowMessage("تم تصدير النسخة الاحتياطية «$backupName» بنجاح.")
                    }.onFailure { err ->
                        onShowMessage("تعذر تصدير النسخة الاحتياطية: ${err.localizedMessage}")
                    }
                },
                onFailure = { err ->
                    onShowMessage(err.localizedMessage ?: "تعذر قراءة النسخة الاحتياطية.")
                },
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("تعذر فتح الملف المختار.")
            }.onSuccess { raw ->
                if (raw.isBlank()) {
                    onShowMessage("الملف المختار فارغ.")
                } else {
                    onImportJson(raw)
                }
            }.onFailure {
                onShowMessage("تعذر قراءة الملف: ${it.localizedMessage}")
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    showEditor = true
                },
                containerColor = LammaNeonPurple,
                contentColor = Color(0xFF140024),
                modifier = Modifier.testTag("add_memory_fab"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "إضافة ذاكرة جديدة")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LammaBrainAvatar(size = 50.dp)
                    Column {
                        Text(
                            text = "ذاكرة LAMMA_BRAIN طويلة المدى",
                            style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary),
                        )
                        Text(
                            text = "قراراتك، مشاريعك، وذاكرة الوكلاء محفوظة ومشفرة ضمن حسابك.",
                            style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                        )
                    }
                }
            }

            // Export / Import LAMMA_BRAIN.json controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { exportLauncher.launch("LAMMA_BRAIN.json") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LammaCyanPulse.copy(alpha = 0.22f),
                            contentColor = LammaSoftLavender,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_lamma_brain_button"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصدير JSON")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(SafeFileSharing.JSON_PICKER_MIME_TYPES) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_lamma_brain_button"),
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, tint = LammaNeonPurple, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("استيراد JSON", color = LammaSoftLavender)
                    }
                }
            }

            // Smart Memory Audit & Safe Rotating Backup Card
            item {
                NeonGlassCard(
                    borderColor = if (auditSummary.duplicateExtraCount > 0) LammaWarningAmber.copy(alpha = 0.65f) else LammaCyanPulse.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "حالة LAMMA_BRAIN: ${auditSummary.totalMemories} سجل • ${auditSummary.uniqueMemories} فريد • ${auditSummary.duplicateGroupCount} مكرر محتمل",
                            style = MaterialTheme.typography.labelMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        )
                        if (auditSummary.duplicateExtraCount > 0) {
                            Text(
                                text = "تم رصد ${auditSummary.duplicateExtraCount} سجل مكرر — لا يُحذف شيء تلقائياً. منع التكرار مفعّل للحفظ والاستيراد الجديد.",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onSaveLocalBackup(memoriesList) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("save_local_backup_button"),
                            ) {
                                Text("نسخة احتياطية آمنة محلياً", color = LammaCyanPulse)
                            }
                        }
                        if (localBackups.isEmpty()) {
                            Text(
                                "لا توجد نسخ احتياطية محلية بعد. اضغط على الزر أعلاه لحفظ نسخة JSON آمنة داخل التطبيق.",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                                modifier = Modifier.testTag("local_backups_empty"),
                            )
                        } else {
                            Text(
                                "النسخ المحلية الآمنة (عرض الكل: ${localBackups.size}):",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender, fontWeight = FontWeight.Bold),
                                modifier = Modifier.testTag("local_backups_header"),
                            )
                            localBackups.forEach { bk ->
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                bk.fileName,
                                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextPrimary),
                                            )
                                            Text(
                                                "${SafeFileSharing.formatFileSize(bk.sizeBytes)} • ${backupDateFormat.format(Date(bk.createdAtMillis))}",
                                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                pendingExportBackupName = bk.fileName
                                                exportSingleBackupLauncher.launch(bk.fileName)
                                            },
                                            modifier = Modifier.testTag("export_backup_${bk.fileName}"),
                                        ) {
                                            Icon(
                                                Icons.Filled.Download,
                                                contentDescription = "تصدير النسخة الاحتياطية",
                                                tint = LammaCyanPulse,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                SafeFileSharing.sharePrivateFile(
                                                    context = context,
                                                    file = File(bk.path),
                                                    mimeType = "application/json",
                                                    chooserTitle = "مشاركة نسخة احتياطية JSON",
                                                ).onFailure { err ->
                                                    onShowMessage(err.localizedMessage ?: "تعذرت مشاركة الملف.")
                                                }
                                            },
                                            modifier = Modifier.testTag("share_backup_${bk.fileName}"),
                                        ) {
                                            Icon(
                                                Icons.Filled.Share,
                                                contentDescription = "مشاركة النسخة الاحتياطية",
                                                tint = LammaSoftLavender,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        TextButton(
                                            onClick = { onRestoreLocalBackup(bk.fileName) },
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Text("استعادة", color = LammaNeonPurple)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Honest Storage notice
            item {
                NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = LammaWarningAmber, modifier = Modifier.size(20.dp))
                        Text(
                            text = "الحفظ السحابي يعمل عبر Firestore (خطة Spark). النسخ الاحتياطي للملفات عبر Firebase Storage غير مفعّل حالياً لتجنّب تفعيل فوترة Blaze.",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث في الذاكرة والقرارات...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = LammaNeonPurple) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_search_field"),
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("الكل") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LammaDeepPurpleContainer,
                                selectedLabelColor = LammaSoftLavender,
                            ),
                        )
                    }
                    items(MemoryCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat.labelAr) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LammaDeepPurpleContainer,
                                selectedLabelColor = LammaSoftLavender,
                            ),
                        )
                    }
                }
            }

            when (memoriesState) {
                is UiState.Loading -> item {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = LammaNeonPurple)
                    }
                }

                is UiState.Error -> item {
                    Text(memoriesState.message, color = LammaErrorNeon)
                }

                is UiState.Success -> {
                    val filtered = SmartMemoryEngine.searchMemories(searchQuery, selectedCategory, memoriesState.data)
                    if (filtered.isEmpty()) {
                        item {
                            NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(LammaNeonPurple.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Filled.Memory, contentDescription = null, tint = LammaSoftLavender)
                                    }
                                    Text("لا توجد عناصر مطابقة", style = MaterialTheme.typography.titleSmall)
                                    Text("اضغط + لإضافة معلومة أو قرار أو استورد ملف LAMMA_BRAIN.json.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted))
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { mem ->
                            NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(mem.title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                                            Text(mem.categoryEnum.labelAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaNeonPurple))
                                        }
                                        IconButton(onClick = { editingItem = mem; showEditor = true }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "تعديل", tint = LammaSoftLavender)
                                        }
                                        IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = LammaErrorNeon)
                                        }
                                    }
                                    Text(mem.content, style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextSecondary))
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(76.dp)) }
        }
    }

    if (showEditor) {
        MemoryEditorDialog(
            initial = editingItem,
            onDismiss = { showEditor = false },
            onConfirm = { title, content, category ->
                onSaveMemory(title, content, category, editingItem?.id)
                showEditor = false
            },
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: MemoryItem?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, MemoryCategory) -> Unit,
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember(initial) { mutableStateOf(initial?.content.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.categoryEnum ?: MemoryCategory.PERSONAL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LammaSurfaceElevated,
        title = { Text(if (initial == null) "إضافة إلى LAMMA_BRAIN" else "تعديل العنصر") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 100) title = it },
                    label = { Text("العنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("memory_title_input"),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { if (it.length <= 4000) content = it },
                    label = { Text("المحتوى") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("memory_content_input"),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MemoryCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelAr) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LammaDeepPurpleContainer,
                                selectedLabelColor = LammaSoftLavender,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, content, category) },
                enabled = title.isNotBlank() && content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                modifier = Modifier.testTag("memory_save_button"),
            ) { Text("حفظ", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء", color = LammaTextSecondary) }
        },
    )
}
