package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.IdeaLabMode
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary

@Composable
fun IdeaLabScreen(
    isBusy: Boolean,
    outputText: String,
    activeMode: IdeaLabMode,
    onBack: () -> Unit,
    onRun: (mode: IdeaLabMode, ideaOrOptions: String, constraints: String) -> Unit,
    onSaveReport: (title: String, content: String) -> Unit,
    onSaveMemory: (title: String, content: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var selectedMode by remember { mutableStateOf(activeMode) }
    var ideaInput by remember { mutableStateOf("") }
    var constraintsInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("idea_lab_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("مختبر الأفكار", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("دراسة الجدوى، المخاطر والتكاليف، مقارنة الحلول، وخارطة التنفيذ", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(IdeaLabMode.entries) { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                        label = { Text(mode.labelAr) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaMagentaGlow,
                        ),
                        modifier = Modifier.testTag("idea_lab_mode_${mode.name.lowercase()}"),
                    )
                }
            }
        }

        item {
            NeonGlassCard(borderColor = LammaMagentaGlow.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(selectedMode.labelAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text(selectedMode.descriptionAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    OutlinedTextField(
                        value = ideaInput,
                        onValueChange = { ideaInput = it },
                        label = { Text(if (selectedMode == IdeaLabMode.COMPARE_SOLUTIONS) "اذكر الخيارات أو البدائل للمقارنة" else "اشرح الفكرة أو المشروع بالتفصيل") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("idea_lab_input"),
                    )
                    OutlinedTextField(
                        value = constraintsInput,
                        onValueChange = { constraintsInput = it },
                        label = { Text("القيود (ميزانية، وقت، فريق، سوق) — اختياري") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onRun(selectedMode, ideaInput, constraintsInput) },
                        enabled = !isBusy && ideaInput.trim().length >= 8,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaMagentaGlow, contentColor = Color(0xFF1A0024)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("idea_lab_run_button"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1A0024))
                            Spacer(Modifier.width(8.dp))
                            Text("جاري التحليل...", fontWeight = FontWeight.Bold)
                        } else {
                            Text("تشغيل ${selectedMode.labelAr}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (outputText.isNotBlank()) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.75f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("تقرير مختبر الأفكار", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                        Text(outputText, style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("idea_lab", outputText))
                                    onShowMessage("تم نسخ التقرير.")
                                },
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                                Spacer(Modifier.width(4.dp))
                                Text("نسخ", color = LammaSoftLavender)
                            }
                            TextButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, outputText)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "مشاركة دراسة الفكرة"))
                                },
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة", color = LammaCyanPulse)
                            }
                            TextButton(
                                onClick = {
                                    onSaveReport("مختبر الأفكار — ${selectedMode.labelAr}: ${ideaInput.take(40)}", outputText)
                                },
                                modifier = Modifier.testTag("idea_lab_save_button"),
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaNeonPurple)
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ التقرير", color = LammaNeonPurple)
                            }
                        }
                        TextButton(onClick = { onSaveMemory("فكرة (${selectedMode.labelAr}): ${ideaInput.take(40)}", outputText) }) {
                            Text("حفظ في ذاكرة LAMMA_BRAIN", color = LammaSuccessNeon, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}
