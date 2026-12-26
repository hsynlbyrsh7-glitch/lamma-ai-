package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.InspectedProject
import com.example.data.ProjectRecord
import com.example.data.SafeFileSharing
import com.example.data.ZipFileEntry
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

private const val ZIP_PAGE_SIZE = 80

internal enum class ZipFileFilter(val labelAr: String) {
    ALL("الكل"),
    PREVIEWABLE("قابلة للمعاينة"),
    CODE("ملفات الكود"),
}

internal fun filterZipFiles(
    files: List<ZipFileEntry>,
    query: String,
    filter: ZipFileFilter,
): List<ZipFileEntry> {
    val cleanQuery = query.trim().lowercase()
    return files.filter { entry ->
        val matchesType = when (filter) {
            ZipFileFilter.ALL -> true
            ZipFileFilter.PREVIEWABLE -> entry.isTextPreviewable
            ZipFileFilter.CODE -> entry.isCodeFile
        }
        val matchesQuery = cleanQuery.isEmpty() || entry.path.lowercase().contains(cleanQuery)
        matchesType && matchesQuery
    }
}

@Composable
fun ApkBuilderScreen(
    isBusy: Boolean,
    inspectedProject: InspectedProject?,
    aiReview: String,
    savedProjects: List<ProjectRecord>,
    onImportZip: (uri: android.net.Uri, displayName: String) -> Unit,
    onRunAiReview: () -> Unit,
    onDeleteProject: (String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var selectedFile by remember { mutableStateOf<ZipFileEntry?>(null) }
    var showApproveExportDialog by remember { mutableStateOf(false) }
    var searchQuery by remember(inspectedProject?.archiveName) { mutableStateOf("") }
    var activeFilter by remember(inspectedProject?.archiveName) { mutableStateOf(ZipFileFilter.ALL) }
    var visibleCount by remember(inspectedProject?.archiveName) { mutableIntStateOf(ZIP_PAGE_SIZE) }

    val filteredFiles = remember(inspectedProject, searchQuery, activeFilter) {
        inspectedProject?.let { filterZipFiles(it.files, searchQuery, activeFilter) }.orEmpty()
    }
    val displayedFiles = remember(filteredFiles, visibleCount) {
        filteredFiles.take(visibleCount)
    }

    val zipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "project.zip"
            onImportZip(uri, name)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp).testTag("apk_builder_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.Android, contentDescription = null, tint = LammaWarningAmber, modifier = Modifier.size(32.dp))
                Column {
                    Text("APK Builder • استيراد المشاريع", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("استيراد مشروع Android موجود (ZIP) للفحص والمراجعة الذكية فقط.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        // Honest build environment disclosure
        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = LammaWarningAmber)
                    Text(
                        text = "يدعم هذا القسم استيراد المشاريع الجاهزة فقط (ZIP) لفحص الملفات والأخطاء الأمنية ومراجعة الكود بالذكاء الاصطناعي. ترجمة ملف APK النهائي (Gradle Build) تتطلب خادم بناء/CI خارجياً ولا تتم داخل الهاتف مباشرة.",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            }
        }

        item {
            Button(
                onClick = { zipLauncher.launch(SafeFileSharing.ZIP_PICKER_MIME_TYPES) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = LammaWarningAmber, contentColor = Color(0xFF1F1300)),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("import_zip_button"),
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1F1300))
                else {
                    Icon(Icons.Filled.FolderZip, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("استيراد مشروع جاهز (ZIP)", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (inspectedProject != null) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(inspectedProject.archiveName, style = MaterialTheme.typography.titleMedium.copy(color = LammaCyanPulse))
                        Text(
                            "${inspectedProject.files.size} ملف قابل للعرض • ${inspectedProject.totalEntries} عنصر داخل الأرشيف • ${inspectedProject.findings.size} ملاحظة فحص ثابت",
                            style = MaterialTheme.typography.labelMedium.copy(color = LammaTextSecondary),
                        )
                        if (inspectedProject.truncatedAtLimit) {
                            Text(
                                "تنبيه: تم التوقف عند حد الأمان (600 عنصر) لحماية ذاكرة الهاتف، لذا قد لا تظهر العناصر بعد هذا الحد.",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber),
                                modifier = Modifier.testTag("zip_limit_warning"),
                            )
                        }
                        inspectedProject.findings.take(10).forEach { f ->
                            val clr = when (f.severity) {
                                "HIGH" -> LammaErrorNeon
                                "WARN" -> LammaWarningAmber
                                else -> LammaSoftLavender
                            }
                            Text("• [${f.severity}] ${f.filePath}: ${f.messageAr}", style = MaterialTheme.typography.bodySmall.copy(color = clr))
                        }
                        Button(
                            onClick = onRunAiReview,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_ai_code_review_button"),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("مراجعة ذكية واقتراح إصلاحات", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (aiReview.isNotBlank()) {
                item {
                    NeonGlassCard(borderColor = LammaNeonPurple, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("تقرير المراجعة الذكية", style = MaterialTheme.typography.titleSmall.copy(color = LammaNeonPurple, fontWeight = FontWeight.Bold))
                            Text(aiReview, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary))
                            OutlinedButton(
                                onClick = { showApproveExportDialog = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = LammaSoftLavender)
                                Spacer(Modifier.width(6.dp))
                                Text("اعتماد ونسخ تقرير الإصلاحات", color = LammaSoftLavender)
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "ملفات المشروع (عرض ${displayedFiles.size} من ${filteredFiles.size})",
                        style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        modifier = Modifier.testTag("zip_files_counter"),
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            visibleCount = ZIP_PAGE_SIZE
                        },
                        placeholder = { Text("ابحث باسم أو مسار الملف...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = LammaNeonPurple) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح البحث", tint = LammaTextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("zip_file_search_field"),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ZipFileFilter.entries) { f ->
                            FilterChip(
                                selected = activeFilter == f,
                                onClick = {
                                    activeFilter = f
                                    visibleCount = ZIP_PAGE_SIZE
                                },
                                label = { Text(f.labelAr) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LammaDeepPurpleContainer,
                                    selectedLabelColor = LammaCyanPulse,
                                ),
                                modifier = Modifier.testTag("zip_filter_${f.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            if (displayedFiles.isEmpty()) {
                item {
                    NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.25f), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.InsertDriveFile, contentDescription = null, tint = LammaTextMuted, modifier = Modifier.size(28.dp))
                            Text(
                                "لا توجد ملفات مطابقة للبحث أو الفلتر الحالي.",
                                style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                            )
                            if (searchQuery.isNotBlank() || activeFilter != ZipFileFilter.ALL) {
                                TextButton(onClick = {
                                    searchQuery = ""
                                    activeFilter = ZipFileFilter.ALL
                                }) {
                                    Text("مسح البحث وإظهار الكل", color = LammaCyanPulse)
                                }
                            }
                        }
                    }
                }
            } else {
                items(displayedFiles, key = { it.path }) { file ->
                    NeonGlassCard(
                        onClick = { selectedFile = file },
                        borderColor = if (file.isTextPreviewable) LammaCyanPulse.copy(alpha = 0.3f) else LammaNeonPurple.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (file.isTextPreviewable) Icons.Filled.Description else Icons.Filled.InsertDriveFile,
                                contentDescription = if (file.isTextPreviewable) "ملف نصي قابل للمعاينة" else "ملف بدون معاينة نصية",
                                tint = if (file.isTextPreviewable) LammaCyanPulse else LammaTextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    file.path,
                                    style = MaterialTheme.typography.labelMedium.copy(color = LammaTextPrimary),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (file.isTextPreviewable) "معاينة نصية متاحة" else "اضغط لعرض التفاصيل",
                                    style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                                )
                            }
                            Text(
                                SafeFileSharing.formatFileSize(file.sizeBytes),
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                            )
                        }
                    }
                }

                if (filteredFiles.size > displayedFiles.size) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { visibleCount += ZIP_PAGE_SIZE },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("zip_show_more_button"),
                            ) {
                                val remaining = filteredFiles.size - displayedFiles.size
                                Text("عرض المزيد (+${minOf(ZIP_PAGE_SIZE, remaining)})", color = LammaCyanPulse)
                            }
                            TextButton(
                                onClick = { visibleCount = filteredFiles.size },
                                modifier = Modifier.height(48.dp).testTag("zip_show_all_button"),
                            ) {
                                Text("عرض الكل (${filteredFiles.size})", color = LammaSoftLavender)
                            }
                        }
                    }
                }
            }
        }

        item { Text("تقارير المشاريع المحفوظة (${savedProjects.size})", style = MaterialTheme.typography.titleMedium) }
        if (savedProjects.isEmpty()) {
            item { Text("لم يتم استيراد أي مشروع بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
        } else {
            items(savedProjects, key = { it.id }) { proj ->
                NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.name, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                                Text("${proj.typeEnum.labelAr} • ${proj.status}", style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber))
                            }
                            IconButton(onClick = { onDeleteProject(proj.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = LammaErrorNeon)
                            }
                        }
                        if (proj.summary.isNotBlank()) Text(proj.summary, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }

    selectedFile?.let { file ->
        AlertDialog(
            onDismissRequest = { selectedFile = null },
            containerColor = LammaSurfaceElevated,
            title = { Text(file.path, style = MaterialTheme.typography.titleSmall) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "الحجم: ${SafeFileSharing.formatFileSize(file.sizeBytes)} • الامتداد: ${file.extension.ifBlank { "بدون امتداد" }}",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse),
                    )
                    if (file.snippet != null) {
                        Text(file.snippet.take(3500), style = MaterialTheme.typography.labelSmall.copy(color = LammaTextPrimary))
                    } else {
                        Text(
                            file.previewUnavailableReason
                                ?: "لا تتوفر معاينة نصية لهذا الملف.",
                            style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedFile = null }) {
                    Text("إغلاق", color = LammaNeonPurple)
                }
            },
        )
    }

    if (showApproveExportDialog) {
        AlertDialog(
            onDismissRequest = { showApproveExportDialog = false },
            containerColor = LammaSurfaceElevated,
            title = { Text("تأكيد اعتماد التقرير") },
            text = { Text("هل تريد نسخ اقتراحات الإصلاح إلى الحافظة لتطبيقها في مشروعك بعد مراجعتك؟") },
            confirmButton = {
                Button(onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("LAMMA APK Review", aiReview))
                    onShowMessage("تم نسخ التقرير بعد موافقتك.")
                    showApproveExportDialog = false
                }) { Text("موافقة ونسخ") }
            },
            dismissButton = { TextButton(onClick = { showApproveExportDialog = false }) { Text("إلغاء") } },
        )
    }
}

private fun queryDisplayName(context: Context, uri: android.net.Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()
