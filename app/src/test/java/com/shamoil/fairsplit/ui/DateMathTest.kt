package com.shamoil.fairsplit.ui

import com.shamoil.fairsplit.ui.components.DateMath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** The date field works in local days while the picker works in UTC; these must round-trip. */
class DateMathTest {
    private lateinit var saved: TimeZone

    @Before fun pakistan() { saved = TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Karachi")) }
    @After fun restore() { TimeZone.setDefault(saved) }

    private fun local(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis

    @Test fun pickerRoundTripKeepsTheSameCalendarDay() {
        // 2 Dec, 1:30 am in Karachi is still 1 Dec in UTC: the picker must still show 2 Dec.
        val early = local(2026, 12, 2, 1, 30)
        assertEquals(local(2026, 12, 2), DateMath.fromUtcMidnight(DateMath.toUtcMidnight(early)))
        val late = local(2026, 12, 2, 23, 50)
        assertEquals(local(2026, 12, 2), DateMath.fromUtcMidnight(DateMath.toUtcMidnight(late)))
    }

    @Test fun pickingADayKeepsTheTimeOfDay() {
        val original = local(2026, 12, 2, 18, 45)
        val moved = DateMath.onDay(local(2026, 11, 28), original)
        assertEquals(local(2026, 11, 28, 18, 45), moved)
    }

    @Test fun yesterdayCrossesMonths() {
        assertEquals(local(2026, 11, 30), DateMath.addDays(local(2026, 12, 1), -1))
        assertEquals(local(2026, 12, 2), DateMath.startOfDay(local(2026, 12, 2, 15, 0)))
    }
}
