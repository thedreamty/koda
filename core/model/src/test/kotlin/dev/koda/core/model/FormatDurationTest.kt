package dev.koda.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatDurationTest {
    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:05", formatDuration(5_400L))
        assertEquals("3:42", formatDuration(222_000L))
    }

    @Test
    fun formatsHoursWhenLongerThanAnHour() {
        assertEquals("1:05:09", formatDuration(3_909_000L))
    }

    @Test
    fun clampsNegativeValuesToZero() {
        assertEquals("0:00", formatDuration(-1_500L))
    }
}
