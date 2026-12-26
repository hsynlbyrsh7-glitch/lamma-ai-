package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaVoidBlack

/**
 * Luminous neon-purple cybernetic brain centerpiece inspired by the
 * LAMMA AI Master Command Center reference artwork.
 * Seamless circular glow + animated orbital rings hide any bitmap edge.
 */
@Composable
fun LammaGlowingBrainCore(
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    active: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "lamma_core_glow")
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )

    Box(
        modifier = modifier.size(width = size * 1.25f, height = size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height * 0.44f
            val minDim = minOf(this.size.width, this.size.height)

            // Outer ambient nebula glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LammaMagentaGlow.copy(alpha = if (active) 0.42f * pulse else 0.18f),
                        LammaElectricViolet.copy(alpha = if (active) 0.22f * pulse else 0.1f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = minDim * 0.56f,
                ),
                radius = minDim * 0.56f,
                center = Offset(cx, cy),
            )

            // Holographic pedestal ellipses under brain core
            val pedW = this.size.width * 0.76f
            val pedH = this.size.height * 0.20f
            val pedTop = this.size.height * 0.76f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LammaNeonPurple.copy(alpha = 0.55f * pulse),
                        LammaCyanPulse.copy(alpha = 0.22f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, pedTop + pedH / 2f),
                    radius = pedW * 0.55f,
                ),
                topLeft = Offset(cx - pedW / 2f, pedTop),
                size = Size(pedW, pedH),
            )
            drawOval(
                color = LammaMagentaGlow.copy(alpha = 0.7f * pulse),
                topLeft = Offset(cx - pedW * 0.36f, pedTop + pedH * 0.18f),
                size = Size(pedW * 0.72f, pedH * 0.52f),
                style = Stroke(width = 2.4f),
            )
            drawOval(
                color = LammaCyanPulse.copy(alpha = 0.48f),
                topLeft = Offset(cx - pedW * 0.46f, pedTop + pedH * 0.08f),
                size = Size(pedW * 0.92f, pedH * 0.72f),
                style = Stroke(width = 1.6f),
            )

            // Orbital rotating neon arcs around brain
            val arcRadius = minDim * 0.40f
            drawArc(
                color = LammaMagentaGlow.copy(alpha = 0.65f),
                startAngle = sweepAngle,
                sweepAngle = 78f,
                useCenter = false,
                topLeft = Offset(cx - arcRadius, cy - arcRadius),
                size = Size(arcRadius * 2f, arcRadius * 2f),
                style = Stroke(width = 2.2f),
            )
            drawArc(
                color = LammaCyanPulse.copy(alpha = 0.55f),
                startAngle = sweepAngle + 180f,
                sweepAngle = 64f,
                useCenter = false,
                topLeft = Offset(cx - arcRadius * 1.12f, cy - arcRadius * 1.12f),
                size = Size(arcRadius * 2.24f, arcRadius * 2.24f),
                style = Stroke(width = 1.6f),
            )
        }

        // Seamless circularly framed brain artwork with soft radial edge fade
        Box(
            modifier = Modifier
                .size(size * 0.70f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            LammaElectricViolet.copy(alpha = 0.55f * pulse),
                            LammaVoidBlack.copy(alpha = 0.92f),
                        )
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.sweepGradient(
                        listOf(
                            LammaMagentaGlow,
                            LammaCyanPulse.copy(alpha = 0.6f),
                            LammaElectricViolet,
                            LammaMagentaGlow,
                        )
                    ),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.lamma_brain_emblem),
                contentDescription = stringResource(id = R.string.cd_lamma_brain),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .clip(CircleShape)
                    .alpha(0.95f),
            )
            // Soft inner vignette so the emblem blends organically into the neon orb
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0.0f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1.0f to LammaVoidBlack.copy(alpha = 0.85f),
                        )
                    )
            )
        }
    }
}

/**
 * Glowing neon status indicator row used inside the Command Center System Status card.
 */
@Composable
fun NeonStatusDotRow(
    label: String,
    valueText: String,
    dotColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LammaSoftLavender,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(color = LammaTextPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall.copy(
                color = dotColor,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
    }
}

/**
 * Glossy black-and-neon-purple command module card matching the reference grid style:
 * circular chevron arrow on the trailing/leading edge, title + subtitle, and glowing icon tile.
 */
@Composable
fun NeonCommandModuleCard(
    titleAr: String,
    subtitleAr: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .heightIn(min = 84.dp)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        LammaSurfaceElevated.copy(alpha = 0.94f),
                        LammaSurfaceDark.copy(alpha = 0.96f),
                        LammaDeepObsidian.copy(alpha = 0.98f),
                    )
                )
            )
            .border(
                border = BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = 0.85f),
                            LammaElectricViolet.copy(alpha = 0.45f),
                            LammaMagentaGlow.copy(alpha = 0.7f),
                        )
                    )
                ),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Glowing icon pedestal matching the reference tiles
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.radialGradient(
                            listOf(
                                accent.copy(alpha = 0.34f),
                                LammaDeepObsidian.copy(alpha = 0.85f),
                            )
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = titleAr,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = titleAr,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = LammaTextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleAr,
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!badgeText.isNullOrBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            // Circular neon chevron arrow button indicator
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(LammaElectricViolet.copy(alpha = 0.25f))
                    .border(1.dp, accent.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = LammaSoftLavender,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Compact dark neon KPI tile for the Quick Stats strip on the Command Center.
 */
@Composable
fun NeonKpiTile(
    value: String,
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(LammaDeepObsidian.copy(alpha = 0.85f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                color = LammaTextPrimary,
                fontWeight = FontWeight.ExtraBold,
            ),
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
