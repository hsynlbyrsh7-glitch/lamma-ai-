package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.video.DurationMode
import com.example.data.video.SmartDurationEstimate
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceBorder
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber
import kotlin.math.roundToInt

/**
 * Reusable Smart Duration selector & pre-generation preview card.
 * Exposes two clear modes (Auto Smart / Manual), respects real provider min/max bounds,
 * and shows native API `auto_len` vs local calculation honestly.
 */
@Composable
fun SmartDurationControlCard(
    estimate: SmartDurationEstimate,
    manualSliderValue: Float,
    onSelectMode: (DurationMode) -> Unit,
    onManualDurationChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    tagPrefix: String = "video",
) {
    val accentColor = when {
        estimate.usesNativeApiAutoDuration -> LammaSuccessNeon
        estimate.mode == DurationMode.AUTO_SMART -> LammaCyanPulse
        else -> LammaMagentaGlow
    }

    Surface(
        color = if (compact) LammaDeepObsidian else LammaSurfaceElevated.copy(alpha = 0.72f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth().testTag("${tagPrefix}_smart_duration_card"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (compact) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header row with exact selected duration pill (visible before generation!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (estimate.mode == DurationMode.AUTO_SMART) Icons.Filled.AutoAwesome else Icons.Filled.Schedule,
                        contentDescription = "مدة الفيديو",
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (compact) "Smart Duration" else "مدة الفيديو الذكية (Smart Duration)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = LammaTextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
                Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("${tagPrefix}_selected_duration_badge"),
                ) {
                    Text(
                        text = "${SmartDurationEstimate.formatSec(estimate.selectedSeconds)} ث",
                        color = accentColor,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Two required mode choices: Auto Smart / Manual (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DurationMode.entries.forEach { mode ->
                    val selected = estimate.mode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (mode == DurationMode.AUTO_SMART) Icons.Filled.AutoAwesome else Icons.Filled.Tune,
                                contentDescription = null,
                                tint = if (selected) Color.White else LammaSoftLavender,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                text = mode.labelAr,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                maxLines = 1,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (mode == DurationMode.AUTO_SMART) LammaNeonPurple else LammaElectricViolet,
                            selectedLabelColor = Color.White,
                            containerColor = LammaSurfaceDark,
                            labelColor = LammaTextSecondary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("${tagPrefix}_duration_mode_${mode.id}"),
                    )
                }
            }

            // Honest source & provider real range badges
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DurationInfoPill(text = estimate.sourceLabelAr, tint = accentColor)
                DurationInfoPill(text = "نطاق المحرك: ${estimate.providerRangeLabelAr}", tint = LammaSoftLavender)
                if (estimate.mode == DurationMode.AUTO_SMART) {
                    DurationInfoPill(text = estimate.complexityLabelAr, tint = LammaWarningAmber)
                }
            }

            // Clear Arabic reason + detected scene cues
            Text(
                text = estimate.reasonAr,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = if (estimate.wasClampedToProviderBounds) LammaWarningAmber else LammaTextSecondary,
                ),
                modifier = Modifier.testTag("${tagPrefix}_duration_reason_text"),
            )

            if (estimate.mode == DurationMode.AUTO_SMART && estimate.sceneSignals.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    estimate.sceneSignals.forEach { signal ->
                        DurationInfoPill(text = signal, tint = LammaSoftLavender.copy(alpha = 0.9f))
                    }
                }
            }

            // Manual slider shown cleanly only when Manual mode is selected, respecting real API bounds
            AnimatedVisibility(
                visible = estimate.mode == DurationMode.MANUAL,
                enter = fadeIn(spring()) + expandVertically(spring()),
                exit = fadeOut(spring()) + shrinkVertically(spring()),
            ) {
                val safeMin = estimate.providerMinSec
                val safeMax = estimate.providerMaxSec.coerceAtLeast(safeMin + 0.5f)
                val sliderVal = manualSliderValue.coerceIn(safeMin, safeMax)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "${SmartDurationEstimate.formatSec(safeMin)} ث",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                        )
                        Text(
                            "المختار يدوياً: ${SmartDurationEstimate.formatSec(sliderVal)} ث",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = LammaMagentaGlow,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            "${SmartDurationEstimate.formatSec(safeMax)} ث",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                        )
                    }
                    Slider(
                        value = sliderVal,
                        onValueChange = { raw ->
                            val snapped = ((raw * 2f).roundToInt() / 2f).coerceIn(safeMin, safeMax)
                            onManualDurationChange(snapped)
                        },
                        valueRange = safeMin..safeMax,
                        colors = SliderDefaults.colors(
                            thumbColor = LammaMagentaGlow,
                            activeTrackColor = LammaNeonPurple,
                            inactiveTrackColor = LammaSurfaceBorder.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier.testTag("${tagPrefix}_duration_slider"),
                    )
                }
            }
        }
    }
}

@Composable
private fun DurationInfoPill(
    text: String,
    tint: Color,
) {
    Surface(
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.38f)),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            color = tint,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
