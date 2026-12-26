package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ActiveAiPlan
import com.example.data.ChatMessage
import com.example.data.DialectMode
import com.example.data.LammaAgent
import com.example.data.MemoryCategory
import com.example.data.TaskStatus
import com.example.data.UiState
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.components.LammaBrainAvatar
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaVoidBlack
import java.util.Locale

@Composable
fun ChatScreen(
    agent: LammaAgent,
    dialect: DialectMode,
    voiceEnabled: Boolean,
    messagesState: UiState<List<ChatMessage>>,
    isSending: Boolean,
    streamingText: String?,
    activePlan: ActiveAiPlan?,
    aiError: String?,
    pendingPrompt: String?,
    autoStartVoice: Boolean,
    onConsumePendingPrompt: () -> Unit,
    onConsumeAutoStartVoice: () -> Unit,
    onSelectAgent: (LammaAgent) -> Unit,
    onSelectDialect: (DialectMode) -> Unit,
    onNewChat: () -> Unit,
    onSendMessage: (String, Bitmap?) -> Unit,
    onCancelGeneration: () -> Unit,
    onRetryLast: () -> Unit,
    onDismissPlan: () -> Unit,
    onSaveToMemory: (String, String, MemoryCategory) -> Unit,
    onClearError: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val listState = rememberLazyListState()

    // Text-to-Speech engine for Arabic replies
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.forLanguageTag("ar-LY")
                ttsReady = true
            }
        }
        engine
    }
    DisposableEffect(Unit) {
        onDispose {
            tts?.stop()
            tts?.shutdown()
        }
    }

    // Android Zero-Permission Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            attachedBitmap = loadScaledBitmap(context, uri, maxDimension = 1024)
            if (attachedBitmap == null) {
                onShowMessage("تعذر قراءة الصورة المختارة.")
            }
        }
    }

    // Voice recognition launcher
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()?.trim()
        if (!spoken.isNullOrEmpty()) {
            inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
        }
    }

    fun launchSpeechRecognizer() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-LY")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "تكلّم مع LAMMA AI...")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            onShowMessage("خدمة التعرف الصوتي غير متاحة على هذا الجهاز.")
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSpeechRecognizer()
        } else {
            onShowMessage("صلاحية الميكروفون مطلوبة لاستخدام الأوامر الصوتية.")
        }
    }

    fun triggerVoiceInput() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            launchSpeechRecognizer()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(pendingPrompt) {
        if (!pendingPrompt.isNullOrBlank()) {
            inputText = pendingPrompt
            onConsumePendingPrompt()
        }
    }

    LaunchedEffect(autoStartVoice) {
        if (autoStartVoice) {
            onConsumeAutoStartVoice()
            triggerVoiceInput()
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messages.size, streamingText) {
        val totalCount = messages.size + if (streamingText != null) 1 else 0
        if (totalCount > 0) {
            listState.animateScrollToItem(totalCount - 1)
        }
    }

    // Auto-speak latest AI reply when voice replies are enabled
    var lastSpokenId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(messages.lastOrNull()?.id, voiceEnabled, ttsReady) {
        val last = messages.lastOrNull()
        if (voiceEnabled && ttsReady && last != null && !last.fromUser && last.id != lastSpokenId) {
            if (lastSpokenId != null) {
                tts?.speak(last.text.take(600), TextToSpeech.QUEUE_FLUSH, null, last.id)
            }
            lastSpokenId = last.id
        } else if (last != null && lastSpokenId == null) {
            lastSpokenId = last.id
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .imePadding(),
    ) {
        // Top Header with Digital Brain Identity + New Chat
        Surface(
            color = LammaDeepObsidian.copy(alpha = 0.92f),
            border = BorderStroke(0.5.dp, LammaNeonPurple.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LammaBrainAvatar(size = 44.dp, pulsing = isSending)
                        Column {
                            Text(
                                text = "LAMMA AI • ${agent.titleAr}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = LammaTextPrimary,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isSending) "يفكر ويصيغ الإجابة..." else "أسلوب: ${dialect.labelAr}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isSending) LammaNeonPurple else LammaSoftLavender,
                                ),
                            )
                        }
                    }

                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("new_chat_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddComment,
                            contentDescription = stringResource(id = R.string.cd_new_chat),
                            tint = LammaNeonPurple,
                        )
                    }
                }

                // Compact dialect switcher + agent selector chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(DialectMode.entries) { mode ->
                        FilterChip(
                            selected = dialect == mode,
                            onClick = { onSelectDialect(mode) },
                            label = {
                                Text(
                                    text = mode.badgeAr,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LammaDeepPurpleContainer,
                                selectedLabelColor = LammaSoftLavender,
                                containerColor = LammaSurfaceDark,
                                labelColor = LammaTextMuted,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = dialect == mode,
                                borderColor = LammaNeonPurple.copy(alpha = 0.25f),
                                selectedBorderColor = LammaNeonPurple,
                            ),
                            modifier = Modifier.testTag("dialect_chip_${mode.name.lowercase()}"),
                        )
                    }
                    items(LammaAgent.entries) { item ->
                        FilterChip(
                            selected = agent == item,
                            onClick = { onSelectAgent(item) },
                            label = {
                                Text(
                                    text = item.titleAr,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LammaElectricViolet.copy(alpha = 0.35f),
                                selectedLabelColor = LammaTextPrimary,
                                containerColor = LammaSurfaceDark,
                                labelColor = LammaTextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = agent == item,
                                borderColor = LammaNeonPurple.copy(alpha = 0.2f),
                                selectedBorderColor = LammaMagentaGlow,
                            ),
                        )
                    }
                }
            }
        }

        // Messages Area
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (messagesState is UiState.Loading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = LammaNeonPurple)
                    }
                }
            } else if (messages.isEmpty() && streamingText == null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LammaBrainAvatar(size = 96.dp, pulsing = true)
                        Text(
                            text = "أهلين بيك في LAMMA AI",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            text = "اسألني باللهجة الليبية أو الفصحى، أو أرفق صورة، أو استخدم صوتك.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = LammaTextSecondary,
                            ),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val suggestions = listOf(
                            "شن الجو؟ عطيني خطة بسيطة لتنظيم يومي",
                            "اكتبلي بوست إعلاني بلهجة ليبية راقية لمتجر إلكتروني",
                            "اشرحلي فكرة تطبيق أندرويد بالذكاء الاصطناعي",
                            "لخصلي أهم مهارات البرمجة للمبتدئين",
                        )
                        suggestions.forEach { prompt ->
                            NeonGlassCard(
                                onClick = { inputText = prompt },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = LammaNeonPurple,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = LammaTextPrimary,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        onCopy = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("LAMMA AI", msg.text))
                            onShowMessage("تم نسخ النص.")
                        },
                        onShare = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, msg.text)
                            }
                            context.startActivity(Intent.createChooser(intent, "مشاركة رد LAMMA AI"))
                        },
                        onSpeak = {
                            if (ttsReady) {
                                tts?.speak(msg.text.take(800), TextToSpeech.QUEUE_FLUSH, null, msg.id)
                            } else {
                                onShowMessage("محرك القراءة الصوتية غير جاهز بعد.")
                            }
                        },
                        onSaveMemory = {
                            onSaveToMemory(
                                msg.text.replace('\n', ' ').take(48),
                                msg.text.take(1500),
                                MemoryCategory.NOTE,
                            )
                        },
                    )
                }

                if (streamingText != null) {
                    item(key = "streaming_bubble") {
                        StreamingAiBubble(
                            text = streamingText.ifEmpty { "جاري التفكير..." },
                        )
                    }
                }
            }

            if (activePlan != null) {
                item(key = "active_plan_card") {
                    NeonGlassCard(
                        borderColor = LammaCyanPulse.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (activePlan.running) "خطة التنفيذ الجارية..." else "ملخص خطة الأدوات",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = LammaCyanPulse,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                if (!activePlan.running) {
                                    TextButton(onClick = onDismissPlan) {
                                        Text("إخفاء", color = LammaTextSecondary)
                                    }
                                }
                            }
                            activePlan.steps.forEach { step ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val dotColor = when (step.status) {
                                        TaskStatus.DONE -> LammaSuccessNeon
                                        TaskStatus.RUNNING -> LammaNeonPurple
                                        TaskStatus.FAILED -> LammaErrorNeon
                                        else -> LammaTextMuted
                                    }
                                    Text("●", color = dotColor, style = MaterialTheme.typography.labelMedium)
                                    Column {
                                        Text(
                                            text = "${step.stepTitle} (${step.toolName})",
                                            style = MaterialTheme.typography.labelMedium.copy(color = LammaTextPrimary),
                                        )
                                        if (step.output.isNotBlank()) {
                                            Text(
                                                text = step.output.take(180),
                                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                                            )
                                        }
                                    }
                                }
                            }
                            if (activePlan.finalNote.isNotBlank()) {
                                Text(
                                    text = activePlan.finalNote,
                                    style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                                )
                            }
                        }
                    }
                }
            }

            if (!aiError.isNullOrBlank()) {
                item(key = "error_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LammaErrorNeon.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, LammaErrorNeon.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = aiError,
                                style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = onRetryLast) {
                                    Text("إعادة المحاولة", color = LammaNeonPurple, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = onClearError) {
                                    Text("إغلاق", color = LammaSoftLavender)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer Bar
        Surface(
            color = LammaDeepObsidian.copy(alpha = 0.96f),
            border = BorderStroke(0.8.dp, LammaNeonPurple.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(visible = attachedBitmap != null) {
                    attachedBitmap?.let { bmp ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.size(56.dp)) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "الصورة المرفقة",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, LammaNeonPurple, RoundedCornerShape(12.dp)),
                                )
                            }
                            Text(
                                text = "صورة جاهزة للتحليل",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = LammaSoftLavender,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { attachedBitmap = null }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "إزالة الصورة",
                                    tint = LammaTextSecondary,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isSending,
                        modifier = Modifier.testTag("attach_image_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = stringResource(id = R.string.cd_attach_image),
                            tint = LammaSoftLavender,
                        )
                    }

                    IconButton(
                        onClick = { triggerVoiceInput() },
                        enabled = !isSending,
                        modifier = Modifier.testTag("voice_input_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = stringResource(id = R.string.cd_voice_input),
                            tint = LammaNeonPurple,
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = "اكتب سؤالك بالعربي أو الليبي...",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = LammaTextMuted,
                                ),
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LammaNeonPurple,
                            unfocusedBorderColor = LammaNeonPurple.copy(alpha = 0.35f),
                            focusedContainerColor = LammaSurfaceElevated,
                            unfocusedContainerColor = LammaSurfaceDark,
                            focusedTextColor = LammaTextPrimary,
                            unfocusedTextColor = LammaTextPrimary,
                            cursorColor = LammaNeonPurple,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field"),
                    )

                    val canSend = (inputText.isNotBlank() || attachedBitmap != null) && !isSending
                    Surface(
                        onClick = {
                            if (isSending) {
                                onCancelGeneration()
                            } else if (canSend) {
                                val textToSend = inputText
                                val imageToSend = attachedBitmap
                                inputText = ""
                                attachedBitmap = null
                                onSendMessage(textToSend, imageToSend)
                            }
                        },
                        enabled = canSend || isSending,
                        shape = CircleShape,
                        color = when {
                            isSending -> LammaErrorNeon
                            canSend -> LammaNeonPurple
                            else -> LammaSurfaceElevated
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_message_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSending) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "إيقاف التنفيذ",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(id = R.string.cd_send_message),
                                    tint = if (canSend) Color(0xFF140024) else LammaTextMuted,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSpeak: () -> Unit,
    onSaveMemory: () -> Unit,
) {
    if (message.fromUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 6.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp,
                ),
                color = LammaElectricViolet.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, LammaMagentaGlow.copy(alpha = 0.55f)),
                modifier = Modifier.widthIn(max = 310.dp),
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge.copy(color = LammaTextPrimary),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 20.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp,
                ),
                color = LammaSurfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            LammaNeonPurple.copy(alpha = 0.65f),
                            LammaElectricViolet.copy(alpha = 0.25f),
                        )
                    )
                ),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge.copy(color = LammaTextPrimary),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = stringResource(id = R.string.cd_copy_message),
                                tint = LammaTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = onSpeak) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = stringResource(id = R.string.cd_speak_message),
                                tint = LammaNeonPurple,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = onSaveMemory) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdd,
                                contentDescription = stringResource(id = R.string.cd_save_memory),
                                tint = LammaSoftLavender,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(id = R.string.cd_share_message),
                                tint = LammaMagentaGlow,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            LammaBrainAvatar(size = 34.dp)
        }
    }
}

@Composable
private fun StreamingAiBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp,
            ),
            color = LammaSurfaceDark,
            border = BorderStroke(1.2.dp, LammaNeonPurple),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge.copy(color = LammaTextPrimary),
                    modifier = Modifier.weight(1f, fill = false),
                )
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = LammaNeonPurple,
                    strokeWidth = 2.dp,
                )
            }
        }
        LammaBrainAvatar(size = 34.dp, pulsing = true)
    }
}

private fun loadScaledBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? = try {
    val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
            decoder.isMutableRequired = false
        }
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
    val w = raw.width
    val h = raw.height
    if (w <= maxDimension && h <= maxDimension) {
        raw
    } else {
        val ratio = maxDimension.toFloat() / maxOf(w, h).toFloat()
        Bitmap.createScaledBitmap(raw, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }
} catch (_: Exception) {
    null
}
