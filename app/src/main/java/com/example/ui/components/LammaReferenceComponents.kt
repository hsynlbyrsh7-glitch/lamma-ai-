package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SocialPlatform
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary

/**
 * Exact glowing neon crown emblem matching the attached LAMMA AI reference design.
 */
@Composable
fun LammaCrownIcon(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    tint: Color = LammaNeonPurple,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val crownPath = Path().apply {
            moveTo(w * 0.14f, h * 0.72f)
            lineTo(w * 0.08f, h * 0.28f)
            lineTo(w * 0.34f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.66f, h * 0.48f)
            lineTo(w * 0.92f, h * 0.28f)
            lineTo(w * 0.86f, h * 0.72f)
            close()
        }
        drawPath(
            path = crownPath,
            brush = Brush.verticalGradient(listOf(LammaMagentaGlow, tint, LammaElectricViolet)),
        )
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(LammaElectricViolet, LammaMagentaGlow, tint)),
            topLeft = Offset(w * 0.16f, h * 0.76f),
            size = Size(w * 0.68f, h * 0.10f),
            cornerRadius = CornerRadius(h * 0.05f, h * 0.05f),
        )
        drawCircle(Color.White.copy(alpha = 0.85f), radius = w * 0.04f, center = Offset(w * 0.50f, h * 0.14f))
        drawCircle(LammaSoftLavender, radius = w * 0.032f, center = Offset(w * 0.08f, h * 0.26f))
        drawCircle(LammaSoftLavender, radius = w * 0.032f, center = Offset(w * 0.92f, h * 0.26f))
    }
}

/**
 * Exact reference top header: centered bold white title, glowing neon right icon,
 * back chevron on the left/start, and centered soft-lavender subtitle.
 */
@Composable
fun LammaScreenTopBar(
    title: String,
    subtitle: String = "",
    trailingIcon: ImageVector? = null,
    showCrown: Boolean = false,
    onBack: (() -> Unit)? = null,
    backTestTag: String = "screen_back",
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (showCrown) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    LammaCrownIcon(size = 28.dp)
                }
            } else if (trailingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LammaElectricViolet.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(trailingIcon, contentDescription = null, tint = LammaNeonPurple, modifier = Modifier.size(22.dp))
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = LammaTextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 21.sp,
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )

            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.testTag(backTestTag)) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = LammaTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = LammaSoftLavender.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Medium,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

/**
 * Glowing violet->magenta primary gradient button matching all CTA buttons in the reference image.
 */
