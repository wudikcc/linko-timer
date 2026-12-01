package com.cocplus.reminder

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursPolicyTest {

    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun disabledQuietHoursNeverSuppress() {
        val quietHours = QuietHours(enabled = false, startMinutes = 22 * 60, endMinutes = 7 * 60)

        assertFalse(QuietHoursPolicy.isQuiet(quietHours, time(23, 0), utc))
    }

    @Test
    fun sameDayPeriodOnlySuppressesInsideRange() {
        val quietHours = quietHours(9 * 60, 17 * 60)

        assertFalse(QuietHoursPolicy.isQuiet(quietHours, time(8, 59), utc))
        assertTrue(QuietHoursPolicy.isQuiet(quietHours, time(9, 0), utc))
        assertTrue(QuietHoursPolicy.isQuiet(quietHours, time(16, 59), utc))
        assertFalse(QuietHoursPolicy.isQuiet(quietHours, time(17, 0), utc))
    }

    @Test
    fun overnightPeriodSuppressesBeforeAndAfterMidnight() {
        val quietHours = quietHours(22 * 60, 7 * 60)

        assertTrue(QuietHoursPolicy.isQuiet(quietHours, time(23, 30), utc))
        assertTrue(QuietHoursPolicy.isQuiet(quietHours, time(2, 0), utc))
        assertFalse(QuietHoursPolicy.isQuiet(quietHours, time(12, 0), utc))
    }

    @Test
    fun overnightPeriodIncludesStartAndExcludesEnd() {
        val quietHours = quietHours(22 * 60, 7 * 60)

        assertFalse(QuietHoursPolicy.isQuiet(quietHours, time(21, 59), utc))
        assertTrue(QuietHoursPolicy.isQuiet(quietHours, time(22, 0), utc))
        assertTrue(QuietHoursPolicy.isQuiet(quietHours, time(6, 59), utc))
        assertFalse(QuietHoursPolicy.isQuiet(quietHours, time(7, 0), utc))
    }

    @Test
    fun equalStartAndEndMeansEmptyPeriod() {
        val quietHours = quietHours(22 * 60, 22 * 60)

        assertFalse(QuietHoursPolicy.isQuiet(quietHours, time(22, 0), utc))
        assertFalse(QuietHoursPolicy.isQuiet(quietHours, time(12, 0), utc))
    }

    @Test
    fun timestampUsesProvidedTimeZone() {
        val quietHours = quietHours(7 * 60, 8 * 60)
        val timestamp = time(23, 30)
        val shanghai = TimeZone.getTimeZone("Asia/Shanghai")

        assertFalse(QuietHoursPolicy.isQuiet(quietHours, timestamp, utc))
        assertTrue(QuietHoursPolicy.isQuiet(quietHours, timestamp, shanghai))
    }

    @Test
    fun scheduledOrReceivedTimeInPeriodSuppressesNotification() {
        val quietHours = quietHours(22 * 60, 7 * 60)

        assertTrue(QuietHoursPolicy.shouldSuppress(quietHours, time(23, 0), time(8, 0), utc))
        assertTrue(QuietHoursPolicy.shouldSuppress(quietHours, time(21, 0), time(22, 0), utc))
        assertFalse(QuietHoursPolicy.shouldSuppress(quietHours, time(20, 0), time(21, 0), utc))
    }

    private fun quietHours(startMinutes: Int, endMinutes: Int) = QuietHours(
        enabled = true,
        startMinutes = startMinutes,
        endMinutes = endMinutes,
    )

    private fun time(hour: Int, minute: Int, timeZone: TimeZone = utc): Long =
        Calendar.getInstance(timeZone).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 23, hour, minute, 0)
        }.timeInMillis
}
