package com.pasha.skincare

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.pasha.skincare.data.AppDb
import com.pasha.skincare.widget.EveningWidgetProvider
import com.pasha.skincare.widget.MorningWidgetProvider
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Builds a plain-text report about the app's inside: version, phone, data counts, widgets, history, errors. */
object DiagnosticReport {
    suspend fun build(context: Context): String {
        val ctx = context.applicationContext
        val dao = AppDb.get(ctx).dao()
        val sb = StringBuilder()
        fun line(s: String = "") { sb.append(s).append('\n') }

        val pkg = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        line("SKIN CARE TRACKER DIAGNOSTIC REPORT")
        line("Created: ${LocalDateTime.now()}  (${ZoneId.systemDefault()}, ${TimeZone.getDefault().id})")
        line("App version: ${pkg.versionName} (build ${PackageInfoCompat.getLongVersionCode(pkg)})")
        line("Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        line()

        line("== DATA COUNTS ==")
        line("Body parts: ${dao.bodyPartCount()}  Products: ${dao.productCount()}  Treatments: ${dao.treatmentCount()}")
        line("Routine assignments (all time): ${dao.assignmentCount()}  Daily records: ${dao.recordCount()}")
        val course = dao.activeCourseOnce()
        line("Active course: " + (course?.let { "${it.name}, start ${it.startDate}, ${it.durationDays} days" } ?: "none"))
        dao.allCoursesOnce().forEach { line("  course #${it.id}: ${it.name}, start ${it.startDate}, ${it.durationDays} days, ${it.status}") }
        line("Notes: ${dao.allNotesOnce().size}")
        line("Active windows: Morning ${ActiveWindows.label(MORNING)}, Evening ${ActiveWindows.label(EVENING)}")
        line("Reminders: on open=${Reminders.notifyOnStart(ctx)}, before close=${Reminders.notifyBeforeEnd(ctx)}, lead ${Reminders.leadMinutes(ctx)} min, permission granted=${Reminders.permissionGranted(ctx)}")
        line()

        line("== TODAY'S ROUTINES (${LocalDate.now()}) ==")
        if (course != null) {
            for (session in listOf(MORNING, EVENING)) {
                val ui = RoutineRepo.snapshot(dao, session, LocalDate.now().toString())
                line("$session: ${ui.items.count { it.done }} of ${ui.items.size} done")
                ui.items.forEach { line("  - [${if (it.done) "x" else " "}] ${it.title} | ${it.subtitle} (treatment #${it.treatmentId})") }
            }
        }
        line()

        line("== ALL ROUTINE ASSIGNMENTS ==")
        dao.allAssignmentsOnce().forEach {
            line("#${it.id} ${it.session} treatment ${it.treatmentId} pos ${it.position} from ${it.validFrom} to ${it.validTo ?: "open"}")
        }
        line()

        line("== WIDGETS ==")
        val mgr = AppWidgetManager.getInstance(ctx)
        val morningIds = mgr.getAppWidgetIds(ComponentName(ctx, MorningWidgetProvider::class.java))
        val eveningIds = mgr.getAppWidgetIds(ComponentName(ctx, EveningWidgetProvider::class.java))
        line("Morning widgets placed: ${morningIds.size}  Evening widgets placed: ${eveningIds.size}")
        (morningIds + eveningIds).forEach {
            val o = mgr.getAppWidgetOptions(it)
            line("  widget $it size dp: min ${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)}x${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)}, max ${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)}x${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)}")
        }
        line()

        line("== LAST 30 DAILY RECORDS ==")
        dao.recentRecords(30).forEach {
            line("${it.date} ${it.session} treatment ${it.treatmentId} ${if (it.completed) "DONE" else "undone"} ${it.productName} | ${it.bodyPartName}")
        }
        line()

        line("== CHANGE LOG (last 100) ==")
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        dao.recentLogs(100).forEach { line("${df.format(Date(it.at))}  ${it.text}") }
        line()

        line("== APP LOG (errors and crashes appear here as E/ lines) ==")
        line(AppLog.tail())
        return sb.toString()
    }

    private fun fileName(): String =
        "skincare-report-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt"

    /** Writes the report to the app's cache and opens the Android share sheet. */
    fun share(context: Context, text: String) {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, fileName())
        file.writeText(text)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Skin Care Tracker report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Send report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Saves the report into the phone's Downloads folder (Android 10 and newer). Returns the file name, or null. */
    fun saveToDownloads(context: Context, text: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val name = fileName()
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } ?: return null
        return name
    }
}
