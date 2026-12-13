package com.pasha.skincare

import android.content.Context
import androidx.room.withTransaction
import com.pasha.skincare.data.AppDb
import com.pasha.skincare.data.Assignment
import com.pasha.skincare.data.BodyPart
import com.pasha.skincare.data.ChangeLog
import com.pasha.skincare.data.Course
import com.pasha.skincare.data.DailyRecord
import com.pasha.skincare.data.Note
import com.pasha.skincare.data.Product
import com.pasha.skincare.data.Treatment
import com.pasha.skincare.widget.WidgetUpdater
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime

/** Full backup of everything (libraries, courses, routines, daily records, notes, change log, settings) as one JSON file. */
object Backup {
    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else getString(k)
    private fun JSONObject.lng(k: String): Long? = if (isNull(k)) null else getLong(k)

    suspend fun toJson(context: Context): String {
        val ctx = context.applicationContext
        val dao = AppDb.get(ctx).dao()
        val o = JSONObject()
        o.put("app", "skincare")
        o.put("format", 1)
        o.put("created", LocalDateTime.now().toString())
        o.put("appVersion", Updater.installedVersion(ctx))

        val prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        o.put(
            "settings",
            JSONObject().apply {
                for (k in listOf("morning_start", "morning_end", "evening_start", "evening_end", "notify_lead")) {
                    if (prefs.contains(k)) put(k, prefs.getInt(k, 0))
                }
                for (k in listOf("notify_start", "notify_end", "show_photos")) {
                    if (prefs.contains(k)) put(k, prefs.getBoolean(k, true))
                }
            },
        )
        o.put("bodyParts", JSONArray().also { a -> dao.allBodyPartsOnce().forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("sortOrder", it.sortOrder).put("archived", it.archived)) } })
        o.put("products", JSONArray().also { a -> dao.allProductsOnce().forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("photoPath", it.photoPath ?: JSONObject.NULL).put("description", it.description ?: JSONObject.NULL).put("archived", it.archived)) } })
        o.put(
            "photos",
            JSONObject().also { ph ->
                dao.allProductsOnce().mapNotNull { it.photoPath }.distinct().forEach { name ->
                    val f = Photos.file(ctx, name)
                    if (f.exists()) ph.put(name, android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP))
                }
            },
        )
        o.put("treatments", JSONArray().also { a -> dao.allTreatmentsOnce().forEach { a.put(JSONObject().put("id", it.id).put("bodyPartId", it.bodyPartId).put("productId", it.productId).put("procedure", it.procedure).put("name", it.name ?: JSONObject.NULL).put("archived", it.archived)) } })
        o.put("courses", JSONArray().also { a -> dao.allCoursesOnce().forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("startDate", it.startDate).put("durationDays", it.durationDays).put("pauseExtends", it.pauseExtends).put("status", it.status)) } })
        o.put("assignments", JSONArray().also { a -> dao.allAssignmentsOnce().forEach { a.put(JSONObject().put("id", it.id).put("courseId", it.courseId).put("session", it.session).put("treatmentId", it.treatmentId).put("position", it.position).put("validFrom", it.validFrom).put("validTo", it.validTo ?: JSONObject.NULL).put("dayType", it.dayType)) } })
        o.put("records", JSONArray().also { a -> dao.allRecordsOnce().forEach { a.put(JSONObject().put("id", it.id).put("courseId", it.courseId).put("date", it.date).put("session", it.session).put("treatmentId", it.treatmentId).put("completed", it.completed).put("completedAt", it.completedAt ?: JSONObject.NULL).put("bodyPartName", it.bodyPartName).put("bodyPartIcon", it.bodyPartIcon).put("productName", it.productName).put("procedure", it.procedure).put("treatmentName", it.treatmentName ?: JSONObject.NULL)) } })
        o.put("notes", JSONArray().also { a -> dao.allNotesOnce().forEach { a.put(JSONObject().put("id", it.id).put("courseId", it.courseId).put("date", it.date).put("session", it.session).put("treatmentId", it.treatmentId).put("positive", it.positive).put("negative", it.negative).put("side", it.side).put("general", it.general).put("other", it.other).put("updatedAt", it.updatedAt)) } })
        o.put("appointments", JSONArray().also { a -> dao.allAppointmentsOnce().forEach { a.put(JSONObject().put("id", it.id).put("date", it.date).put("time", it.time ?: JSONObject.NULL).put("title", it.title).put("doctor", it.doctor).put("notes", it.notes)) } })
        o.put("pauses", JSONArray().also { a -> dao.allPausesOnce().forEach { a.put(JSONObject().put("id", it.id).put("courseId", it.courseId).put("fromDate", it.fromDate).put("toDate", it.toDate ?: JSONObject.NULL)) } })
        o.put("changeLog", JSONArray().also { a -> dao.allLogsOnce().forEach { a.put(JSONObject().put("id", it.id).put("at", it.at).put("text", it.text)) } })
        return o.toString(1)
    }

    /** Returns a short summary like "9 treatments, 120 daily records, 4 notes". Throws if the file is not a backup. */
    suspend fun restore(context: Context, json: String): String {
        val ctx = context.applicationContext
        val o = JSONObject(json)
        require(o.optString("app") == "skincare") { "This is not a Skin Care Tracker backup file." }

        // Read everything first, so a bad file changes nothing.
        fun <T> list(key: String, make: (JSONObject) -> T): List<T> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).map { make(a.getJSONObject(it)) }
        }
        val bodyParts = list("bodyParts") { BodyPart(it.getLong("id"), it.getString("name"), it.getString("icon"), it.getInt("sortOrder"), it.getBoolean("archived")) }
        val products = list("products") { Product(it.getLong("id"), it.getString("name"), it.str("photoPath"), it.str("description"), it.getBoolean("archived")) }
        val treatments = list("treatments") { Treatment(it.getLong("id"), it.getLong("bodyPartId"), it.getLong("productId"), it.getString("procedure"), it.str("name"), it.getBoolean("archived")) }
        val courses = list("courses") { Course(it.getLong("id"), it.getString("name"), it.getString("startDate"), it.getInt("durationDays"), it.getBoolean("pauseExtends"), it.getString("status")) }
        val assignments = list("assignments") { Assignment(it.getLong("id"), it.getLong("courseId"), it.getString("session"), it.getLong("treatmentId"), it.getInt("position"), it.getString("validFrom"), it.str("validTo"), if (it.has("dayType")) it.getString("dayType") else com.pasha.skincare.data.WEEKDAY) }
            .let { restored ->
                // A backup from before weekday/weekend routines: every routine applies to both.
                val old = (o.optJSONArray("assignments")?.optJSONObject(0)?.has("dayType") ?: true).not()
                if (old) restored + restored.map { a -> a.copy(id = 0, dayType = com.pasha.skincare.data.WEEKEND) } else restored
            }
        val records = list("records") { DailyRecord(it.getLong("id"), it.getLong("courseId"), it.getString("date"), it.getString("session"), it.getLong("treatmentId"), it.getBoolean("completed"), it.lng("completedAt"), it.getString("bodyPartName"), it.getString("bodyPartIcon"), it.getString("productName"), it.getString("procedure"), it.str("treatmentName")) }
        val notes = list("notes") { Note(it.getLong("id"), it.getLong("courseId"), it.getString("date"), it.getString("session"), it.getLong("treatmentId"), it.getString("positive"), it.getString("negative"), it.getString("side"), it.getString("general"), it.getString("other"), it.getLong("updatedAt")) }
        val appts = list("appointments") { com.pasha.skincare.data.Appointment(it.getLong("id"), it.getString("date"), it.str("time"), it.getString("title"), it.getString("doctor"), it.getString("notes")) }
        val pauses = list("pauses") { com.pasha.skincare.data.CoursePause(it.getLong("id"), it.getLong("courseId"), it.getString("fromDate"), it.str("toDate")) }
        val logs = list("changeLog") { ChangeLog(it.getLong("id"), it.getLong("at"), it.getString("text")) }

        // Keep a copy of what is on the phone now, in case the person changes their mind.
        try {
            val dir = File(ctx.filesDir, "backups").apply { mkdirs() }
            File(dir, "before-restore-${Files.stamp()}.json").writeText(toJson(ctx))
            dir.listFiles()?.sortedBy { it.name }?.dropLast(3)?.forEach { it.delete() }
        } catch (e: Exception) {
            AppLog.e("Backup", "Could not keep a safety copy before restore", e)
        }

        val photos = o.optJSONObject("photos")
        val db = AppDb.get(ctx)
        db.clearAllTables()
        val dao = db.dao()
        db.withTransaction {
            dao.restoreBodyParts(bodyParts)
            dao.restoreProducts(products)
            dao.restoreTreatments(treatments)
            dao.restoreCourses(courses)
            dao.restoreAssignments(assignments)
            dao.restoreRecords(records)
            dao.restoreNotes(notes)
            dao.restoreAppointments(appts)
            dao.restorePauses(pauses)
            dao.restoreLogs(logs)
        }

        if (photos != null) {
            photos.keys().forEach { name ->
                try {
                    Photos.file(ctx, name).writeBytes(android.util.Base64.decode(photos.getString(name), android.util.Base64.DEFAULT))
                } catch (e: Exception) {
                    AppLog.e("Backup", "Could not restore photo $name", e)
                }
            }
        }
        o.optJSONObject("settings")?.let { s ->
            val e = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            for (k in listOf("morning_start", "morning_end", "evening_start", "evening_end", "notify_lead")) if (s.has(k)) e.putInt(k, s.getInt(k))
            for (k in listOf("notify_start", "notify_end", "show_photos")) if (s.has(k)) e.putBoolean(k, s.getBoolean(k))
            e.apply()
        }
        WidgetUpdater.updateAll(ctx)
        Reminders.scheduleNext(ctx)
        AppLog.i("Backup", "Restored: ${treatments.size} treatments, ${records.size} records, ${notes.size} notes")
        return "${treatments.size} treatments, ${records.size} daily records, ${notes.size} notes"
    }
}
