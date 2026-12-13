package com.pasha.skincare

import com.pasha.skincare.data.Assignment
import com.pasha.skincare.data.BodyPart
import com.pasha.skincare.data.DailyRecord
import com.pasha.skincare.data.Product
import com.pasha.skincare.data.Treatment

data class DayItem(
    val treatmentId: Long,
    val icon: String,
    val title: String,
    val subtitle: String,
    val done: Boolean,
    val photo: String? = null,
)

enum class DayStatus { COMPLETE, PARTIAL, MISSED, FUTURE, TODAY, NONE }

/** What was scheduled and done on any day, built from time-ranged assignments and daily records. */
object History {
    fun scheduled(assignments: List<Assignment>, session: String, date: String): List<Assignment> =
        assignments
            .filter { it.session == session && it.dayType == com.pasha.skincare.data.dayTypeOf(date) && it.validFrom <= date && (it.validTo == null || it.validTo >= date) }
            .sortedWith(compareBy({ it.position }, { it.id }))

    fun items(
        date: String,
        session: String,
        assignments: List<Assignment>,
        records: List<DailyRecord>,
        treatments: List<Treatment>,
        products: List<Product>,
        parts: List<BodyPart>,
    ): List<DayItem> = scheduled(assignments, session, date).mapNotNull { a ->
        val rec = records.firstOrNull { it.date == date && it.session == session && it.treatmentId == a.treatmentId }
        if (rec != null) {
            // The record keeps what the treatment was on that day.
            DayItem(
                treatmentId = a.treatmentId,
                icon = rec.bodyPartIcon.ifBlank { "•" },
                title = rec.treatmentName?.takeIf { it.isNotBlank() } ?: rec.productName.ifBlank { "Treatment" },
                subtitle = listOfNotNull(rec.bodyPartName.takeIf { it.isNotBlank() }, rec.procedure.takeIf { it.isNotBlank() })
                    .joinToString(" · "),
                done = rec.completed,
                photo = treatments.firstOrNull { it.id == a.treatmentId }
                    ?.let { t -> products.firstOrNull { it.id == t.productId }?.photoPath },
            )
        } else {
            val t = treatments.firstOrNull { it.id == a.treatmentId } ?: return@mapNotNull null
            val product = products.firstOrNull { it.id == t.productId }
            val part = parts.firstOrNull { it.id == t.bodyPartId }
            DayItem(
                treatmentId = t.id,
                icon = part?.icon ?: "•",
                title = t.name?.takeIf { it.isNotBlank() } ?: (product?.name ?: "Treatment"),
                subtitle = listOfNotNull(part?.name, t.procedure.takeIf { it.isNotBlank() }).joinToString(" · "),
                done = false,
                photo = product?.photoPath,
            )
        }
    }

    fun status(date: String, today: String, assignments: List<Assignment>, records: List<DailyRecord>): DayStatus {
        if (date > today) return DayStatus.FUTURE
        val keys = listOf(MORNING, EVENING).flatMap { s ->
            scheduled(assignments, s, date).map { s to it.treatmentId }
        }
        if (keys.isEmpty()) return DayStatus.NONE
        val done = keys.count { (s, tid) ->
            records.any { it.date == date && it.session == s && it.treatmentId == tid && it.completed }
        }
        return when {
            done == keys.size -> DayStatus.COMPLETE
            done > 0 -> DayStatus.PARTIAL
            date == today -> DayStatus.TODAY
            else -> DayStatus.MISSED
        }
    }
}
