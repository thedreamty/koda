package dev.koda.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun SquigglySlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    isPlaying: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    thumbColor: Color = activeColor
) {
    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val latestRange by rememberUpdatedState(valueRange)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    val amplitude by animateFloatAsState(
        targetValue = if (isPlaying && !isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "squigglyAmp"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "squigglyThumbWidth"
    )

    val waveTransition = rememberInfiniteTransition(label = "squigglyWave")
    val phase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "squigglyPhase"
    )

    val wavePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                setProgress { target ->
                    val clamped = target.coerceIn(latestRange.start, latestRange.endInclusive)
                    latestOnValueChange(clamped)
                    latestOnFinished()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val s = (latestRange.endInclusive - latestRange.start).coerceAtLeast(1f)
                    latestOnValueChange(latestRange.start + frac * s)
                    latestOnFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val s = (latestRange.endInclusive - latestRange.start).coerceAtLeast(1f)
                        latestOnValueChange(latestRange.start + frac * s)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val s = (latestRange.endInclusive - latestRange.start).coerceAtLeast(1f)
                        latestOnValueChange(latestRange.start + frac * s)
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnFinished()
                    }
                )
            }
    ) {
        trackWidthPx = size.width
        val centerY = size.height / 2f
        val thumbW = thumbWidth.toPx()
        val thumbH = 22.dp.toPx()
        val strokePx = 3.5.dp.toPx()
        val gapPx = 7.dp.toPx()
        val padX = thumbW / 2f + 2.dp.toPx()
        val usableWidth = (size.width - padX * 2f).coerceAtLeast(1f)
        val thumbX = padX + usableWidth * fraction

        // Inactive track
        val inactiveStart = (thumbX + gapPx).coerceAtMost(size.width - padX)
        if (inactiveStart < size.width - padX) {
            drawLine(
                color = inactiveColor,
                start = Offset(inactiveStart, centerY),
                end = Offset(size.width - padX, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }

        // Active squiggly track
        val activeEnd = (thumbX - gapPx).coerceAtLeast(padX)
        if (activeEnd > padX) {
            val maxAmp = 3.dp.toPx() * amplitude
            val wavelengthPx = 28.dp.toPx()
            val omega = (2.0 * PI / wavelengthPx).toFloat()
            val stepPx = 2.dp.toPx()
            val currentPhase = if (isPlaying && !isDragging) phase else 0f

            wavePath.rewind()
            var x = padX
            val firstY = centerY + sin(x * omega - currentPhase) * maxAmp
            wavePath.moveTo(x, firstY)
            while (x < activeEnd) {
                x = (x + stepPx).coerceAtMost(activeEnd)
                val edgeFade = ((activeEnd - x) / 14.dp.toPx()).coerceIn(0f, 1f)
                val y = centerY + sin(x * omega - currentPhase) * maxAmp * edgeFade
                wavePath.lineTo(x, y)
            }
            drawPath(
                path = wavePath,
                color = activeColor,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        // Expressive vertical pill thumb
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(thumbX - thumbW / 2f, centerY - thumbH / 2f),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
        )
    }
}
