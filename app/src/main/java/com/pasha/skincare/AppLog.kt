package com.pasha.skincare

import android.app.Application
import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small file log kept on the phone. Its tail goes into the diagnostic report. */
object AppLog {
    private const val MAX_BYTES = 200_000L
    private var file: File? = null
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        file = File(context.applicationContext.filesDir, "app.log")
    }

    @Synchronized
    private fun write(level: String, tag: String, msg: String) {
        val f = file ?: return
        try {
            if (f.exists() && f.length() > MAX_BYTES) {
                val keep = f.readText().takeLast((MAX_BYTES / 2).toInt())
                f.writeText("(older entries trimmed)\n$keep")
            }
            f.appendText("${fmt.format(Date())} $level/$tag: $msg\n")
        } catch (_: Exception) {
            // Logging must never crash the app.
        }
    }

    fun i(tag: String, msg: String) = write("I", tag, msg)

    fun e(tag: String, msg: String, t: Throwable? = null) {
        write("E", tag, if (t == null) msg else "$msg\n${stack(t)}")
    }

    fun stack(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString().take(6000)
    }

    @Synchronized
    fun tail(maxChars: Int = 30_000): String {
        val f = file ?: return "(log not started)"
        return try {
            if (f.exists()) f.readText().takeLast(maxChars) else "(empty)"
        } catch (e: Exception) {
            "(could not read log: ${e.message})"
        }
    }

    /** Records uncaught crashes in the log, then lets Android handle the crash as usual. */
    fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            e("CRASH", "Uncaught exception on thread ${thread.name}", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }
}

class SkinCareApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.installCrashHandler()
        ActiveWindows.init(this)
        Sounds.init(this)
        Reminders.ensureChannel(this)
        Reminders.scheduleNext(this)
        AppLog.i("App", "Started")
    }
}
