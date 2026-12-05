package com.pasha.skincare

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pasha.skincare.data.AppDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

const val ACTION_REMIND = "com.pasha.skincare.REMIND"

/** Notifications: when a session opens, and shortly before it closes if treatments are still open. */
object Reminders {
    private const val CHANNEL = "routine"
    private const val PREFS = "settings"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun notifyOnStart(ctx: Context) = prefs(ctx).getBoolean("notify_start", true)
    fun notifyBeforeEnd(ctx: Context) = prefs(ctx).getBoolean("notify_end", true)
    fun leadMinutes(ctx: Context) = prefs(ctx).getInt("notify_lead", 60)

    fun notifyAppointments(ctx: Context) = prefs(ctx).getBoolean("notify_appt", true)
    fun setNotifyAppointments(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("notify_appt", on).apply(); scheduleNext(ctx) }

    fun setNotifyOnStart(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("notify_start", on).apply(); scheduleNext(ctx) }
    fun setNotifyBeforeEnd(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("notify_end", on).apply(); scheduleNext(ctx) }
    fun setLeadMinutes(ctx: Context, m: Int) { prefs(ctx).edit().putInt("notify_lead", m).apply(); scheduleNext(ctx) }

    fun permissionGranted(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Routine reminders", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    private data class Event(val at: LocalDateTime, val session: String, val kind: String, val apptId: Long = 0)

    /** Sets one alarm for the next reminder that is turned on. Called again after each reminder and after any change. */
    fun scheduleNext(context: Context) {
        val ctx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                schedule(ctx)
            } catch (e: Exception) {
                AppLog.e("Reminder", "Could not schedule reminder", e)
            }
        }
    }

    private suspend fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = LocalDateTime.now()
        val events = mutableListOf<Event>()
        if (notifyAppointments(ctx)) {
            AppDb.get(ctx).dao().allAppointmentsOnce().forEach { a ->
                val date = runCatching { LocalDate.parse(a.date) }.getOrNull() ?: return@forEach
                val at = a.time?.let { t -> runCatching { LocalDateTime.of(date, java.time.LocalTime.parse(t)).minusHours(1) }.getOrNull() }
                    ?: LocalDateTime.of(date, java.time.LocalTime.of(8, 0))
                events += Event(at, MORNING, "APPT", a.id)
            }
        }
        for (day in 0..1) {
            val date = now.toLocalDate().plusDays(day.toLong())
            for (session in listOf(MORNING, EVENING)) {
                if (notifyOnStart(ctx)) events += Event(LocalDateTime.of(date, ActiveWindows.start(session)), session, "START")
                if (notifyBeforeEnd(ctx)) {
                    events += Event(LocalDateTime.of(date, ActiveWindows.end(session)).minusMinutes(leadMinutes(ctx).toLong()), session, "END")
                }
            }
        }
        val next = events.filter { it.at.isAfter(now) }.minByOrNull { it.at }
        val pi = pending(ctx, next?.session ?: MORNING, next?.kind ?: "START", next?.apptId ?: 0)
        if (next == null) {
            am.cancel(pi)
            return
        }
        val millis = next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        AppLog.i("Reminder", "Next reminder: ${next.kind} ${next.session} at ${next.at}")
    }

    private fun pending(ctx: Context, session: String, kind: String, apptId: Long = 0): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 9002,
            Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_REMIND)
                .putExtra("session", session).putExtra("kind", kind).putExtra("apptId", apptId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun show(ctx: Context, id: Int, title: String, text: String) {
        if (!permissionGranted(ctx)) {
            AppLog.i("Reminder", "Notification skipped: permission not granted")
            return
        }
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    fun showTest(ctx: Context) = show(ctx, 7001, "Skin Care Tracker", "Notifications are working.")

    suspend fun fire(ctx: Context, session: String, kind: String, apptId: Long = 0) {
        val dao = AppDb.get(ctx).dao()
        if (kind == "APPT") {
            val a = dao.appointmentById(apptId) ?: return
            val whenText = a.time?.let { com.pasha.skincare.ui.prettyTime(it) } ?: "today"
            show(ctx, 7200 + (apptId % 700).toInt(), "Doctor appointment", a.title + (if (a.doctor.isNotBlank()) " with ${a.doctor}" else "") + " · $whenText")
            return
        }
        val ui = RoutineRepo.snapshot(dao, session, LocalDate.now().toString())
        val name = if (session == MORNING) "Morning" else "Evening"
        val left = ui.items.count { !it.done }
        if (ui.items.isNotEmpty()) {
            if (kind == "START") {
                show(ctx, if (session == MORNING) 7101 else 7102, "$name routine is open", "${ui.items.size} treatments today.")
            } else if (left > 0) {
                show(ctx, if (session == MORNING) 7111 else 7112, "$name routine closes soon", "$left of ${ui.items.size} treatments still to do.")
            }
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action == ACTION_REMIND) {
                    Reminders.fire(app, intent.getStringExtra("session") ?: MORNING, intent.getStringExtra("kind") ?: "START", intent.getLongExtra("apptId", 0))
                }
                Reminders.scheduleNext(app)
            } catch (e: Exception) {
                AppLog.e("Reminder", "Reminder failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
