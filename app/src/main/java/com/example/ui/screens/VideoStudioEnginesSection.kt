package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.video.EngineVerificationStatus
import com.example.data.video.ProviderHealth
import com.example.data.video.VideoProviderInfo
import com.example.ui.VideoEngineFilter
import com.example.ui.VideoStudioUiState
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

/**
 * Displays the 20 independent real video engine slots with honest verification statuses,
 * brand monogram logos, native resolution/duration specs, free-quota indicators,
 * one-tap engine switching, and automatic fallback control.
 */
@Composable
fun VideoEnginesCatalogCard(
    state: VideoStudioUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (VideoEngineFilter) -> Unit,
    onSelectProvider: (String) -> Unit,
    onSwitchToAvailable: () -> Unit,
    onToggleFallback: (Boolean) -> Unit,
) {
    val verifiedCount = state.providers.count { it.id in state.verifiedProviderIds }
    val quotaCount = state.providers.count { it.id in state.quotaExhaustedProviderIds }
    val i2vCount = state.providers.count { it.requiresInputImage }
    val otherCount = (state.providers.size - verifiedCount - quotaCount - i2vCount).coerceAtLeast(0)
    val q = state.engineSearchQuery.trim().lowercase()

    val filtered = state.providers.filter { info ->
        val matchesCategory = when (state.engineFilter) {
            VideoEngineFilter.ALL -> true
            VideoEngineFilter.VERIFIED -> info.id in state.verifiedProviderIds
            VideoEngineFilter.TEXT_TO_VIDEO -> info.supportsTextToVideo && !info.requiresInputImage
            VideoEngineFilter.LTX -> info.familyKey == "ltx"
            VideoEngineFilter.WAN_I2V -> info.familyKey == "wan"
            VideoEngineFilter.EXTERNAL -> info.familyKey == "external"
        }
        val matchesSearch = q.isEmpty() ||
            info.displayNameAr.lowercase().contains(q) ||
            info.engineModel.lowercase().contains(q) ||
            info.brandName.lowercase().contains(q)
        matchesCategory && matchesSearch
    }

    val selectedIsQuotaExhausted = state.selectedProviderId in state.quotaExhaustedProviderIds

    Surface(
        color = LammaSurfaceDark,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().testTag("video_engines_catalog_card"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "محركات الفيديو (${state.providers.size} خانة حقيقية مستقلة)",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = LammaTextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        "شفافية كاملة: لا يُعلَم أي محرك كمثبت قبل نجاح MP4 فعلي • بدون 4K وهمي",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                    )
                }
            }

            // Honest live status summary chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusCountPill("MP4 مُثبت: $verifiedCount", LammaSuccessNeon)
                StatusCountPill("نفدت الحصة: $quotaCount", LammaWarningAmber)
                StatusCountPill("I2V تتطلب صورة: $i2vCount", LammaCyanPulse)
                StatusCountPill("أخرى: $otherCount", LammaTextMuted)
            }

            // Prominent honest quota warning with 1-tap switch
            if (selectedIsQuotaExhausted) {
                Surface(
                    color = LammaWarningAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, LammaWarningAmber.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("quota_exhausted_banner"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = LammaWarningAmber, modifier = Modifier.size(20.dp))
                        Text(
                            "نفدت حصة المحرك المختار على ZeroGPU.",
                            style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = onSwitchToAvailable,
                            border = BorderStroke(1.dp, LammaWarningAmber),
                            modifier = Modifier.height(48.dp).testTag("switch_available_engine_button"),
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = LammaWarningAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("بدّل لمُتاح", color = LammaWarningAmber, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Live search box across built-in 20 + linked external engines
            OutlinedTextField(
                value = state.engineSearchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("ابحث باسم المحرك أو الشركة (LTX, Wan, Hunyuan...)", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LammaCyanPulse,
                    unfocusedBorderColor = LammaSurfaceBorder.copy(alpha = 0.45f),
                    focusedTextColor = LammaTextPrimary,
                    unfocusedTextColor = LammaTextPrimary,
                    focusedContainerColor = LammaDeepObsidian,
                    unfocusedContainerColor = LammaDeepObsidian,
                ),
                modifier = Modifier.fillMaxWidth().testTag("engine_search_input"),
            )

            // Category filter row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VideoEngineFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.engineFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.labelAr, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaElectricViolet,
                            selectedLabelColor = Color.White,
                            containerColor = LammaDeepObsidian,
                            labelColor = LammaTextSecondary,
                        ),
                        modifier = Modifier.testTag("engine_filter_${filter.name.lowercase()}"),
                    )
                }
            }

            // 20 independent engine cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { info ->
                    val globalIndex = state.providers.indexOfFirst { it.id == info.id } + 1
                    VideoEngineSlotCard(
                        slotNumber = globalIndex,
                        info = info,
                        isSelected = info.id == state.selectedProviderId,
                        isVerifiedMp4 = info.id in state.verifiedProviderIds,
                        isQuotaExhausted = info.id in state.quotaExhaustedProviderIds,
                        health = state.providerHealth[info.id],
                        runtimeErrorNote = state.lastProviderFailureNotes[info.id],
                        onSelect = { onSelectProvider(info.id) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "التبديل التلقائي لمحرك T2V متاح عند التعطل أو نفاد الحصة",
                    style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.enableFallback,
                    onCheckedChange = onToggleFallback,
                    colors = SwitchDefaults.colors(checkedTrackColor = LammaNeonPurple),
                    modifier = Modifier.testTag("video_fallback_switch"),
                )
            }
        }
    }
}

