package dev.koda.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerDialMathTest {
    @Test
    fun wrapsClockwisePastTwelveIntoSecondAndThirdRing() {
        val nearHour = 58f
        val crossed = SleepTimerDialMath.applyAngleDelta(
            currentMinutes = nearHour,
            prevAngleDeg = 348f, // 58 min
            newAngleDeg = 18f    // +30 deg = +5 min -> 63 min
        )
        assertEquals(63f, crossed, 0.01f)

        val ringThree = SleepTimerDialMath.applyAngleDelta(
            currentMinutes = 118f,
            prevAngleDeg = 348f,
            newAngleDeg = 30f    // +42 deg = +7 min -> 125 min
        )
        assertEquals(125f, ringThree, 0.01f)
    }

    @Test
    fun unwindsCounterClockwiseAndClampsBounds() {
        val unwound = SleepTimerDialMath.applyAngleDelta(
            currentMinutes = 62f,
            prevAngleDeg = 12f,
            newAngleDeg = 348f   // -24 deg = -4 min -> 58 min
        )
        assertEquals(58f, unwound, 0.01f)

        val clampedLow = SleepTimerDialMath.applyAngleDelta(
            currentMinutes = 2f,
            prevAngleDeg = 12f,
            newAngleDeg = 300f
        )
        assertEquals(0f, clampedLow, 0.01f)

        val clampedHigh = SleepTimerDialMath.applyAngleDelta(
            currentMinutes = 178f,
            prevAngleDeg = 348f,
            newAngleDeg = 60f
        )
        assertEquals(180f, clampedHigh, 0.01f)
    }

    @Test
    fun angleDegreesStartsAtTwelveOClock() {
        assertEquals(0f, SleepTimerDialMath.angleDegreesFromCenter(0f, -10f), 0.1f)
        assertEquals(90f, SleepTimerDialMath.angleDegreesFromCenter(10f, 0f), 0.1f)
        assertEquals(180f, SleepTimerDialMath.angleDegreesFromCenter(0f, 10f), 0.1f)
        assertEquals(270f, SleepTimerDialMath.angleDegreesFromCenter(-10f, 0f), 0.1f)
    }
}
