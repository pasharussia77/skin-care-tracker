package com.pasha.skincare

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.pasha.skincare.data.AppDb
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

/** A readable PDF of the whole treatment history: courses, daily records, notes and treatment changes. */
object PdfExport {
    private class Writer {
        val doc = PdfDocument()
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 0f
        private var pageNo = 0
        val w = 595
        val h = 842
        val margin = 40f
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; color = 0xFF222222.toInt() }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f; color = 0xFF555555.toInt() }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = 0xFF222222.toInt(); typeface = Typeface.DEFAULT_BOLD }
        val h1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 22f; color = 0xFFC2487A.toInt(); typeface = Typeface.DEFAULT_BOLD }
        val h2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 15f; color = 0xFFC2487A.toInt(); typeface = Typeface.DEFAULT_BOLD }
        private val rule = Paint().apply { color = 0xFFDDDDDD.toInt(); strokeWidth = 0.8f }

        private fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo += 1
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
            canvas = page!!.canvas
            y = margin + 10f
            val c = canvas!!
            c.drawText("Skin treatment report", margin, h - 20f, small)
            c.drawText("Page $pageNo", w - margin - 40f, h - 20f, small)
        }

        private fun ensure(height: Float) {
            if (page == null || y + height > h - 40f) newPage()
        }

        fun space(px: Float) { y += px }

        fun line(text: String, paint: Paint = body, indent: Float = 0f) {
            val lh = paint.textSize * 1.35f
            val maxW = w - 2 * margin - indent
            for (para in text.split('\n')) {
                var rest = para
                if (rest.isEmpty()) { ensure(lh); y += lh; continue }
                while (rest.isNotEmpty()) {
                    val n = paint.breakText(rest, true, maxW, null).coerceAtLeast(1)
                    var cut = n
                    if (n < rest.length) {
                        val sp = rest.lastIndexOf(' ', n)
                        if (sp > 0) cut = sp
                    }
                    val ln = rest.substring(0, cut).trimEnd()
                    ensure(lh)
                    canvas!!.drawText(ln, margin + indent, y + paint.textSize, paint)
                    y += lh
                    rest = rest.substring(cut).trimStart()
                }
            }
        }

        fun rule() {
            ensure(8f)
            canvas!!.drawLine(margin, y + 2f, w - margin, y + 2f, rule)
            y += 8f
        }

        fun finish(): ByteArray {
            if (page == null) newPage()
            page?.let { doc.finishPage(it) }
            val out = ByteArrayOutputStream()
            doc.writeTo(out)
            doc.close()
            return out.toByteArray()
        }
    }

    suspend fun build(context: Context): ByteArray {
        val dao = AppDb.get(context.applicationContext).dao()
        val courses = dao.allCoursesOnce().sortedByDescending { it.id }
        val assignments = dao.allAssignmentsOnce()
        val records = dao.allRecordsOnce()
        val notes = dao.allNotesOnce()
        val treatments = dao.allTreatmentsOnce()
        val products = dao.allProductsOnce()
        val parts = dao.allBodyPartsOnce()
        val logs = dao.allLogsOnce()
        val today = LocalDate.now()
        val w = Writer()

        w.line("Skin treatment report", w.h1)
        w.line("Created ${SimpleDateFormat("MMMM d, yyyy, h:mm a", Locale.US).format(Date())}", w.small)
        w.space(10f)

        fun cats(n: com.pasha.skincare.data.Note) = listOf(
            "Positive effects" to n.positive, "Negative effects" to n.negative, "Side effects" to n.side,
            "General observations" to n.general, "Other" to n.other,
        ).filter { it.second.isNotBlank() }

        for (course in courses) {
            val start = LocalDate.parse(course.startDate)
            val end = start.plusDays(course.durationDays.toLong() - 1)
            w.rule()
            w.line("Course: ${course.name}", w.h2)
            w.line(
                "Start ${course.startDate}   Duration ${course.durationDays} days   Expected end $end   " +
                    if (course.status == "COMPLETED") "Completed" else "Active",
                w.body,
            )
            w.space(4f)
            val last = if (today.isBefore(end)) today else end
            var date = start
            var dayNo = 1
            while (!date.isAfter(last)) {
                val ds = date.toString()
                val scheduledAny = listOf(MORNING, EVENING).any { History.scheduled(assignments.filter { it.courseId == course.id }, it, ds).isNotEmpty() }
                val dayNotes = notes.filter { it.courseId == course.id && it.date == ds }
                if (scheduledAny || dayNotes.isNotEmpty()) {
                    w.line("Day $dayNo   ${date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)} $ds", w.bold)
                    for (session in listOf(MORNING, EVENING)) {
                        val items = History.items(ds, session, assignments.filter { it.courseId == course.id }, records, treatments, products, parts)
                        if (items.isEmpty()) continue
                        val name = if (session == MORNING) "Morning" else "Evening"
                        w.line("$name: ${items.count { it.done }} of ${items.size} done", w.body, 8f)
                        items.forEach {
                            val mark = if (it.done) "[x]" else "[ ]"
                            w.line("$mark ${it.title}" + if (it.subtitle.isNotBlank()) "  -  ${it.subtitle}" else "", w.small, 20f)
                        }
                    }
                    dayNotes.forEach { n ->
                        val items = History.items(ds, n.session, assignments, records, treatments, products, parts)
                        val label = items.firstOrNull { it.treatmentId == n.treatmentId }?.title ?: "Treatment"
                        w.line("Note (${if (n.session == MORNING) "morning" else "evening"}, $label):", w.body, 8f)
                        cats(n).forEach { (cat, text) -> w.line("$cat: $text", w.small, 20f) }
                    }
                    w.space(5f)
                }
                date = date.plusDays(1)
                dayNo += 1
            }
        }

        val appts = dao.allAppointmentsOnce().sortedWith(compareBy({ it.date }, { it.time ?: "" }))
        if (appts.isNotEmpty()) {
            w.rule()
            w.line("Doctor appointments", w.h2)
            appts.forEach { a ->
                w.line(
                    a.date + (a.time?.let { "  " + com.pasha.skincare.ui.prettyTime(it) } ?: "") + "   " + a.title +
                        (if (a.doctor.isNotBlank()) "  -  ${a.doctor}" else ""),
                    w.body,
                )
                if (a.notes.isNotBlank()) w.line(a.notes, w.small, 20f)
            }
        }

        w.rule()
        w.line("Treatment changes", w.h2)
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        if (logs.isEmpty()) w.line("No changes recorded.", w.small)
        logs.forEach { w.line("${df.format(Date(it.at))}   ${it.text}", w.small) }
        return w.finish()
    }
}
