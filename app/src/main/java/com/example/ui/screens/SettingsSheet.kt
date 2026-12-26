package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.DialectMode
import com.example.ui.components.LammaBrainAvatar
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    displayName: String,
    email: String?,
    photoUrl: String?,
    dialectMode: DialectMode,
    voiceEnabled: Boolean,
    onSelectDialect: (DialectMode) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LammaDeepObsidian,
        contentColor = LammaTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .border(2.dp, LammaNeonPurple, CircleShape),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = displayName,
                        tint = LammaSoftLavender,
                        modifier = Modifier.size(52.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (!email.isNullOrBlank()) {
                        Text(
                            text = email,
                            style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextMuted),
                        )
                    }
                }
                LammaBrainAvatar(size = 40.dp)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "أسلوب الحديث المفضّل",
                    style = MaterialTheme.typography.titleMedium,
                )
                DialectMode.entries.forEach { mode ->
                    val selected = dialectMode == mode
                    Surface(
                        onClick = { onSelectDialect(mode) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) LammaNeonPurple.copy(alpha = 0.18f) else LammaSurfaceDark,
                        border = BorderStroke(
                            1.dp,
                            if (selected) LammaNeonPurple else LammaNeonPurple.copy(alpha = 0.2f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = mode.labelAr,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = if (selected) LammaSoftLavender else LammaTextSecondary,
                                ),
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "مختار",
                                    tint = LammaNeonPurple,
                                )
                            }
                        }
                    }
                }
            }

            NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "قراءة الردود صوتياً تلقائياً",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "ينطق المساعد ردوده بصوت واضح فور اكتمالها",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                        )
                    }
                    Switch(
                        checked = voiceEnabled,
                        onCheckedChange = onToggleVoice,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF140024),
                            checkedTrackColor = LammaNeonPurple,
                        ),
                    )
                }
            }

            Button(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LammaErrorNeon.copy(alpha = 0.18f),
                    contentColor = LammaErrorNeon,
                ),
                border = BorderStroke(1.dp, LammaErrorNeon.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "تسجيل الخروج بأمان",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = LammaErrorNeon,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
