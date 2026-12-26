package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.SafeFileSharing
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber
import java.io.File

@Composable
private fun MissingMediaFileCard(
    filePath: String,
    mediaLabelAr: String,
    testTag: String,
) {
    val fileName = remember(filePath) { File(filePath).name.ifBlank { filePath } }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LammaDeepObsidian)
            .border(1.dp, LammaWarningAmber.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.BrokenImage,
            contentDescription = "ملف الوسائط غير متوفر",
            tint = LammaWarningAmber,
            modifier = Modifier.size(22.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "تعذر العثور على ملف $mediaLabelAr على الجهاز",
                style = MaterialTheme.typography.labelMedium.copy(color = LammaWarningAmber, fontWeight = FontWeight.Bold),
            )
            Text(
                "اسم الملف: $fileName — قد يكون تم نقله أو تنظيفه. أعد التوليد للحصول على نسخة جديدة.",
                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
            )
        }
    }
}

@Composable
internal fun LocalPosterPreview(
    filePath: String,
    height: Dp = 210.dp,
) {
    if (filePath.isBlank()) return
    val context = LocalContext.current
    val file = remember(filePath) { File(filePath) }
    if (!file.exists()) {
        MissingMediaFileCard(
            filePath = filePath,
            mediaLabelAr = "الصورة",
            testTag = "missing_poster_card",
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AsyncImage(
            model = file,
            contentDescription = "معاينة الصورة الإعلانية",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(14.dp))
                .background(LammaDeepObsidian),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "ملف PNG جاهز • ${SafeFileSharing.formatFileSize(file.length())}",
                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    SafeFileSharing.sharePrivateFile(
                        context = context,
                        file = file,
                        mimeType = "image/png",
                        chooserTitle = "مشاركة أو حفظ الصورة",
                    ).onFailure { err ->
                        Toast.makeText(
                            context,
                            err.localizedMessage ?: "تعذرت مشاركة الصورة.",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                modifier = Modifier.testTag("share_poster_button"),
            ) {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = "مشاركة أو حفظ الصورة",
                    tint = LammaCyanPulse,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun LocalVideoPlayerPreview(
    filePath: String,
    audioNote: String = "",
    height: Dp = 250.dp,
) {
    if (filePath.isBlank()) return
    val context = LocalContext.current
    val file = remember(filePath) { File(filePath) }
    if (!file.exists()) {
        MissingMediaFileCard(
            filePath = filePath,
            mediaLabelAr = "الفيديو",
            testTag = "missing_video_card",
        )
        return
    }
    var playing by remember(filePath) { mutableStateOf(false) }
    var replayKey by remember(filePath) { mutableIntStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(14.dp))
                .background(LammaDeepObsidian),
            contentAlignment = Alignment.Center,
        ) {
            if (playing) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val mc = MediaController(ctx)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setVideoURI(Uri.fromFile(file))
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                            }
                        }
                    },
                    update = { vv ->
                        if (replayKey > 0) {
                            vv.seekTo(0)
                            vv.start()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(height),
                )
            } else {
                IconButton(onClick = { playing = true }) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "تشغيل معاينة الفيديو",
                        tint = LammaCyanPulse,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "فيديو MP4 حقيقي • ${SafeFileSharing.formatFileSize(file.length())}",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon, fontWeight = FontWeight.Bold),
                )
                if (audioNote.isNotBlank()) {
                    Text(audioNote, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                }
            }
            IconButton(
                onClick = {
                    SafeFileSharing.sharePrivateFile(
                        context = context,
                        file = file,
                        mimeType = "video/mp4",
                        chooserTitle = "مشاركة أو حفظ الفيديو",
                    ).onFailure { err ->
                        Toast.makeText(
                            context,
                            err.localizedMessage ?: "تعذرت مشاركة الفيديو.",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                modifier = Modifier.testTag("share_video_button"),
            ) {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = "مشاركة أو حفظ الفيديو",
                    tint = LammaCyanPulse,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = {
                playing = true
                replayKey++
            }) {
                Icon(Icons.Filled.Replay, contentDescription = "إعادة تشغيل", tint = LammaSoftLavender)
            }
        }
    }
}
