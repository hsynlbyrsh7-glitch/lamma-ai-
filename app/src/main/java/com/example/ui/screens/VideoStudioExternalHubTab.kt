package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.video.ExternalConnectionType
import com.example.data.video.ExternalEngineConfig
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceBorder
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber
import java.util.UUID

/**
 * «ربط المحركات الخارجية» / External Engines Hub.
 * Allows securely linking REST API, Gradio API, and Hugging Face Space video engines
 * with Keystore-encrypted optional API keys, real connection testing, real MP4 generation testing,
 * enable/disable toggle, edit, and confirmed delete.
 */
@Composable
fun VideoStudioExternalHubTab(
    engines: List<ExternalEngineConfig>,
    busyEngineId: String?,
    onSaveEngine: (ExternalEngineConfig, String?) -> Unit,
    onTestConnection: (ExternalEngineConfig) -> Unit,
    onTestGenerateVideo: (ExternalEngineConfig) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onDeleteEngine: (String) -> Unit,
    onUseEngineInStudio: (ExternalEngineConfig) -> Unit,
) {
    var showForm by remember { mutableStateOf(false) }
    var editingConfig by remember { mutableStateOf<ExternalEngineConfig?>(null) }
    var pendingDelete by remember { mutableStateOf<ExternalEngineConfig?>(null) }

    // Form state
    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var endpointNameInput by remember { mutableStateOf("predict") }
    var apiKeyInput by remember { mutableStateOf("") }
    var resInput by remember { mutableStateOf("حسب المحرك الخارجي") }
    var durInput by remember { mutableStateOf("1–5 ث") }
    var quotaInput by remember { mutableStateOf("خارجي / مجاني أو حسب خطتك") }
    var selectedType by remember { mutableStateOf(ExternalConnectionType.GRADIO_API) }

    fun openNewForm(defaultType: ExternalConnectionType) {
        editingConfig = null
        nameInput = ""
        urlInput = ""
        endpointNameInput = if (defaultType == ExternalConnectionType.REST_API) "" else "predict"
        apiKeyInput = ""
        resInput = "حسب المحرك الخارجي"
        durInput = "1–5 ث"
        quotaInput = "خارجي / حسب خطتك"
        selectedType = defaultType
        showForm = true
    }

    fun openEditForm(cfg: ExternalEngineConfig) {
        editingConfig = cfg
        nameInput = cfg.name
        urlInput = cfg.endpointUrl
        endpointNameInput = cfg.apiEndpointName
        apiKeyInput = "" // Never repopulate plaintext secrets
        resInput = cfg.declaredResolution
        durInput = cfg.declaredDurationLabel
        quotaInput = cfg.quotaNote
        selectedType = cfg.connectionType
        showForm = true
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("external_engines_hub_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header Card
        item {
            Surface(
                color = LammaSurfaceDark,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(listOf(LammaNeonPurple, LammaCyanPulse))
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "ربط المحركات الخارجية",
                                style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.ExtraBold),
                            )
                            Text(
                                "External Engines Hub • REST / Gradio / Hugging Face",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                            )
                        }
                    }

                    Surface(
                        color = LammaDeepObsidian,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, LammaSuccessNeon.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = LammaSuccessNeon, modifier = Modifier.size(16.dp))
                            Text(
                                "المفاتيح اختيارية وتُحفظ مشفّرة بـ Android Keystore خارج ملف APK. اتصال HTTPS فقط.",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                            )
                        }
                    }

                    // Primary Actions: Add Engine & Connect via API
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { openNewForm(ExternalConnectionType.HUGGING_FACE) },
                            colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ext_add_engine_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إضافة محرك جديد", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { openNewForm(ExternalConnectionType.REST_API) },
                            border = BorderStroke(1.dp, LammaCyanPulse),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ext_connect_api_button"),
                        ) {
                            Icon(Icons.Filled.Api, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ربط عبر API", color = LammaCyanPulse, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Inline Add / Edit Form Card
        if (showForm) {
            item {
                Surface(
                    color = LammaSurfaceElevated,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.4.dp, LammaMagentaGlow.copy(alpha = 0.75f)),
                    modifier = Modifier.fillMaxWidth().testTag("ext_engine_form_card"),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            if (editingConfig == null) "إضافة محرك فيديو خارجي" else "تعديل المحرك: ${editingConfig?.name}",
                            style = MaterialTheme.typography.titleSmall.copy(color = Color.White, fontWeight = FontWeight.Bold),
                        )

                        // Connection Type Selector
                        Text("نوع الاتصال:", style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ExternalConnectionType.entries.forEach { type ->
                                FilterChip(
                                    selected = selectedType == type,
                                    onClick = { selectedType = type },
                                    label = { Text(type.labelAr, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LammaElectricViolet,
                                        selectedLabelColor = Color.White,
                                        containerColor = LammaDeepObsidian,
                                        labelColor = LammaTextSecondary,
                                    ),
                                    modifier = Modifier.testTag("ext_type_${type.id}"),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it.take(60) },
                            label = { Text("اسم المحرك") },
                            placeholder = { Text("مثال: Wan 2.2 Kaggle أو My Video API") },
                            singleLine = true,
                            colors = extFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("ext_engine_name_input"),
                        )

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it.take(260) },
                            label = {
                                Text(
                                    when (selectedType) {
                                        ExternalConnectionType.HUGGING_FACE -> "API Endpoint أو owner/space-name"
                                        ExternalConnectionType.GRADIO_API -> "API Endpoint (HTTPS)"
                                        ExternalConnectionType.REST_API -> "API Endpoint (HTTPS POST)"
                                    }
                                )
                            },
                            placeholder = {
                                Text(
                                    when (selectedType) {
                                        ExternalConnectionType.HUGGING_FACE -> "Lightricks/LTX-2.5"
                                        ExternalConnectionType.GRADIO_API -> "https://example.trycloudflare.com"
                                        ExternalConnectionType.REST_API -> "https://api.example.com/v1/video"
                                    }
                                )
                            },
                            singleLine = true,
                            colors = extFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("ext_engine_url_input"),
                        )

                        if (selectedType != ExternalConnectionType.REST_API) {
                            OutlinedTextField(
                                value = endpointNameInput,
                                onValueChange = { endpointNameInput = it.take(64) },
                                label = { Text("اسم مسار Gradio (مثل predict أو text_to_video)") },
                                singleLine = true,
                                colors = extFieldColors(),
                                modifier = Modifier.fillMaxWidth().testTag("ext_endpoint_name_input"),
                            )
                        }

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it.take(260) },
                            label = {
                                Text(
                                    if (editingConfig?.hasApiKey == true) {
                                        "API Key اختياري (مفتاح محفوظ مشفّراً — اتركه فارغاً للإبقاء)"
                                    } else {
                                        "API Key اختياري (يُشفّر بـ Keystore خارج APK)"
                                    }
                                )
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = extFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("ext_api_key_input"),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = resInput,
                                onValueChange = { resInput = it.take(40) },
                                label = { Text("الدقة المتوقعة") },
                                singleLine = true,
                                colors = extFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = durInput,
                                onValueChange = { durInput = it.take(24) },
                                label = { Text("المدة") },
                                singleLine = true,
                                colors = extFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        OutlinedTextField(
                            value = quotaInput,
                            onValueChange = { quotaInput = it.take(60) },
                            label = { Text("وصف الحصة (مجاني / محدود)") },
                            singleLine = true,
                            colors = extFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val base = editingConfig
                                    val cfg = ExternalEngineConfig(
                                        id = base?.id ?: "ext_${UUID.randomUUID().toString().take(10)}",
                                        name = nameInput.trim(),
                                        endpointUrl = urlInput.trim(),
                                        connectionType = selectedType,
                                        apiEndpointName = endpointNameInput.trim().ifBlank { "predict" },
                                        enabled = base?.enabled ?: true,
                                        declaredResolution = resInput.trim().ifBlank { "حسب المحرك الخارجي" },
                                        declaredDurationLabel = durInput.trim().ifBlank { "1–5 ث" },
                                        quotaNote = quotaInput.trim().ifBlank { "خارجي" },
                                        hasApiKey = (base?.hasApiKey == true) || apiKeyInput.trim().isNotEmpty(),
                                        // Reset verification whenever endpoint/type changes so we never lie!
                                        connectionVerified = if (base != null && base.endpointUrl == urlInput.trim() && base.connectionType == selectedType) {
                                            base.connectionVerified
                                        } else false,
                                        mp4Verified = if (base != null && base.endpointUrl == urlInput.trim() && base.connectionType == selectedType) {
                                            base.mp4Verified
                                        } else false,
                                        lastTestStatusAr = if (base != null && base.endpointUrl == urlInput.trim() && base.connectionType == selectedType) {
                                            base.lastTestStatusAr
                                        } else "لم يُختَبَر الاتصال بعد.",
                                        createdAtMs = base?.createdAtMs ?: System.currentTimeMillis(),
                                    )
                                    onSaveEngine(cfg, apiKeyInput.trim().takeIf { it.isNotEmpty() })
                                    showForm = false
                                    editingConfig = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ext_save_engine_button"),
                            ) {
                                Text("حفظ المحرك", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    showForm = false
                                    editingConfig = null
                                },
                                border = BorderStroke(1.dp, LammaSurfaceBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("إلغاء", color = LammaSoftLavender)
                            }
                        }
                    }
                }
            }
        }

        // Empty State or Linked External Engines List
        if (engines.isEmpty()) {
            item {
                Surface(
                    color = LammaSurfaceDark,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(38.dp))
                        Text(
                            "لا توجد محركات خارجية مربوطة بعد",
                            style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        )
                        Text(
                            "استخدم «إضافة محرك جديد» أو «ربط عبر API» لربط Wan 2.2 (عبر Kaggle/Colab Tunnel) أو أي REST / Gradio / Hugging Face Space.",
                            style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted),
                        )
                    }
                }
            }
        } else {
            items(engines, key = { it.id }) { cfg ->
                ExternalEngineCard(
                    config = cfg,
                    isBusy = busyEngineId == cfg.id,
                    onTestConnection = { onTestConnection(cfg) },
                    onTestGenerate = { onTestGenerateVideo(cfg) },
                    onEdit = { openEditForm(cfg) },
                    onDelete = { pendingDelete = cfg },
                    onToggleEnabled = { enable -> onSetEnabled(cfg.id, enable) },
                    onUseInStudio = { onUseEngineInStudio(cfg) },
                )
            }
        }
    }

    // Confirmed Delete Dialog
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = LammaSurfaceDark,
            title = { Text("تأكيد حذف الربط", color = LammaTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "هل أنت متأكد من حذف ربط المحرك «${target.name}» ومفتاحه المشفّر؟ لن تتأثر المشاريع المحفوظة أو قسم الصوت.",
                    style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEngine(target.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LammaErrorNeon),
                    modifier = Modifier.height(48.dp).testTag("ext_confirm_delete_button"),
                ) {
                    Text("حذف الربط", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("إلغاء", color = LammaSoftLavender)
                }
            },
        )
    }
}

