package dev.koda.feature.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.koda.core.designsystem.TabularNumStyle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object SleepTimerDialMath {
    const val MAX_MINUTES = 180

    /**
     * Returns angle in [0, 360) with 0 degrees at 12 o'clock, increasing clockwise.
     */
    fun angleDegreesFromCenter(dx: Float, dy: Float): Float {
        val raw = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
        return ((raw % 360f) + 360f) % 360f
    }

    /**
     * Applies shortest-arc angular delta so wrapping past 12 o'clock adds/removes hours smoothly.
     */
    fun applyAngleDelta(
        currentMinutes: Float,
        prevAngleDeg: Float,
        newAngleDeg: Float,
        maxMinutes: Int = MAX_MINUTES
    ): Float {
        var delta = newAngleDeg - prevAngleDeg
        while (delta > 180f) delta -= 360f
        while (delta < -180f) delta += 360f
        val deltaMinutes = delta / 6f
        return (currentMinutes + deltaMinutes).coerceIn(0f, maxMinutes.toFloat())
    }
}

@Composable
fun MultiRingSleepTimerDial(
    minutes: Int,
    accentColor: Color,
    onMinutesChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val ring1Color = accentColor
    val ring2Color = lerp(accentColor, MaterialTheme.colorScheme.tertiary, 0.45f)
    val ring3Color = lerp(accentColor, MaterialTheme.colorScheme.secondary, 0.6f)
    val thumbFill = MaterialTheme.colorScheme.surface
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)

    var dragMinutes by remember { mutableFloatStateOf(minutes.toFloat()) }
    var prevAngle by remember { mutableFloatStateOf(0f) }
    var lastHapticBucket by remember { mutableIntStateOf(minutes / 5) }

    // Keep internal float synced when presets change minutes externally.
    val displayMinutes = minutes.coerceIn(0, SleepTimerDialMath.MAX_MINUTES)
    val latestMinutes by rememberUpdatedState(displayMinutes)

    Box(
        modifier = modifier.size(248.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val angle = SleepTimerDialMath.angleDegreesFromCenter(offset.x - cx, offset.y - cy)
                        val ringHours = ((latestMinutes - 1).coerceAtLeast(0)) / 60
                        val target = (ringHours * 60 + (angle / 6f).roundToInt()).coerceIn(1, SleepTimerDialMath.MAX_MINUTES)
                        dragMinutes = target.toFloat()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMinutesChange(target)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            dragMinutes = latestMinutes.toFloat()
                            prevAngle = SleepTimerDialMath.angleDegreesFromCenter(start.x - cx, start.y - cy)
                            lastHapticBucket = latestMinutes / 5
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val angle = SleepTimerDialMath.angleDegreesFromCenter(
                                change.position.x - cx,
                                change.position.y - cy
                            )
                            val next = SleepTimerDialMath.applyAngleDelta(dragMinutes, prevAngle, angle)
                            dragMinutes = next
                            prevAngle = angle
                            val rounded = next.roundToInt()
                            val bucket = rounded / 5
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onMinutesChange(rounded)
                        }
                    )
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokePx = 15.dp.toPx()
            val ringGapPx = 20.dp.toPx()
            val outerRadius = (size.minDimension / 2f) - strokePx - 8.dp.toPx()

            // Subtle 5-minute ticks around outer perimeter.
            for (i in 0 until 12) {
                val deg = i * 30.0 - 90.0
                val rad = deg * PI / 180.0
                val rStart = outerRadius + strokePx * 0.65f
                val rEnd = outerRadius + strokePx * 0.92f
                drawLine(
                    color = tickColor,
                    start = Offset(
                        center.x + (rStart * cos(rad)).toFloat(),
                        center.y + (rStart * sin(rad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (rEnd * cos(rad)).toFloat(),
                        center.y + (rEnd * sin(rad)).toFloat()
                    ),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Ring 1 (0..60m)
            val r1 = outerRadius
            val r2 = outerRadius - ringGapPx
            val r3 = outerRadius - ringGapPx * 2f

            drawCircle(
                color = trackColor,
                radius = r1,
                center = center,
                style = Stroke(width = strokePx)
            )
            val sweep1 = (displayMinutes.coerceIn(0, 60) / 60f) * 360f
            if (sweep1 > 0f) {
                drawArc(
                    color = ring1Color,
                    startAngle = -90f,
                    sweepAngle = sweep1,
                    useCenter = false,
                    topLeft = Offset(center.x - r1, center.y - r1),
                    size = Size(r1 * 2f, r1 * 2f),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Ring 2 (60..120m) appears smoothly once past 1 hour.
            if (displayMinutes > 60) {
                drawCircle(
                    color = trackColor.copy(alpha = 0.7f),
                    radius = r2,
                    center = center,
                    style = Stroke(width = strokePx * 0.9f)
                )
                val sweep2 = ((displayMinutes - 60).coerceIn(0, 60) / 60f) * 360f
                if (sweep2 > 0f) {
                    drawArc(
                        color = ring2Color,
                        startAngle = -90f,
                        sweepAngle = sweep2,
                        useCenter = false,
                        topLeft = Offset(center.x - r2, center.y - r2),
                        size = Size(r2 * 2f, r2 * 2f),
                        style = Stroke(width = strokePx * 0.9f, cap = StrokeCap.Round)
                    )
                }
            }

            // Ring 3 (120..180m) appears past 2 hours.
            if (displayMinutes > 120) {
                drawCircle(
                    color = trackColor.copy(alpha = 0.55f),
                    radius = r3,
                    center = center,
                    style = Stroke(width = strokePx * 0.8f)
                )
                val sweep3 = ((displayMinutes - 120).coerceIn(0, 60) / 60f) * 360f
                if (sweep3 > 0f) {
                    drawArc(
                        color = ring3Color,
                        startAngle = -90f,
                        sweepAngle = sweep3,
                        useCenter = false,
                        topLeft = Offset(center.x - r3, center.y - r3),
                        size = Size(r3 * 2f, r3 * 2f),
                        style = Stroke(width = strokePx * 0.8f, cap = StrokeCap.Round)
                    )
                }
            }

            // Active draggable thumb rides on the tip of the outermost active ring.
            val (activeRadius, activeColor, activeSweep) = when {
                displayMinutes > 120 -> Triple(r3, ring3Color, ((displayMinutes - 120) / 60f) * 360f)
                displayMinutes > 60 -> Triple(r2, ring2Color, ((displayMinutes - 60) / 60f) * 360f)
                else -> Triple(r1, ring1Color, (displayMinutes / 60f) * 360f)
            }
            val thumbAngleRad = (activeSweep - 90f) * PI / 180.0
            val thumbCenter = Offset(
                center.x + (activeRadius * cos(thumbAngleRad)).toFloat(),
                center.y + (activeRadius * sin(thumbAngleRad)).toFloat()
            )
            drawCircle(
                color = activeColor,
                radius = strokePx * 0.72f,
                center = thumbCenter
            )
            drawCircle(
                color = thumbFill,
                radius = strokePx * 0.34f,
                center = thumbCenter
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val hours = displayMinutes / 60
            val mins = displayMinutes % 60
            val readout = when {
                displayMinutes <= 0 -> stringResource(R.string.sleep_off)
                hours > 0 && mins > 0 -> stringResource(R.string.sleep_hours_minutes, hours, mins)
                hours > 0 -> stringResource(R.string.sleep_hours_only, hours)
                else -> stringResource(R.string.sleep_minutes, mins)
            }
            Text(
                text = readout,
                style = MaterialTheme.typography.headlineSmall.merge(TabularNumStyle).copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