@Composable
private fun StatusCountPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(10.dp),
    ) {
        Text(
            label,
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun VideoEngineSlotCard(
    slotNumber: Int,
    info: VideoProviderInfo,
    isSelected: Boolean,
    isVerifiedMp4: Boolean,
    isQuotaExhausted: Boolean,
    health: ProviderHealth?,
    runtimeErrorNote: String?,
    onSelect: () -> Unit,
) {
    val accent = Color(info.brandAccentHex)
    val effectiveStatus = when {
        isVerifiedMp4 -> EngineVerificationStatus.VERIFIED_MP4
        isQuotaExhausted -> EngineVerificationStatus.QUOTA_EXCEEDED
        info.requiresInputImage -> EngineVerificationStatus.REQUIRES_IMAGE_I2V
        health != null && !health.ok -> EngineVerificationStatus.SERVER_ERROR
        else -> info.initialStatus
    }
    val statusColor = when (effectiveStatus) {
        EngineVerificationStatus.VERIFIED_MP4 -> LammaSuccessNeon
        EngineVerificationStatus.QUOTA_EXCEEDED -> LammaWarningAmber
        EngineVerificationStatus.REQUIRES_IMAGE_I2V -> LammaCyanPulse
        EngineVerificationStatus.SERVER_ERROR -> LammaErrorNeon
        EngineVerificationStatus.UNTESTED -> LammaTextMuted
    }
    val statusIcon = when (effectiveStatus) {
        EngineVerificationStatus.VERIFIED_MP4 -> Icons.Filled.CheckCircle
        EngineVerificationStatus.QUOTA_EXCEEDED -> Icons.Filled.WarningAmber
        EngineVerificationStatus.REQUIRES_IMAGE_I2V -> Icons.Filled.Image
        EngineVerificationStatus.SERVER_ERROR -> Icons.Filled.ErrorOutline
        EngineVerificationStatus.UNTESTED -> Icons.Filled.HourglassTop
    }

    Surface(
        color = if (isSelected) LammaSurfaceElevated else LammaDeepObsidian,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isSelected) 1.6.dp else 1.dp,
            color = if (isSelected) LammaMagentaGlow else statusColor.copy(alpha = 0.28f),
        ),
        modifier = Modifier.fillMaxWidth().testTag("provider_card_${info.id}"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Stylized real engine brand logo monogram
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.35f))
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        info.logoCode.ifBlank { "#$slotNumber" },
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "$slotNumber. ${info.displayNameAr}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = if (isSelected) Color.White else LammaTextPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (info.supportsNativeAudio) {
                            Icon(
                                Icons.Filled.VolumeUp,
                                contentDescription = "يدعم صوتاً مدمجاً",
                                tint = LammaSuccessNeon,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Text(
                        "${info.brandName.ifBlank { "Open Source" }} • ${info.engineModel}",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Live HF Space connection dot
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                health == null -> statusColor.copy(alpha = 0.7f)
                                health.ok -> LammaSuccessNeon
                                else -> LammaErrorNeon
                            }
                        )
                )
            }

            // Honest metadata row: status | real resolution | duration | free badge
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(12.dp))
                        Text(effectiveStatus.labelAr, color = statusColor, style = MaterialTheme.typography.labelSmall)
                    }
                }
                InfoMiniChip(info.verifiedResolutionLabel)
                InfoMiniChip("${info.durationLabelAr} • ${info.fpsLabel}")
                InfoMiniChip("مجاني")
            }

            // Honest test note or runtime error
            val noteText = runtimeErrorNote?.takeIf { it.isNotBlank() }
                ?: info.lastTestNoteAr.takeIf { it.isNotBlank() }
                ?: info.notesAr
            if (noteText.isNotBlank()) {
                Text(
                    noteText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (runtimeErrorNote != null) LammaWarningAmber else LammaTextSecondary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Action button (48dp touch target!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSelected) {
                    Button(
                        onClick = onSelect,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaElectricViolet),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp).testTag("select_engine_btn_${info.id}"),
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("المحرك المحدّد حالياً", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    OutlinedButton(
                        onClick = onSelect,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp).testTag("select_engine_btn_${info.id}"),
                    ) {
                        Text(
                            if (info.requiresInputImage) "عرض التفاصيل (I2V)" else "اختيار واستخدام",
                            color = LammaTextPrimary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoMiniChip(label: String) {
    Surface(
        color = LammaSurfaceDark,
        border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            label,
            color = LammaSoftLavender,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}
