package com.pasha.skincare

import com.pasha.skincare.data.Course
import com.pasha.skincare.data.CoursePause
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Day numbers and the end date of a course, with pauses taken into account.
 * Option A (pauseExtends = true): paused days are not counted, so the end moves later.
 * Option B (pauseExtends = false): the calendar keeps counting and the end date stays fixed.
 */
object CourseMath {
    private fun last(p: CoursePause, today: LocalDate): LocalDate = p.toDate?.let { LocalDate.parse(it) } ?: today

    fun isPaused(pauses: List<CoursePause>, date: LocalDate, today: LocalDate = LocalDate.now()): Boolean =
        pauses.any { !date.isBefore(LocalDate.parse(it.fromDate)) && !date.isAfter(last(it, today)) }

    /** How many paused days fall on or before the given date. */
    fun pausedDaysThrough(pauses: List<CoursePause>, date: LocalDate, today: LocalDate = LocalDate.now()): Int =
        pauses.sumOf { p ->
            val from = LocalDate.parse(p.fromDate)
            val to = minOf(last(p, today), date)
            if (to.isBefore(from)) 0 else (ChronoUnit.DAYS.between(from, to) + 1).toInt()
        }

    fun dayNumber(course: Course, pauses: List<CoursePause>, date: LocalDate, today: LocalDate = LocalDate.now()): Int {
        val raw = (ChronoUnit.DAYS.between(LocalDate.parse(course.startDate), date) + 1).toInt()
        return if (course.pauseExtends) raw - pausedDaysThrough(pauses, date, today) else raw
    }

    fun endDate(course: Course, pauses: List<CoursePause>, today: LocalDate = LocalDate.now()): LocalDate {
        val base = LocalDate.parse(course.startDate).plusDays(course.durationDays.toLong() - 1)
        if (!course.pauseExtends) return base
        val total = pausedDaysThrough(pauses, LocalDate.now().plusYears(50), today)
        return base.plusDays(total.toLong())
    }
}
