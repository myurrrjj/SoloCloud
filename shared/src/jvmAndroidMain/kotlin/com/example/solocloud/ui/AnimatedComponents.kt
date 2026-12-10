package com.example.solocloud.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.solocloud.transfer.TransferDirection
import com.example.solocloud.transfer.TransferPhase
import com.example.solocloud.transfer.TransferSnapshot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object ExpressiveMotion {
    // Weighty, tactile M3 Expressive spatial springs
    fun <T> spatialSpring() = spring<T>(dampingRatio = 0.54f, stiffness = 360f)
    fun <T> weightySpring() = spring<T>(dampingRatio = 0.60f, stiffness = 240f)
    fun <T> snappySpring() = spring<T>(dampingRatio = 0.70f, stiffness = 500f)
}

enum class SoloGlyph {
    SEND, RECEIVE, KEY, LINK, CLOSE, CHECK, ALERT, WAVE
}

@Composable
fun SoloGlyphIcon(
    glyph: SoloGlyph,
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(
            width = w * 0.13f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        when (glyph) {
            SoloGlyph.SEND -> {
                val path = Path().apply {
                    moveTo(w * 0.24f, h * 0.76f)
                    lineTo(w * 0.76f, h * 0.24f)
                    moveTo(w * 0.38f, h * 0.24f)
                    lineTo(w * 0.76f, h * 0.24f)
                    lineTo(w * 0.76f, h * 0.62f)
                }
                drawPath(path, color = tint, style = stroke)
            }

            SoloGlyph.RECEIVE -> {
                val path = Path().apply {
                    moveTo(w * 0.76f, h * 0.24f)
                    lineTo(w * 0.24f, h * 0.76f)
                    moveTo(w * 0.62f, h * 0.76f)
                    lineTo(w * 0.24f, h * 0.76f)
                    lineTo(w * 0.24f, h * 0.38f)
                }
                drawPath(path, color = tint, style = stroke)
            }

            SoloGlyph.KEY -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.22f,
                    center = Offset(w * 0.34f, h * 0.50f),
                    style = stroke
                )
                val path = Path().apply {
                    moveTo(w * 0.56f, h * 0.50f)
                    lineTo(w * 0.88f, h * 0.50f)
                    moveTo(w * 0.74f, h * 0.50f)
                    lineTo(w * 0.74f, h * 0.68f)
                    moveTo(w * 0.86f, h * 0.50f)
                    lineTo(w * 0.86f, h * 0.64f)
                }
                drawPath(path, color = tint, style = stroke)
            }

            SoloGlyph.LINK -> {
                val path = Path().apply {
                    moveTo(w * 0.38f, h * 0.62f)
                    lineTo(w * 0.62f, h * 0.38f)
                }
                drawPath(path, color = tint, style = stroke)
                drawCircle(
                    tint,
                    radius = w * 0.17f,
                    center = Offset(w * 0.28f, h * 0.72f),
                    style = stroke
                )
                drawCircle(
                    tint,
                    radius = w * 0.17f,
                    center = Offset(w * 0.72f, h * 0.28f),
                    style = stroke
                )
            }

            SoloGlyph.CLOSE -> {
                val path = Path().apply {
                    moveTo(w * 0.25f, h * 0.25f)
                    lineTo(w * 0.75f, h * 0.75f)
                    moveTo(w * 0.75f, h * 0.25f)
                    lineTo(w * 0.25f, h * 0.75f)
                }
                drawPath(path, color = tint, style = stroke)
            }

            SoloGlyph.CHECK -> {
                val path = Path().apply {
                    moveTo(w * 0.20f, h * 0.54f)
                    lineTo(w * 0.42f, h * 0.76f)
                    lineTo(w * 0.82f, h * 0.28f)
                }
                drawPath(path, color = tint, style = stroke)
            }

            SoloGlyph.ALERT -> {
                val path = Path().apply {
                    moveTo(w * 0.50f, h * 0.22f)
                    lineTo(w * 0.50f, h * 0.58f)
                }
                drawPath(path, color = tint, style = stroke)
                drawCircle(tint, radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.77f))
            }

            SoloGlyph.WAVE -> {
                drawCircle(tint, radius = w * 0.14f, center = Offset(w * 0.50f, h * 0.50f))
                drawCircle(
                    tint.copy(alpha = 0.65f),
                    radius = w * 0.30f,
                    center = Offset(w * 0.50f, h * 0.50f),
                    style = stroke
                )
                drawCircle(
                    tint.copy(alpha = 0.30f),
                    radius = w * 0.45f,
                    center = Offset(w * 0.50f, h * 0.50f),
                    style = stroke
                )
            }
        }
    }
}