@Composable
fun LammaGradientCtaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(16.dp)
    val brush = if (enabled) {
        Brush.horizontalGradient(listOf(Color(0xFF7B2FF7), Color(0xFFB547FF), Color(0xFF9333EA)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF311B4F), Color(0xFF281542)))
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .shadow(
                elevation = if (enabled) 16.dp else 0.dp,
                shape = shape,
                ambientColor = LammaMagentaGlow,
                spotColor = LammaNeonPurple,
            )
            .clip(shape)
            .background(brush)
            .border(
                width = 1.dp,
                color = if (enabled) LammaSoftLavender.copy(alpha = 0.55f) else LammaSurfaceBorderCompat,
                shape = shape,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.5f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = Color.White.copy(alpha = if (enabled) 1f else 0.5f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

private val LammaSurfaceBorderCompat = Color(0xFF472178)

/**
 * Rounded dark-glass segmented pill toggle matching Design Studio & Universal Search screens.
 */
@Composable
fun LammaSegmentedToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(shape)
                    .background(
                        if (selected) Brush.horizontalGradient(listOf(LammaElectricViolet, LammaNeonPurple))
                        else Brush.verticalGradient(listOf(LammaSurfaceElevated.copy(alpha = 0.85f), LammaSurfaceDark.copy(alpha = 0.9f)))
                    )
                    .border(
                        width = if (selected) 1.4.dp else 1.dp,
                        color = if (selected) LammaSoftLavender.copy(alpha = 0.75f) else LammaNeonPurple.copy(alpha = 0.42f),
                        shape = shape,
                    )
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = if (selected) Color.White else LammaTextSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Square glass quick-action tile matching Design Studio & Video Studio reference buttons.
 */
@Composable
fun LammaQuickSquareAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(82.dp)
            .clip(shape)
            .background(
                if (active) Brush.verticalGradient(listOf(LammaElectricViolet.copy(alpha = 0.55f), LammaDeepObsidian))
                else Brush.verticalGradient(listOf(LammaSurfaceElevated.copy(alpha = 0.9f), LammaSurfaceDark.copy(alpha = 0.95f)))
            )
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) LammaMagentaGlow else LammaNeonPurple.copy(alpha = 0.55f),
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = label, tint = if (active) Color.White else LammaMagentaGlow, modifier = Modifier.size(24.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Glowing 3x2 grid tile matching the exact Home Screen layout in the attached reference image.
 */
@Composable
fun LammaHomeFeatureTile(
    title: String,
    icon: ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "",
) {
    val shape = RoundedCornerShape(20.dp)
    val bgBrush = if (highlighted) {
        Brush.verticalGradient(listOf(Color(0xFF9E2DF5), Color(0xFF5D13B8)))
    } else {
        Brush.verticalGradient(listOf(LammaSurfaceElevated.copy(alpha = 0.85f), Color(0xFF0E0520).copy(alpha = 0.94f)))
    }
    Box(
        modifier = modifier
            .height(104.dp)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
            .shadow(
                elevation = if (highlighted) 18.dp else 4.dp,
                shape = shape,
                ambientColor = LammaMagentaGlow,
                spotColor = LammaNeonPurple,
            )
            .clip(shape)
            .background(bgBrush)
            .border(
                BorderStroke(
                    width = if (highlighted) 1.8.dp else 1.1.dp,
                    brush = if (highlighted) {
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.9f), LammaMagentaGlow, LammaNeonPurple))
                    } else {
                        Brush.linearGradient(listOf(LammaNeonPurple.copy(alpha = 0.6f), LammaElectricViolet.copy(alpha = 0.25f)))
                    },
                ),
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (highlighted) Color.White else LammaSoftLavender,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = if (highlighted) FontWeight.ExtraBold else FontWeight.SemiBold,
                    lineHeight = 16.sp,
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Brand-faithful crisp social platform icons drawn in Canvas (YouTube, TikTok, Instagram, Facebook).
 */
@Composable
fun LammaPlatformLogoBadge(
    platform: SocialPlatform,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        when (platform) {
            SocialPlatform.FACEBOOK -> {
                Box(
                    modifier = Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFF1877F2)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("f", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.56f).sp)
                }
            }
            SocialPlatform.INSTAGRAM -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val s = this.size.minDimension
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF), Color(0xFF515BD4)),
                            start = Offset(0f, s),
                            end = Offset(s, 0f),
                        ),
                        cornerRadius = CornerRadius(s * 0.28f, s * 0.28f),
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(s * 0.20f, s * 0.20f),
                        size = Size(s * 0.60f, s * 0.60f),
                        cornerRadius = CornerRadius(s * 0.16f, s * 0.16f),
                        style = Stroke(width = s * 0.065f),
                    )
                    drawCircle(color = Color.White, radius = s * 0.14f, center = Offset(s * 0.50f, s * 0.50f), style = Stroke(width = s * 0.065f))
                    drawCircle(color = Color.White, radius = s * 0.045f, center = Offset(s * 0.69f, s * 0.31f))
                }
            }
            SocialPlatform.TIKTOK -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val s = this.size.minDimension
                    drawCircle(color = Color(0xFF06060A), radius = s * 0.50f)
                    drawCircle(color = Color(0xFF25F4EE), radius = s * 0.46f, style = Stroke(width = 2.5f))
                    // Simplified stylized musical note with cyan/pink chromatic offset
                    fun drawNote(dx: Float, dy: Float, col: Color) {
                        val stemX = s * 0.55f + dx
                        drawLine(col, Offset(stemX, s * 0.24f + dy), Offset(stemX, s * 0.64f + dy), strokeWidth = s * 0.095f, cap = StrokeCap.Round)
                        drawCircle(col, radius = s * 0.115f, center = Offset(stemX - s * 0.11f, s * 0.64f + dy))
                        val flag = Path().apply {
                            moveTo(stemX, s * 0.24f + dy)
                            quadraticTo(stemX + s * 0.16f, s * 0.33f + dy, stemX + s * 0.20f, s * 0.41f + dy)
                        }
                        drawPath(flag, color = col, style = Stroke(width = s * 0.085f, cap = StrokeCap.Round))
                    }
                    drawNote(-s * 0.028f, -s * 0.016f, Color(0xFF25F4EE))
                    drawNote(s * 0.028f, s * 0.016f, Color(0xFFFE2C55))
                    drawNote(0f, 0f, Color.White)
                }
            }
            SocialPlatform.YOUTUBE -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = this.size.width
                    val h = this.size.height
                    drawRoundRect(
                        color = Color(0xFFFF0000),
                        topLeft = Offset(0f, h * 0.12f),
                        size = Size(w, h * 0.76f),
                        cornerRadius = CornerRadius(h * 0.22f, h * 0.22f),
                    )
                    val play = Path().apply {
                        moveTo(w * 0.41f, h * 0.33f)
                        lineTo(w * 0.67f, h * 0.50f)
                        lineTo(w * 0.41f, h * 0.67f)
                        close()
                    }
                    drawPath(play, color = Color.White)
                }
            }
            else -> {
                Box(
                    modifier = Modifier.fillMaxSize().clip(CircleShape).background(LammaElectricViolet),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(platform.labelAr.take(1), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