@Composable
private fun ExternalEngineCard(
    config: ExternalEngineConfig,
    isBusy: Boolean,
    onTestConnection: () -> Unit,
    onTestGenerate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onUseInStudio: () -> Unit,
) {
    val badgeColor = when {
        config.mp4Verified -> LammaSuccessNeon
        config.connectionVerified -> LammaCyanPulse
        !config.enabled -> LammaTextMuted
        else -> LammaWarningAmber
    }
    val badgeLabel = when {
        config.mp4Verified -> "عامل (MP4 مُثبت)"
        config.connectionVerified -> "متصل (اختبر MP4)"
        !config.enabled -> "متوقف"
        else -> "غير مُتحقّق بعد"
    }

    Surface(
        color = LammaSurfaceDark,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("ext_engine_card_${config.id}"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        config.name,
                        style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${config.connectionType.labelAr} • ${config.endpointUrl}",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        badgeLabel,
                        color = badgeColor,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Specs & Key status row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ExtSpecChip(config.displayResolutionLabel)
                ExtSpecChip(config.declaredDurationLabel)
                ExtSpecChip(config.quotaNote)
                if (config.hasApiKey) ExtSpecChip("🔑 مفتاح مشفّر")
            }

            Text(
                config.lastTestStatusAr,
                style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            // Test Connection & Test Video Generation
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onTestConnection,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, LammaCyanPulse),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ext_test_conn_${config.id}"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(color = LammaCyanPulse, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Filled.WifiTethering, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("اختبار الاتصال", color = LammaCyanPulse, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = onTestGenerate,
                    enabled = !isBusy && config.enabled,
                    border = BorderStroke(1.dp, LammaMagentaGlow),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ext_test_gen_${config.id}"),
                ) {
                    Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("اختبار توليد فيديو", color = LammaSoftLavender, style = MaterialTheme.typography.labelSmall)
                }
            }

            // Enable/Disable | Edit | Delete
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                if (config.enabled) {
                    OutlinedButton(
                        onClick = { onToggleEnabled(false) },
                        border = BorderStroke(1.dp, LammaWarningAmber.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ext_disable_engine_${config.id}"),
                    ) {
                        Icon(Icons.Filled.PauseCircle, contentDescription = null, tint = LammaWarningAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إيقاف المحرك", color = LammaWarningAmber, style = MaterialTheme.typography.labelSmall)
                    }
                } else {
                    Button(
                        onClick = { onToggleEnabled(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = LammaSuccessNeon.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ext_enable_engine_${config.id}"),
                    ) {
                        Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = LammaSuccessNeon, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تفعيل المحرك", color = LammaSuccessNeon, style = MaterialTheme.typography.labelSmall)
                    }
                }

                OutlinedButton(
                    onClick = onEdit,
                    border = BorderStroke(1.dp, LammaSoftLavender.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp).testTag("ext_edit_engine_${config.id}"),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "تعديل المحرك", tint = LammaSoftLavender, modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = onDelete,
                    border = BorderStroke(1.dp, LammaErrorNeon.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp).testTag("ext_delete_engine_${config.id}"),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "حذف الربط", tint = LammaErrorNeon, modifier = Modifier.size(16.dp))
                }
            }

            if (config.enabled) {
                Button(
                    onClick = onUseInStudio,
                    colors = ButtonDefaults.buttonColors(containerColor = LammaElectricViolet),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ext_use_engine_${config.id}"),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("استخدامه الآن في الاستوديو", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ExtSpecChip(text: String) {
    Surface(
        color = LammaDeepObsidian,
        border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text,
            color = LammaSoftLavender,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun extFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LammaNeonPurple,
    unfocusedBorderColor = LammaSurfaceBorder.copy(alpha = 0.45f),
    focusedTextColor = LammaTextPrimary,
    unfocusedTextColor = LammaTextPrimary,
    focusedLabelColor = LammaSoftLavender,
    unfocusedLabelColor = LammaTextMuted,
    focusedContainerColor = LammaDeepObsidian,
    unfocusedContainerColor = LammaDeepObsidian,
)