@Composable
fun BouncyPillButton(
    text: String,
    color: Color,
    textColor: Color = SoloColors.OnPrimary,
    glyph: SoloGlyph? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else 1f,
        animationSpec = ExpressiveMotion.spatialSpring()
    )
    // Signature M3 Expressive shape morph: full pill -> tactile squircle on press
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed && enabled) 14.dp else 28.dp,
        animationSpec = ExpressiveMotion.spatialSpring()
    )
    val pressOffsetY by animateFloatAsState(
        targetValue = if (pressed && enabled) 2.5f else 0f,
        animationSpec = ExpressiveMotion.snappySpring()
    )
    val bg by animateColorAsState(
        targetValue = if (enabled) color else SoloColors.SurfaceHigh,
        animationSpec = tween(220)
    )
    val fg by animateColorAsState(
        targetValue = if (enabled) textColor else SoloColors.TextMuted,
        animationSpec = tween(220)
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = pressOffsetY
            }
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 20.dp)
    ) {
        if (glyph != null) {
            SoloGlyphIcon(glyph = glyph, tint = fg, modifier = Modifier.size(17.dp))
        }
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun RadarPulseBadge(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition()
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    val badgeFill by animateColorAsState(
        targetValue = if (active) SoloColors.PrimaryContainer else SoloColors.SurfaceHigh,
        animationSpec = tween(400)
    )
    val glyphTint by animateColorAsState(
        targetValue = if (active) SoloColors.Primary else SoloColors.TextMuted,
        animationSpec = tween(400)
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(60.dp)
    ) {
        Canvas(modifier = Modifier.size(60.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            if (active) {
                drawCircle(
                    color = SoloColors.Primary.copy(alpha = (1f - ripple) * 0.28f),
                    radius = maxR * (0.62f + ripple * 0.38f),
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            // M3 Expressive 10-lobe scalloped organic shape
            val lobes = 10
            val baseR = maxR * 0.68f * (if (active) breathe else 1f)
            val amp = maxR * 0.085f
            val rotRad = (if (active) rotation else 0f) * (PI / 180.0)
            val path = Path()
            val steps = 120
            for (i in 0..steps) {
                val theta = (2.0 * PI * i) / steps
                val r = baseR + amp * cos(lobes * theta)
                val x = center.x + (r * cos(theta + rotRad)).toFloat()
                val y = center.y + (r * sin(theta + rotRad)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = badgeFill)
        }

        SoloGlyphIcon(
            glyph = SoloGlyph.WAVE,
            tint = glyphTint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun LiquidWaveProgressBar(
    progress: Float,
    phase: TransferPhase,
    modifier: Modifier = Modifier
) {
    val isActiveWave = phase == TransferPhase.TRANSFERRING || phase == TransferPhase.VERIFYING
    val animatedProgress by animateFloatAsState(
        targetValue = when (phase) {
            TransferPhase.COMPLETED, TransferPhase.VERIFYING -> 1f
            else -> progress.coerceIn(0f, 1f)
        },
        animationSpec = ExpressiveMotion.weightySpring()
    )
    val waveAmplitudeFactor by animateFloatAsState(
        targetValue = if (isActiveWave) 1f else 0f,
        animationSpec = ExpressiveMotion.weightySpring()
    )
    val activeColor by animateColorAsState(
        targetValue = when (phase) {
            TransferPhase.COMPLETED -> SoloColors.Secondary
            TransferPhase.VERIFYING -> SoloColors.Tertiary
            TransferPhase.FAILED, TransferPhase.DECLINED, TransferPhase.CANCELLED -> SoloColors.Error
            else -> SoloColors.Primary
        },
        animationSpec = tween(320)
    )

    val infinite = rememberInfiniteTransition()
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1_100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    // Signature Material 3 Expressive Wavy Linear Progress Indicator
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        val midY = size.height / 2f
        val strokeWidth = 5.5.dp.toPx()
        val pad = strokeWidth / 2f
        val usableWidth = (size.width - pad * 2f).coerceAtLeast(1f)
        val activeEndX = pad + usableWidth * animatedProgress
        val gap = 8.dp.toPx()

        // Remaining tonal track + end stop dot
        val trackStartX =
            if (animatedProgress > 0.01f) (activeEndX + gap).coerceAtMost(size.width - pad) else pad
        if (trackStartX < size.width - pad) {
            drawLine(
                color = SoloColors.SurfaceHighest,
                start = Offset(trackStartX, midY),
                end = Offset(size.width - pad, midY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        if (animatedProgress < 0.99f) {
            drawCircle(
                color = activeColor.copy(alpha = 0.45f),
                radius = strokeWidth * 0.42f,
                center = Offset(size.width - pad, midY)
            )
        }

        // Active wavy segment
        if (animatedProgress > 0.005f) {
            val amp = 4.2.dp.toPx() * waveAmplitudeFactor
            val wavelength = 34.dp.toPx()
            val path = Path()
            val step = 3.dp.toPx()
            var x = pad
            var first = true
            while (x <= activeEndX) {
                val y = midY + sin(((x - pad) / wavelength) * (2f * PI).toFloat() - wavePhase) * amp
                if (first) {
                    path.moveTo(x, y)
                    first = false
                } else {
                    path.lineTo(x, y)
                }
                x += step
            }
            val endY =
                midY + sin(((activeEndX - pad) / wavelength) * (2f * PI).toFloat() - wavePhase) * amp
            path.lineTo(activeEndX, endY)

            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
fun ExpressiveSegmentedPillNav(
    selectedIndex: Int,
    labels: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = ExpressiveMotion.spatialSpring()
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(SoloColors.Surface)
            .padding(6.dp)
    ) {
        val segmentWidth = maxWidth / labels.size
        // Weighty spring-sliding active pill
        Box(
            modifier = Modifier
                .offset(x = segmentWidth * animatedIndex)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(26.dp))
                .background(SoloColors.PrimaryContainer)
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            labels.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) SoloColors.OnPrimaryContainer else SoloColors.TextSecondary,
                    animationSpec = tween(220)
                )
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onSelect(idx) }
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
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
    val containerTone by animateColorAsState(
        targetValue = when (item.phase) {
            TransferPhase.COMPLETED -> SoloColors.SecondaryContainer.copy(alpha = 0.42f)
            TransferPhase.FAILED, TransferPhase.DECLINED, TransferPhase.CANCELLED ->
                SoloColors.ErrorContainer.copy(alpha = 0.36f)

            else -> SoloColors.Surface
        },
        animationSpec = tween(350)
    )
    val badgeBg by animateColorAsState(
        targetValue = when (item.phase) {
            TransferPhase.COMPLETED -> SoloColors.SecondaryContainer
            TransferPhase.VERIFYING, TransferPhase.PENDING_ACCEPTANCE -> SoloColors.TertiaryContainer
            TransferPhase.FAILED, TransferPhase.DECLINED, TransferPhase.CANCELLED -> SoloColors.ErrorContainer
            TransferPhase.TRANSFERRING -> SoloColors.PrimaryContainer
        },
        animationSpec = tween(300)
    )
    val badgeFg by animateColorAsState(
        targetValue = when (item.phase) {
            TransferPhase.COMPLETED -> SoloColors.OnSecondaryContainer
            TransferPhase.VERIFYING, TransferPhase.PENDING_ACCEPTANCE -> SoloColors.OnTertiaryContainer
            TransferPhase.FAILED, TransferPhase.DECLINED, TransferPhase.CANCELLED -> SoloColors.OnErrorContainer
            TransferPhase.TRANSFERRING -> SoloColors.OnPrimaryContainer
        },
        animationSpec = tween(300)
    )

    val title = if (item.fileNames.size == 1) {
        item.fileNames.first()
    } else {
        "${item.fileNames.first()} +${item.fileNames.size - 1} more"
    }

    val glyph = when (item.phase) {
        TransferPhase.COMPLETED -> SoloGlyph.CHECK
        TransferPhase.FAILED, TransferPhase.DECLINED, TransferPhase.CANCELLED -> SoloGlyph.ALERT
        else -> if (item.direction == TransferDirection.OUTGOING) SoloGlyph.SEND else SoloGlyph.RECEIVE
    }

    val percentText = when (item.phase) {
        TransferPhase.COMPLETED -> "100%"
        TransferPhase.VERIFYING -> "SHA-256"
        else -> "${(item.progressFraction.coerceIn(0f, 1f) * 100).toInt()}%"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(containerTone)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(badgeBg)
                ) {
                    SoloGlyphIcon(glyph = glyph, tint = badgeFg, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        color = SoloColors.TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${if (item.direction == TransferDirection.OUTGOING) "To" else "From"} ${item.peerName}",
                        color = SoloColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = phaseLabel(item.phase),
                    color = badgeFg,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        LiquidWaveProgressBar(
            progress = item.progressFraction,
            phase = item.phase
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val bytesText = if (item.totalBytes != null) {
                "${formatBytes(item.transferredBytes)} / ${formatBytes(item.totalBytes)}"
            } else {
                formatBytes(item.transferredBytes)
            }
            Text(
                text = bytesText,
                color = SoloColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )

            val rightMetric = buildString {
                if (item.speedBytesPerSec > 0L && item.phase == TransferPhase.TRANSFERRING) {
                    append("${formatBytes(item.speedBytesPerSec)}/s")
                    item.etaSeconds?.let { append(" · ${it}s") }
                    append(" · ")
                }
                append(percentText)
            }
            Text(
                text = rightMetric,
                color = when (item.phase) {
                    TransferPhase.COMPLETED -> SoloColors.Secondary
                    TransferPhase.FAILED, TransferPhase.DECLINED, TransferPhase.CANCELLED -> SoloColors.Error
                    else -> SoloColors.Primary
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        item.errorMessage?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SoloColors.ErrorContainer.copy(alpha = 0.7f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = err,
                    color = SoloColors.OnErrorContainer,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (item.savedPaths.isNotEmpty() && item.phase == TransferPhase.COMPLETED) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SoloColors.SecondaryContainer.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = "Saved to ${item.savedPaths.first()}",
                    color = SoloColors.OnSecondaryContainer,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        when {
            item.direction == TransferDirection.INCOMING && item.phase == TransferPhase.PENDING_ACCEPTANCE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BouncyPillButton(
                        text = "Accept",
                        color = SoloColors.Secondary,
                        textColor = SoloColors.OnSecondary,
                        glyph = SoloGlyph.CHECK,
                        height = 46.dp,
                        onClick = onAccept,
                        modifier = Modifier.weight(1f)
                    )
                    BouncyPillButton(
                        text = "Decline",
                        color = SoloColors.ErrorContainer,
                        textColor = SoloColors.OnErrorContainer,
                        glyph = SoloGlyph.CLOSE,
                        height = 46.dp,
                        onClick = onDecline,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item.phase == TransferPhase.PENDING_ACCEPTANCE || item.phase == TransferPhase.TRANSFERRING -> {
                BouncyPillButton(
                    text = "Cancel",
                    color = SoloColors.SurfaceHigh,
                    textColor = SoloColors.Error,
                    glyph = SoloGlyph.CLOSE,
                    height = 44.dp,
                    onClick = onCancel
                )
            }
        }
    }
}

private fun phaseLabel(phase: TransferPhase): String = when (phase) {
    TransferPhase.PENDING_ACCEPTANCE -> "INCOMING"
    TransferPhase.TRANSFERRING -> "STREAMING"
    TransferPhase.VERIFYING -> "VERIFYING"
    TransferPhase.COMPLETED -> "COMPLETE"
    TransferPhase.DECLINED -> "DECLINED"
    TransferPhase.CANCELLED -> "CANCELLED"
    TransferPhase.FAILED -> "FAILED"
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}
