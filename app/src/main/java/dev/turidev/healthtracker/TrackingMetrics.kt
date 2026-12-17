package dev.turidev.healthtracker

import java.time.LocalDate

data class ActivitySummary(val kilometers: Double, val dailyAverage: Double, val completed: Int, val missed: Int)
data class DoseSummary(val taken: Int, val expected: Int, val missedDays: Int)

object TrackingMetrics {
    fun period(anchor: LocalDate, monthly: Boolean): Pair<LocalDate, LocalDate> {
        val first = if (monthly) anchor.withDayOfMonth(1) else anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
        return first to if (monthly) first.plusMonths(1).minusDays(1) else first.plusDays(6)
    }
    fun activity(days: List<ActivityDay>, today: LocalDate): ActivitySummary {
        val total = days.sumOf { it.meters ?: 0L } / 1000.0
        val completed = days.count { it.goalMeters != null && it.meters != null && it.meters >= it.goalMeters }
        val missed = days.count { it.day < today.toString() && it.goalMeters != null && (it.meters ?: 0L) < it.goalMeters }
        return ActivitySummary(total, if (days.isEmpty()) 0.0 else total / days.size, completed, missed)
    }
    fun doses(doses: List<Dose>, today: LocalDate): DoseSummary {
        val closed = doses.filter { it.day < today.toString() }
        return DoseSummary(closed.count { it.taken }, closed.size, closed.filter { !it.taken }.map { it.day }.distinct().size)
    }
    fun weightChange(weights: List<Weight>): Double? {
        val ordered = weights.sortedBy { it.day }
        return if (ordered.size < 2) null else (ordered.last().grams - ordered.first().grams) / 1000.0
    }
}
