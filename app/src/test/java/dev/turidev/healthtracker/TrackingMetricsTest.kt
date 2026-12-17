package dev.turidev.healthtracker

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TrackingMetricsTest {
    @Test fun weeksStartMondayAndMonthsHandleLeapYears() {
        assertEquals(LocalDate.parse("2024-02-26") to LocalDate.parse("2024-03-03"),
            TrackingMetrics.period(LocalDate.parse("2024-03-01"), false))
        assertEquals(LocalDate.parse("2024-02-01") to LocalDate.parse("2024-02-29"),
            TrackingMetrics.period(LocalDate.parse("2024-02-10"), true))
    }
    @Test fun currentDayIsNotMissed() {
        val result = TrackingMetrics.activity(listOf(
            ActivityDay("2026-01-01", 1000, 1500),
            ActivityDay("2026-01-02", 1000, null),
            ActivityDay("2026-01-03", 1000, null)), LocalDate.parse("2026-01-03"))
        assertEquals(1, result.completed)
        assertEquals(1, result.missed)
        assertEquals(0.5, result.dailyAverage, 0.0001)
    }
    @Test fun adherenceCountsDaysAndExcludesToday() {
        fun dose(day: String, taken: Boolean) = Dose(day, day, 1, "A", "", "09:00", taken)
        val result = TrackingMetrics.doses(listOf(dose("2026-01-01", false), dose("2026-01-01", false),
            dose("2026-01-02", true), dose("2026-01-03", false)), LocalDate.parse("2026-01-03"))
        assertEquals(DoseSummary(1, 3, 1), result)
    }
    @Test fun weightChangeRequiresTwoMeasurements() {
        assertNull(TrackingMetrics.weightChange(listOf(Weight("2026-01-01", 70000))))
        assertEquals(-0.2, TrackingMetrics.weightChange(listOf(Weight("2026-01-02", 69800), Weight("2026-01-01", 70000)))!!, 0.0001)
    }
}
