package com.example.cosmiciso.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCosmicColors
import com.example.ui.theme.SpaceGroteskFamily

/**
 * Minimalist neumorphic raised card: dual directional bevel (soft top-left light rim,
 * subtle bottom-right drop edge) with crisp contrast in both dark and light themes.
 */
@Composable
fun NeumorphicCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cosmic = LocalCosmicColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            if (highlighted) cosmic.accentViolet.copy(alpha = 0.65f) else cosmic.lightRim,
            cosmic.subtleBorder,
            cosmic.darkRim,
        ),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )
    val surfaceBrush = Brush.linearGradient(
        colors = if (cosmic.isDark) {
            listOf(
                if (highlighted) Color(0xFF171829) else Color(0xFF141923),
                cosmic.surfaceRaised,
            )
        } else {
            listOf(
                Color(0xFFFFFFFF),
                if (highlighted) Color(0xFFECE9FB) else cosmic.surfaceRaised,
            )
        },
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    val interactiveMod = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = cosmic.accentViolet),
                role = Role.Button,
                onClick = onClick,
            )
    } else {
        Modifier.clip(shape)
    }

    Box(
        modifier = modifier
            .drawBehind {
                val radiusPx = cornerRadius.toPx()
                // Soft outer ambient shadow offset downward-right
                drawRoundRect(
                    color = cosmic.darkRim.copy(alpha = if (cosmic.isDark) 0.72f else 0.45f),
                    topLeft = Offset(3.dp.toPx(), 4.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                )
                // Soft upper-left highlight rim
                drawRoundRect(
                    color = cosmic.lightRim.copy(alpha = if (cosmic.isDark) 0.24f else 0.75f),
                    topLeft = Offset((-1.5).dp.toPx(), (-1.5).dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                )
            }
            .then(interactiveMod)
            .background(surfaceBrush, shape)
            .border(BorderStroke(1.dp, rimBrush), shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Minimalist neumorphic inset well for technical readouts, file queues, and recessed fields.
 */
@Composable
fun NeumorphicInsetBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val cosmic = LocalCosmicColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val insetBorder = Brush.linearGradient(
        colors = listOf(
            cosmic.darkRim.copy(alpha = if (cosmic.isDark) 0.9f else 0.6f),
            cosmic.subtleBorder,
            cosmic.lightRim.copy(alpha = if (cosmic.isDark) 0.45f else 0.9f),
        ),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    Column(
        modifier = modifier
            .clip(shape)
            .background(cosmic.surfaceInset, shape)
            .border(BorderStroke(1.dp, insetBorder), shape)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun CosmicPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val cosmic = LocalCosmicColors.current
    val shape = RoundedCornerShape(16.dp)
    val bgBrush = if (enabled) {
        Brush.horizontalGradient(
            colors = listOf(
                cosmic.accentViolet,
                cosmic.accentViolet.copy(alpha = 0.86f),
            ),
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(
                cosmic.subtleBorder,
                cosmic.subtleBorder,
            ),
        )
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(shape)
            .background(bgBrush, shape)
            .border(
                BorderStroke(
                    1.dp,
                    if (enabled) Color.White.copy(alpha = 0.22f) else cosmic.subtleBorder,
                ),
                shape,
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = Color.White),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CosmicSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val cosmic = LocalCosmicColors.current
    val shape = RoundedCornerShape(16.dp)
    val contentTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        destructive -> cosmic.danger
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        !enabled -> cosmic.subtleBorder
        destructive -> cosmic.danger.copy(alpha = 0.45f)
        else -> cosmic.lightRim
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(
                if (destructive && enabled) cosmic.dangerContainer.copy(alpha = 0.42f) else cosmic.surfaceRaised,
                shape,
            )
            .border(BorderStroke(1.dp, borderColor), shape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (destructive) cosmic.danger else cosmic.accentViolet),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentTint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CosmicBrandHeader(
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val cosmic = LocalCosmicColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(cosmic.surfaceRaised)
                .border(1.dp, cosmic.lightRim, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_cosmiciso_logo),
                contentDescription = "CosmicISO emblem",
                tint = Color.Unspecified,
                modifier = Modifier.size(34.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    ) {
                        append("Cosmic")
                    }
                    withStyle(
                        SpanStyle(
                            color = cosmic.accentViolet,
                            fontWeight = FontWeight.Bold,
                        ),
                    ) {
                        append("ISO")
                    }
                },
                fontFamily = SpaceGroteskFamily,
                fontSize = 24.sp,
                letterSpacing = (-0.5).sp,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

enum class StatusTone {
    Neutral,
    Accent,
    Success,
    Warning,
    Danger,
}

@Composable
fun CosmicStatusPill(
    label: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    val cosmic = LocalCosmicColors.current
    val (bg, fg, border) = when (tone) {
        StatusTone.Neutral -> Triple(
            cosmic.surfaceInset,
            MaterialTheme.colorScheme.onSurfaceVariant,
            cosmic.subtleBorder,
        )
        StatusTone.Accent -> Triple(
            cosmic.selectionTint,
            cosmic.accentViolet,
            cosmic.accentViolet.copy(alpha = 0.4f),
        )
        StatusTone.Success -> Triple(
            cosmic.accentTeal.copy(alpha = 0.14f),
            cosmic.accentTeal,
            cosmic.accentTeal.copy(alpha = 0.42f),
        )
        StatusTone.Warning -> Triple(
            cosmic.warningContainer.copy(alpha = 0.72f),
            cosmic.warning,
            cosmic.warning.copy(alpha = 0.45f),
        )
        StatusTone.Danger -> Triple(
            cosmic.dangerContainer.copy(alpha = 0.72f),
            cosmic.danger,
            cosmic.danger.copy(alpha = 0.45f),
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TechnicalSpecRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    monospaceValue: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = if (monospaceValue) {
                MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
            } else {
                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
            },
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Miniature faithful preview of the actual CosmicISO PC GRUB2 boot theme that gets installed
 * into /ventoy/themes/cosmiciso/ on the USB drive.
 */
@Composable
fun BootThemePreviewCard(
    sampleIsoNames: List<String>,
    isCompactVariant: Boolean,
    modifier: Modifier = Modifier,
) {
    val entries = if (sampleIsoNames.isNotEmpty()) {
        sampleIsoNames.take(4)
    } else {
        listOf(
            "ubuntu-24.04.2-desktop-amd64.iso",
            "fedora-workstation-41-x86_64.iso",
            "archlinux-2025.03-x86_64.iso",
            "memtest86-plus-7.20.iso",
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF050609))
            .border(1.dp, Color(0xFF1F2433), RoundedCornerShape(18.dp))
            .drawBehind {
                // Subtle orbital accent arc matching the real GRUB background
                drawArc(
                    color = Color(0x288B7CFF),
                    startAngle = 210f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.12f, size.height * 0.04f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.55f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_cosmiciso_logo),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "CosmicISO",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color(0xFFF5F7FA),
                    )
                }
                Text(
                    text = if (isCompactVariant) "COMPACT · BIOS/UEFI" else "STANDARD · BIOS/UEFI",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.sp,
                    color = Color(0xFF9299A6),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B0D12))
                    .border(1.dp, Color(0xFF1E2432), RoundedCornerShape(10.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                entries.forEachIndexed { idx, name ->
                    val selected = idx == 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) Color(0xFF1D1A33) else Color.Transparent)
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) Color(0x888B7CFF) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color(0xFF8B7CFF) else Color(0xFF475063)),
                        )
                        Text(
                            text = name,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = if (selected) Color(0xFFF5F7FA) else Color(0xFF9299A6),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "F1:Help  F2:Browse  F3:Tree  F5:Tools  F7:Text",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    color = Color(0xFF7B8394),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "UEFI",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    color = Color(0xFF55D6BE),
                )
            }
        }
    }
}
