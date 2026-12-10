package com.example.solocloud.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.solocloud.transfer.TransferDirection
import com.example.solocloud.transfer.TransferPhase
import com.example.solocloud.transfer.TransferSnapshot
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun BouncyPillButton(
    text: String,
    color: Color,
    textColor: Color = Color(0xFF06131F),
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        )
    )
    val bg by animateColorAsState(
        targetValue = if (enabled) color else SoloColors.SurfaceElevated,
        animationSpec = tween(220)
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            color = if (enabled) textColor else SoloColors.TextSecondary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = 1
        )
    }
}

@Composable
fun RadarPulseBadge(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition()
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    val floatOffset by infinite.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    Canvas(
        modifier = modifier
            .size(56.dp)
            .graphicsLayer { translationY = floatOffset }
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = size.minDimension / 2f

        if (active) {
            drawCircle(
                color = SoloColors.Cyan.copy(alpha = (1f - pulse) * 0.45f),
                radius = maxRadius * (0.35f + pulse * 0.65f),
                center = center,
                style = Stroke(width = 3f)
            )
            val p2 = (pulse + 0.5f) % 1f
            drawCircle(
                color = SoloColors.Violet.copy(alpha = (1f - p2) * 0.35f),
                radius = maxRadius * (0.35f + p2 * 0.65f),
                center = center,
                style = Stroke(width = 2.5f)
            )
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = if (active) listOf(SoloColors.Cyan, SoloColors.Violet)
                else listOf(SoloColors.Border, SoloColors.SurfaceElevated),
                center = center,
                radius = maxRadius * 0.48f
            ),
            radius = maxRadius * 0.42f,
            center = center
        )
    }
}

@Composable
fun LiquidWaveProgressBar(
    progress: Float,
    phase: TransferPhase,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = when (phase) {
            TransferPhase.COMPLETED -> 1f
            TransferPhase.VERIFYING -> 1f
            else -> progress.coerceIn(0f, 1f)
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        )
    )

    val infinite = rememberInfiniteTransition()
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    val shimmer by infinite.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    val barColors = when (phase) {
        TransferPhase.COMPLETED -> listOf(SoloColors.Emerald, SoloColors.Cyan)
        TransferPhase.VERIFYING -> listOf(SoloColors.Violet, SoloColors.Cyan)
        TransferPhase.FAILED, TransferPhase.DECLINED, TransferPhase.CANCELLED ->
            listOf(SoloColors.Coral, SoloColors.Coral.copy(alpha = 0.6f))

        else -> listOf(SoloColors.Cyan, SoloColors.Violet)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(SoloColors.Background)
    ) {
        val fillWidth = size.width * animatedProgress
        if (fillWidth > 1f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(barColors),
                size = Size(fillWidth, size.height),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
            )

            if (phase == TransferPhase.TRANSFERRING || phase == TransferPhase.VERIFYING) {
                val wavePath = Path().apply {
                    moveTo(0f, size.height)
                    val step = 10f
                    var x = 0f
                    while (x <= fillWidth) {
                        val y = size.height * 0.45f +
                                sin((x / 36f) + wavePhase) * (size.height * 0.22f)
                        lineTo(x, y)
                        x += step
                    }
                    lineTo(fillWidth, size.height)
                    close()
                }
                drawPath(
                    path = wavePath,
                    color = Color.White.copy(alpha = 0.22f)
                )

                val shimmerX = fillWidth * shimmer
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.35f),
                            Color.Transparent
                        ),
                        startX = shimmerX - 60f,
                        endX = shimmerX + 60f
                    ),
                    size = Size(fillWidth, size.height)
                )
            }
        }
    }
}

@Composable
fun TransferCard(
    item: TransferSnapshot,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent by animateColorAsState(
        targetValue = when (item.phase) {
            TransferPhase.COMPLETED -> SoloColors.Emerald
            TransferPhase.VERIFYING -> SoloColors.Violet
            TransferPhase.PENDING_ACCEPTANCE -> SoloColors.Amber
            TransferPhase.FAILED, TransferPhase.DECLINED, TransferPhase.CANCELLED -> SoloColors.Coral
            TransferPhase.TRANSFERRING -> SoloColors.Cyan
        },
        animationSpec = tween(300)
    )

    val title = if (item.fileNames.size == 1) {
        item.fileNames.first()
    } else {
        "${item.fileNames.first()} +${item.fileNames.size - 1} more"
    }

    val directionBadge = if (item.direction == TransferDirection.OUTGOING) "SEND" else "RECV"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SoloColors.Surface)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = directionBadge,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        color = SoloColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.peerName,
                        color = SoloColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Text(
                text = phaseLabel(item.phase),
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        LiquidWaveProgressBar(
            progress = item.progressFraction,
            phase = item.phase
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val bytesText = if (item.totalBytes != null) {
                "${formatBytes(item.transferredBytes)} / ${formatBytes(item.totalBytes)}"
            } else {
                formatBytes(item.transferredBytes)
            }
            Text(bytesText, color = SoloColors.TextSecondary, fontSize = 12.sp)

            val speedText = buildString {
                if (item.speedBytesPerSec > 0L) {
                    append("${formatBytes(item.speedBytesPerSec)}/s")
                    item.etaSeconds?.let { append(" · ${it}s left") }
                }
            }
            if (speedText.isNotEmpty()) {
                Text(
                    text = speedText,
                    color = SoloColors.Cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        item.errorMessage?.let { err ->
            Text(err, color = SoloColors.Coral, fontSize = 12.sp)
        }

        if (item.savedPaths.isNotEmpty() && item.phase == TransferPhase.COMPLETED) {
            Text(
                text = "Saved: ${item.savedPaths.first()}",
                color = SoloColors.Emerald,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        when {
            item.direction == TransferDirection.INCOMING && item.phase == TransferPhase.PENDING_ACCEPTANCE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BouncyPillButton(
                        text = "Accept",
                        color = SoloColors.Emerald,
                        onClick = onAccept,
                        modifier = Modifier.weight(1f)
                    )
                    BouncyPillButton(
                        text = "Decline",
                        color = SoloColors.SurfaceElevated,
                        textColor = SoloColors.Coral,
                        onClick = onDecline,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item.phase == TransferPhase.PENDING_ACCEPTANCE || item.phase == TransferPhase.TRANSFERRING -> {
                BouncyPillButton(
                    text = "Cancel",
                    color = SoloColors.SurfaceElevated,
                    textColor = SoloColors.Coral,
                    onClick = onCancel
                )
            }
        }
    }
}

private fun phaseLabel(phase: TransferPhase): String = when (phase) {
    TransferPhase.PENDING_ACCEPTANCE -> "Waiting"
    TransferPhase.TRANSFERRING -> "Streaming"
    TransferPhase.VERIFYING -> "Verifying SHA-256"
    TransferPhase.COMPLETED -> "Done"
    TransferPhase.DECLINED -> "Declined"
    TransferPhase.CANCELLED -> "Cancelled"
    TransferPhase.FAILED -> "Failed"
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}
