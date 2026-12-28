package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaVoidBlack

@Composable
fun LammaCircuitBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LammaVoidBlack)
            .drawBehind {
                val w = size.width
                val h = size.height
                // Deep void-black with luminous neon-violet & magenta smoke waves matching reference
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0A0219),
                            LammaVoidBlack,
                            Color(0xFF0C021C),
                        )
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(LammaElectricViolet.copy(alpha = 0.34f), Color.Transparent),
                        center = Offset(w * 0.50f, h * 0.14f),
                        radius = w * 0.92f,
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(LammaMagentaGlow.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(w * 0.10f, h * 0.42f),
                        radius = w * 0.72f,
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(LammaNeonPurple.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(w * 0.88f, h * 0.78f),
                        radius = w * 0.68f,
                    )
                )
                // Flowing luminous silk ribbon waves matching the reference backdrop
                val wave1 = Path().apply {
                    moveTo(-w * 0.1f, h * 0.30f)
                    cubicTo(w * 0.28f, h * 0.18f, w * 0.58f, h * 0.44f, w * 1.1f, h * 0.28f)
                }
                drawPath(
                    wave1,
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, LammaNeonPurple.copy(alpha = 0.26f), LammaMagentaGlow.copy(alpha = 0.22f), Color.Transparent)
                    ),
                    style = Stroke(width = 3.5f),
                )
                val wave2 = Path().apply {
                    moveTo(-w * 0.1f, h * 0.76f)
                    cubicTo(w * 0.35f, h * 0.64f, w * 0.65f, h * 0.88f, w * 1.1f, h * 0.70f)
                }
                drawPath(
                    wave2,
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, LammaElectricViolet.copy(alpha = 0.22f), LammaMagentaGlow.copy(alpha = 0.16f), Color.Transparent)
                    ),
                    style = Stroke(width = 2.5f),
                )
                // Subtle starlight sparkle specks
                val stars = listOf(
                    Offset(w * 0.14f, h * 0.08f), Offset(w * 0.82f, h * 0.11f),
                    Offset(w * 0.26f, h * 0.22f), Offset(w * 0.90f, h * 0.32f),
                    Offset(w * 0.09f, h * 0.56f), Offset(w * 0.76f, h * 0.52f),
                    Offset(w * 0.38f, h * 0.86f), Offset(w * 0.84f, h * 0.91f),
                )
                stars.forEachIndexed { idx, pt ->
                    drawCircle(
                        color = if (idx % 2 == 0) Color.White.copy(alpha = 0.55f) else LammaSoftLavender.copy(alpha = 0.45f),
                        radius = if (idx % 3 == 0) 3.0f else 1.8f,
                        center = pt,
                    )
                }
            },
        content = content,
    )
}

@Composable
fun LammaLogoBadge(
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
) {
    Image(
        painter = painterResource(id = R.drawable.lamma_logo_full),
        contentDescription = stringResource(id = R.string.cd_lamma_logo),
        contentScale = ContentScale.Fit,
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(10.dp)),
    )
}

@Composable
fun LammaBrainAvatar(
    size: Dp = 44.dp,
    pulsing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "brain_pulse")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow_alpha",
    )
    val borderBrush = Brush.sweepGradient(
        listOf(
            LammaNeonPurple.copy(alpha = if (pulsing) glowAlpha else 0.95f),
            LammaMagentaGlow.copy(alpha = if (pulsing) glowAlpha else 0.85f),
            LammaElectricViolet.copy(alpha = 0.75f),
            LammaNeonPurple.copy(alpha = if (pulsing) glowAlpha else 0.95f),
        )
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (pulsing) 12.dp else 6.dp,
                shape = CircleShape,
                ambientColor = LammaMagentaGlow,
                spotColor = LammaNeonPurple,
            )
            .clip(CircleShape)
            .background(LammaVoidBlack)
            .border(width = if (pulsing) 2.5.dp else 1.8.dp, brush = borderBrush, shape = CircleShape),
    ) {
        Image(
            painter = painterResource(id = R.drawable.lamma_robot_avatar),
            contentDescription = stringResource(id = R.string.cd_lamma_brain),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
fun NeonGlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = LammaNeonPurple.copy(alpha = 0.62f),
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            LammaSurfaceElevated.copy(alpha = 0.86f),
            LammaSurfaceDark.copy(alpha = 0.92f),
        )
    )
    val clickableModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .border(
                BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            borderColor,
                            LammaElectricViolet.copy(alpha = 0.28f),
                            LammaMagentaGlow.copy(alpha = 0.45f),
                        )
                    )
                ),
                shape = shape,
            )
            .then(clickableModifier),
        content = content,
    )
}

@Composable
fun NeonCapabilityTile(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = LammaNeonPurple,
) {
    NeonGlassCard(
        modifier = modifier.height(92.dp),
        cornerRadius = 18.dp,
        borderColor = accent.copy(alpha = 0.72f),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = LammaSoftLavender,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = LammaTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun NeonPillBadge(
    text: String,
    icon: ImageVector? = null,
    accent: Color = LammaNeonPurple,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50.dp),
        color = LammaDeepObsidian.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = LammaTextSecondary,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * Elegant neon-purple verified creator badge displaying: صانع ✓ توثيق
 * Visual/label-only component; does not affect Firebase auth or Firestore rules.
 */
@Composable
fun CreatorVerifiedBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    suffixText: String = "",
    showContainer: Boolean = true,
) {
    val label = if (suffixText.isNotBlank()) "صانع ✓ توثيق$suffixText" else "صانع ✓ توثيق"
    val badgeContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                }
                .then(
                    if (showContainer) {
                        Modifier.padding(
                            horizontal = if (compact) 8.dp else 11.dp,
                            vertical = if (compact) 3.dp else 5.dp,
                        )
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp),
        ) {
            Text(
                text = "صانع",
                style = (if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge).copy(
                    color = LammaTextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (compact) 12.sp else 13.sp,
                ),
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .size(if (compact) 17.dp else 20.dp)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    LammaNeonPurple.copy(alpha = 0.65f),
                                    LammaMagentaGlow.copy(alpha = 0.28f),
                                    Color.Transparent,
                                ),
                                radius = size.minDimension * 0.92f,
                            ),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Verified,
                    contentDescription = null,
                    tint = LammaNeonPurple,
                    modifier = Modifier.size(if (compact) 15.dp else 18.dp),
                )
            }
            Text(
                text = "توثيق",
                style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium).copy(
                    color = LammaSoftLavender,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 11.sp else 12.sp,
                ),
                maxLines = 1,
            )
            if (suffixText.isNotBlank()) {
                Text(
                    text = suffixText,
                    style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium).copy(
                        color = LammaTextSecondary,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showContainer) {
        val shape = RoundedCornerShape(50.dp)
        Surface(
            modifier = modifier
                .shadow(
                    elevation = 10.dp,
                    shape = shape,
                    ambientColor = LammaNeonPurple,
                    spotColor = LammaMagentaGlow,
                ),
            shape = shape,
            color = LammaDeepObsidian.copy(alpha = 0.92f),
            border = BorderStroke(
                width = 1.1.dp,
                brush = Brush.horizontalGradient(
                    listOf(
                        LammaNeonPurple.copy(alpha = 0.95f),
                        LammaMagentaGlow.copy(alpha = 0.85f),
                        LammaElectricViolet.copy(alpha = 0.9f),
                    ),
                ),
            ),
            content = badgeContent,
        )
    } else {
        Box(modifier = modifier) {
            badgeContent()
        }
    }
}

