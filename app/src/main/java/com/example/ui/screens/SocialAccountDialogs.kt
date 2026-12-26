package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BrokerPublishRequest
import com.example.data.SocialPlatform
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun YouTubeUploadApprovalDialog(
    onDismiss: () -> Unit,
    onApproveUpload: (Uri, String, String, String) -> Unit,
) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf("private") }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) selectedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LammaSurfaceElevated,
        title = { Text("تجهيز وموافقة رفع فيديو إلى YouTube") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "لن يتم رفع أي فيديو إلا بعد ضغطك على «أوافق وارفع الآن». الافتراضي «خاص» لحماية القناة.",
                    style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber),
                )
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("youtube_pick_video_button"),
                ) {
                    Icon(Icons.Filled.VideoLibrary, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (selectedUri == null) "اختيار فيديو من الجهاز (Photo Picker)" else "تم اختيار فيديو ✓ (اضغط للتغيير)",
                        color = if (selectedUri == null) LammaSoftLavender else LammaSuccessNeon,
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 100) title = it },
                    label = { Text("عنوان الفيديو (إلزامي)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("youtube_upload_title_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 5000) description = it },
                    label = { Text("الوصف (اختياري)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("الخصوصية:", style = MaterialTheme.typography.labelMedium.copy(color = LammaTextSecondary))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "private" to "خاص",
                        "unlisted" to "غير مدرج",
                        "public" to "عام",
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = privacy == value,
                            onClick = { privacy = value },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val uri = selectedUri ?: return@Button
                    onApproveUpload(uri, title.trim(), description.trim(), privacy)
                },
                enabled = selectedUri != null && title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                modifier = Modifier.height(48.dp).testTag("youtube_confirm_upload_button"),
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("أوافق وارفع الآن", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
        },
    )
}

@Composable
fun BrokerPublishApprovalDialog(
    platform: SocialPlatform,
    onDismiss: () -> Unit,
    onApprovePublish: (BrokerPublishRequest) -> Unit,
) {
    val kindOptions = remember(platform) {
        when (platform) {
            SocialPlatform.FACEBOOK -> listOf("text" to "نص", "photo" to "صورة", "video" to "فيديو")
            SocialPlatform.INSTAGRAM -> listOf("image" to "صورة", "reels" to "Reels")
            SocialPlatform.TIKTOK -> listOf("draft" to "مسودة Inbox", "direct" to "نشر مباشر (خاص)")
            else -> listOf("text" to "نص")
        }
    }
    var mediaKind by remember(platform) { mutableStateOf(kindOptions.first().first) }
    var title by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var mediaUrl by remember { mutableStateOf("") }

    val mediaRequired = when (platform) {
        SocialPlatform.INSTAGRAM, SocialPlatform.TIKTOK -> true
        SocialPlatform.FACEBOOK -> mediaKind in setOf("photo", "video")
        else -> false
    }
    val mediaValid = if (mediaRequired) {
        mediaUrl.trim().startsWith("https://")
    } else {
        mediaUrl.isBlank() || mediaUrl.trim().startsWith("https://")
    }
    val canSubmit = mediaValid && (mediaRequired || caption.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LammaSurfaceElevated,
        title = { Text("موافقة المالك للنشر على ${platform.labelAr}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (platform) {
                    SocialPlatform.INSTAGRAM -> Text(
                        "Instagram API يتطلب رابط وسائط HTTPS عام (صورة أو فيديو Reels) متاح للوصول من خوادم Meta.",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber),
                    )
                    SocialPlatform.TIKTOK -> Text(
                        "التطبيقات غير المدققة لدى TikTok تُجبر على النشر بخصوصية «خاص لنفسي» (SELF_ONLY) أو الإرسال كمسودة Inbox التزاماً بسياسة المنصة.",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber),
                    )
                    else -> Text(
                        "سيُرسل الطلب عبر خادم OAuth Broker الآمن بعد تأكيدك الصريح.",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                    )
                }
                Text("نوع المحتوى:", style = MaterialTheme.typography.labelMedium.copy(color = LammaTextSecondary))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    kindOptions.forEach { (value, label) ->
                        FilterChip(
                            selected = mediaKind == value,
                            onClick = { mediaKind = value },
                            label = { Text(label) },
                            modifier = Modifier.testTag("broker_media_kind_${platform.name.lowercase()}_$value"),
                        )
                    }
                }
                if (platform == SocialPlatform.TIKTOK || (platform == SocialPlatform.FACEBOOK && mediaKind == "video")) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= 150) title = it },
                        label = { Text("عنوان الفيديو") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 2200) caption = it },
                    label = { Text("نص المنشور / الوصف") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("broker_publish_caption_input"),
                )
                OutlinedTextField(
                    value = mediaUrl,
                    onValueChange = { if (it.length <= 600) mediaUrl = it },
                    label = { Text(if (mediaRequired) "رابط الوسائط HTTPS (إلزامي)" else "رابط وسائط HTTPS (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("broker_publish_media_input"),
                )
                if (!mediaValid) {
                    Text(
                        "يجب أن يبدأ رابط الوسائط بـ https://",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApprovePublish(
                        BrokerPublishRequest(
                            caption = caption.trim(),
                            mediaHttpsUrl = mediaUrl.trim(),
                            title = title.trim(),
                            mediaKind = mediaKind,
                            tiktokPrivacy = "SELF_ONLY",
                        ),
                    )
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                modifier = Modifier.height(48.dp).testTag("broker_confirm_publish_button"),
            ) { Text("أوافق وانشر", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
        },
    )
}

@Composable
fun DisconnectConfirmDialog(
    platform: SocialPlatform,
    onDismiss: () -> Unit,
    onConfirmDisconnect: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LammaSurfaceElevated,
        title = { Text("فصل حساب ${platform.labelAr} وسحب الصلاحيات") },
        text = {
            val detail = if (platform == SocialPlatform.YOUTUBE) {
                "سيتم إرسال طلب سحب تفويض OAuth إلى Google وحذف الرمز المشفر من هذا الجهاز فوراً."
            } else {
                "سيتم إرسال طلب سحب وحذف رموز المنصة من خادم OAuth Broker وتحديث حالة الاتصال."
            }
            Text(detail, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
        },
        confirmButton = {
            Button(
                onClick = onConfirmDisconnect,
                colors = ButtonDefaults.buttonColors(containerColor = LammaErrorNeon, contentColor = Color.White),
                modifier = Modifier.height(48.dp).testTag("confirm_disconnect_button"),
            ) {
                Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تأكيد الفصل والسحب", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
        },
    )
}
