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
    ): RoutineUi {
        val items = assignments.mapNotNull { a ->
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
            )
        }
        val day = (ChronoUnit.DAYS.between(LocalDate.parse(course.startDate), LocalDate.parse(date)) + 1).toInt()
        return RoutineUi(session, course.name, day, course.durationDays, items)
    }

    suspend fun snapshot(dao: AppDao, session: String, date: String): RoutineUi {
        val course = dao.activeCourseOnce() ?: return RoutineUi(session, null, null, null, emptyList())
        return buildUi(
            session, course, date,
            dao.assignmentsOnOnce(course.id, session, date),
            dao.allTreatmentsOnce(), dao.allProductsOnce(), dao.allBodyPartsOnce(),
            dao.recordsOnce(date, session),
        )
    }

    /** Checks or unchecks one treatment for the given day, keeping a copy of what it was that day. */
    suspend fun toggle(dao: AppDao, session: String, treatmentId: Long, date: String) {
        val course = dao.activeCourseOnce() ?: return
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

/** When each routine may be edited freely. Outside these hours the widget is locked. */
object ActiveWindows {
    private val morning = LocalTime.of(5, 30) to LocalTime.of(11, 0)
    private val evening = LocalTime.of(15, 0) to LocalTime.of(23, 0)

    fun label(session: String): String {
        val (s, e) = if (session == MORNING) morning else evening
        return "$s–$e"
    }

    fun isActive(session: String, time: LocalTime = LocalTime.now()): Boolean {
        val (s, e) = if (session == MORNING) morning else evening
        return !time.isBefore(s) && time.isBefore(e)
    }

    /** Milliseconds timestamp of the next moment a window opens or closes. */
    fun nextBoundaryMillis(now: LocalDateTime = LocalDateTime.now()): Long {
        val times = listOf(morning.first, morning.second, evening.first, evening.second)
        val today = now.toLocalDate()
        val next = times.map { LocalDateTime.of(today, it) }.firstOrNull { it.isAfter(now) }
            ?: LocalDateTime.of(today.plusDays(1), morning.first)
        return next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
