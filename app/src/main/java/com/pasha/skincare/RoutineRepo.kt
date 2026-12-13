package com.pasha.skincare

import com.pasha.skincare.data.AppDao
import com.pasha.skincare.data.Assignment
import com.pasha.skincare.data.BodyPart
import com.pasha.skincare.data.Course
import com.pasha.skincare.data.DailyRecord
import com.pasha.skincare.data.Product
import com.pasha.skincare.data.Treatment
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Shared by the app screen and the widgets, so both always show the same thing. */
object RoutineRepo {
    fun buildUi(
        session: String,
        course: Course,
        date: String,
        assignments: List<Assignment>,
        treatments: List<Treatment>,
        products: List<Product>,
        bodyParts: List<BodyPart>,
        records: List<DailyRecord>,
        pauses: List<com.pasha.skincare.data.CoursePause> = emptyList(),
    ): RoutineUi {
        val d = LocalDate.parse(date)
        val paused = CourseMath.isPaused(pauses, d)
        val items = if (paused) emptyList() else assignments.mapNotNull { a ->
            val t = treatments.firstOrNull { it.id == a.treatmentId } ?: return@mapNotNull null
            val product = products.firstOrNull { it.id == t.productId }
            val part = bodyParts.firstOrNull { it.id == t.bodyPartId }
            val done = records.firstOrNull { it.treatmentId == t.id }?.completed == true
            RoutineItem(
                treatmentId = t.id,
                icon = part?.icon ?: "•",
                title = t.name?.takeIf { it.isNotBlank() } ?: (product?.name ?: "Treatment"),
                subtitle = listOfNotNull(part?.name, t.procedure.takeIf { it.isNotBlank() }).joinToString(" · "),
                done = done,
                photo = product?.photoPath,
            )
        }
        val day = CourseMath.dayNumber(course, pauses, d)
        return RoutineUi(session, course.name, day, course.durationDays, items, paused)
    }

    suspend fun snapshot(dao: AppDao, session: String, date: String): RoutineUi {
        val course = dao.activeCourseOnce() ?: return RoutineUi(session, null, null, null, emptyList())
        return buildUi(
            session, course, date,
            dao.assignmentsOnOnce(course.id, session, date, com.pasha.skincare.data.dayTypeOf(date)),
            dao.allTreatmentsOnce(), dao.allProductsOnce(), dao.allBodyPartsOnce(),
            dao.recordsOnce(date, session),
            dao.pausesOnce(course.id),
        )
    }

    /** Checks or unchecks one treatment for the given day, keeping a copy of what it was that day. */
    suspend fun toggle(dao: AppDao, session: String, treatmentId: Long, date: String, courseId: Long? = null) {
        val course = (if (courseId != null) dao.courseById(courseId) else dao.activeCourseOnce()) ?: return
        val existing = dao.record(date, session, treatmentId)
        val nowDone = existing?.completed != true
        val t = dao.treatmentById(treatmentId) ?: return
        val product = dao.productById(t.productId)
        val part = dao.bodyPartById(t.bodyPartId)
        dao.upsertRecord(
            DailyRecord(
                id = existing?.id ?: 0,
                courseId = course.id,
                date = date,
                session = session,
                treatmentId = t.id,
                completed = nowDone,
                completedAt = if (nowDone) System.currentTimeMillis() else null,
                bodyPartName = part?.name ?: "",
                bodyPartIcon = part?.icon ?: "",
                productName = product?.name ?: "",
                procedure = t.procedure,
                treatmentName = t.name,
            ),
        )
        AppLog.i("Routine", "$session treatment #$treatmentId ${if (nowDone) "checked" else "unchecked"} for $date")
    }
}

/** When each routine may be edited freely. Outside these hours the widget is locked. Times are saved in settings. */
object ActiveWindows {
    private var prefs: android.content.SharedPreferences? = null

    private val defaults = mapOf(
        "morning_start" to 5 * 60 + 30, "morning_end" to 11 * 60,
        "evening_start" to 15 * 60, "evening_end" to 23 * 60,
    )

    fun init(context: android.content.Context) {
        prefs = context.applicationContext.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
    }

    private fun minutes(key: String): Int = prefs?.getInt(key, defaults.getValue(key)) ?: defaults.getValue(key)

    private fun key(session: String, edge: String) = (if (session == MORNING) "morning_" else "evening_") + edge

    fun start(session: String): LocalTime = minutes(key(session, "start")).let { LocalTime.of(it / 60, it % 60) }

    fun end(session: String): LocalTime = minutes(key(session, "end")).let { LocalTime.of(it / 60, it % 60) }

    fun set(session: String, start: LocalTime, end: LocalTime) {
        prefs?.edit()
            ?.putInt(key(session, "start"), start.hour * 60 + start.minute)
            ?.putInt(key(session, "end"), end.hour * 60 + end.minute)
            ?.apply()
    }

    fun label(session: String): String = "${start(session)}–${end(session)}"

    fun isActive(session: String, time: LocalTime = LocalTime.now()): Boolean =
        !time.isBefore(start(session)) && time.isBefore(end(session))

    /** Milliseconds timestamp of the next moment a window opens or closes. */
    fun nextBoundaryMillis(now: LocalDateTime = LocalDateTime.now()): Long {
        val times = listOf(start(MORNING), end(MORNING), start(EVENING), end(EVENING)).sorted()
        val today = now.toLocalDate()
        val next = times.map { LocalDateTime.of(today, it) }.firstOrNull { it.isAfter(now) }
            // after the last window of the day: refresh at midnight, so the new day starts with an empty list
            ?: LocalDateTime.of(today.plusDays(1), LocalTime.MIDNIGHT)
        return next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
