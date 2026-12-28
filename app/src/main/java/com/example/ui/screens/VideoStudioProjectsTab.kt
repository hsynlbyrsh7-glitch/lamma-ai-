package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SafeFileSharing
import com.example.data.video.VideoStudioProject
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceBorder
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VideoStudioProjectsTab(
    projects: List<VideoStudioProject>,
    onNewProject: () -> Unit,
    onOpenProject: (VideoStudioProject) -> Unit,
    onShareVideo: (File) -> Unit,
    onExportVideo: (File) -> Unit,
    onDeleteProject: (String) -> Unit,
) {
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag("video_studio_projects_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "المشاريع المحفوظة محلياً (${projects.size})",
                    style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                )
                Button(
                    onClick = onNewProject,
                    colors = ButtonDefaults.buttonColors(containerColor = LammaElectricViolet),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("video_studio_new_project_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("مشروع جديد", color = Color.White)
                }
            }
        }

        if (projects.isEmpty()) {
            item {
                Surface(
                    color = LammaSurfaceDark,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.4f)),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Movie, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(40.dp))
                        Text(
                            "لا توجد مشاريع فيديو محفوظة بعد",
                            style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        )
                        Text(
                            "ولّد أول فيديو لك من تبويب (توليد الفيديو) وسيُحفظ تلقائياً على جهازك.",
                            style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted),
                        )
                    }
                }
            }
        } else {
            items(projects, key = { it.id }) { proj ->
                val videoFile = proj.activeVideoPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
                Surface(
                    color = LammaSurfaceDark,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("video_project_card_${proj.id}"),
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
                                    proj.title,
                                    style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    "${proj.displayResolutionLabel} • ${dateFmt.format(Date(proj.updatedAtMs))}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                                )
                            }
                            if (proj.hasMuxedAudio) {
                                Surface(
                                    color = LammaSuccessNeon.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = LammaSuccessNeon, modifier = Modifier.size(14.dp))
                                        Text("AAC", color = LammaSuccessNeon, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        if (proj.prompt.isNotBlank()) {
                            Text(
                                proj.prompt.take(140),
                                style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                            )
                        }
                        if (proj.videoEngineLabel.isNotBlank() || videoFile != null) {
                            Text(
                                buildString {
                                    if (proj.videoEngineLabel.isNotBlank()) append("المحرك: ${proj.videoEngineLabel}")
                                    if (videoFile != null) {
                                        if (isNotEmpty()) append(" • ")
                                        append(SafeFileSharing.formatFileSize(videoFile.length()))
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onOpenProject(proj) },
                                border = BorderStroke(1.dp, LammaSoftLavender.copy(alpha = 0.55f)),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("فتح", color = LammaSoftLavender)
                            }
                            if (videoFile != null) {
                                IconButton(onClick = { onExportVideo(videoFile) }) {
                                    Icon(Icons.Filled.FileDownload, contentDescription = "تصدير MP4", tint = LammaSuccessNeon)
                                }
                                IconButton(onClick = { onShareVideo(videoFile) }) {
                                    Icon(Icons.Filled.Share, contentDescription = "مشاركة MP4", tint = LammaCyanPulse)
                                }
                            }
                            IconButton(onClick = { onDeleteProject(proj.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "حذف المشروع", tint = LammaErrorNeon)
                            }
                        }
                    }
                }
            }
        }
    }
}
