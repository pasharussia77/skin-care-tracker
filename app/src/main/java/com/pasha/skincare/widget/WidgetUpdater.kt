package com.pasha.skincare.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.pasha.skincare.ActiveWindows
import com.pasha.skincare.AppLog
import com.pasha.skincare.EVENING
import com.pasha.skincare.MORNING
import com.pasha.skincare.DisplayPrefs
import com.pasha.skincare.Photos
import com.pasha.skincare.R
import com.pasha.skincare.RoutineRepo
import com.pasha.skincare.RoutineUi
import com.pasha.skincare.data.AppDb
import com.pasha.skincare.ui.BodyIcons
import com.pasha.skincare.ui.SkyRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.min

const val ACTION_TOGGLE = "com.pasha.skincare.widget.TOGGLE"
const val ACTION_UNLOCK = "com.pasha.skincare.widget.UNLOCK"
const val ACTION_REFRESH = "com.pasha.skincare.widget.REFRESH"

object WidgetUpdater {
    private const val MAX_ROWS = 8
    @Volatile var celebrating: String? = null
    private const val PREFS = "widgets"

    fun updateAll(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateAllNow(app)
            } catch (e: Exception) {
                AppLog.e("Widget", "updateAll failed", e)
            }
        }
    }

    suspend fun updateAllNow(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val dao = AppDb.get(ctx).dao()
        val today = LocalDate.now().toString()
        val targets = listOf(
            MorningWidgetProvider::class.java to MORNING,
            EveningWidgetProvider::class.java to EVENING,
        )
        for ((cls, session) in targets) {
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
            if (ids.isEmpty()) continue
            val ui = RoutineRepo.snapshot(dao, session, today)
            val noted = dao.allNotesOnce()
                .filter { it.date == today && it.session == session && !it.isEmpty() }
                .map { it.treatmentId }.toSet()
            for (id in ids) {
                try {
                    render(ctx, mgr, id, session, ui, noted, today)
                } catch (e: Exception) {
                    AppLog.e("Widget", "render failed for widget $id ($session)", e)
                }
            }
            AppLog.i("Widget", "Updated ${ids.size} $session widget(s): ${ui.items.count { it.done }}/${ui.items.size} done")
        }
        scheduleNextBoundary(ctx)
    }

    /**
     * A short flip-book of the celebration: only the background picture is swapped, about nine times a second.
     * The widget system decides how smoothly this shows, so it can look a little choppy.
     */
    suspend fun playCelebration(ctx: Context, session: String) {
        if (!DisplayPrefs.flag(ctx, DisplayPrefs.WIDGET_ANIM)) return
        val mgr = AppWidgetManager.getInstance(ctx)
        val cls = if (session == MORNING) MorningWidgetProvider::class.java else EveningWidgetProvider::class.java
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
        if (ids.isEmpty()) return
        val morning = session == MORNING
        val density = ctx.resources.displayMetrics.density
        val today = LocalDate.now().toString()
        val build = 20 // frames while the fireworks open
        val hold = 4 // a short moment at full brightness
        val fadeFrames = 14 // then everything dims out like drifting smoke
        val frames = build + hold + fadeFrames
        // Same picture size as the resting widget, so the last frame is exactly the resting look.
        val sizes = HashMap<Int, Pair<Int, Int>>()
        val skies = HashMap<Int, Bitmap>()
        for (id in ids) {
            val opts = mgr.getAppWidgetOptions(id)
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 300
            val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 500
            var w0 = (wDp * density).toInt()
            var h0 = (hDp * density).toInt()
            val scale0 = min(1f, 900f / max(w0, h0))
            w0 = max(120, (w0 * scale0).toInt())
            h0 = max(120, (h0 * scale0).toInt())
            sizes[id] = w0 to h0
            val sky = Bitmap.createBitmap(w0, h0, Bitmap.Config.ARGB_8888)
            SkyRenderer.draw(Canvas(sky), w0.toFloat(), h0.toFloat(), 1, 1, morning) // finished sky (all done)
            skies[id] = sky
        }
        for (f in 1..frames) {
            val t0 = android.os.SystemClock.uptimeMillis()
            val p = min(1f, f / build.toFloat())
            val fd = if (f <= build + hold) 0f else (f - build - hold) / fadeFrames.toFloat()
            val fade = fd * fd * (3f - 2f * fd)
            for (id in ids) {
                try {
                    val (w, h) = sizes.getValue(id)
                    val bmp = skies.getValue(id).copy(Bitmap.Config.ARGB_8888, true)
                    val c = Canvas(bmp)
                    Sparkles.draw(c, w.toFloat(), h.toFloat(), density, today, morning, p, fade)
                    val rv = RemoteViews(ctx.packageName, R.layout.widget_routine)
                    rv.setImageViewBitmap(R.id.bg, bmp)
                    mgr.partiallyUpdateAppWidget(id, rv)
                } catch (e: Exception) {
                    AppLog.e("Widget", "animation frame failed", e)
                }
            }
            kotlinx.coroutines.delay(max(10L, 110L - (android.os.SystemClock.uptimeMillis() - t0)))
        }
    }

    fun isUnlocked(ctx: Context, session: String): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("unlock_$session", null) ==
            LocalDate.now().toString()

    fun unlockForToday(ctx: Context, session: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("unlock_$session", LocalDate.now().toString()).apply()
    }

    fun isLocked(ctx: Context, session: String): Boolean =
        !ActiveWindows.isActive(session, LocalTime.now()) && !isUnlocked(ctx, session)

    private fun actionIntent(ctx: Context, action: String, session: String, index: Int): PendingIntent {
        val intent = Intent(ctx, WidgetActionReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("skincare://widget/$session/$action/$index")
            putExtra("session", session)
            putExtra("index", index)
        }
        return PendingIntent.getBroadcast(
            ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun noteIntent(ctx: Context, session: String, treatmentId: Long, date: String): PendingIntent {
        val intent = Intent(ctx, com.pasha.skincare.NoteActivity::class.java).apply {
            data = Uri.parse("skincare://note/$session/$treatmentId/$date")
            putExtra("session", session)
            putExtra("treatmentId", treatmentId)
            putExtra("date", date)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun render(ctx: Context, mgr: AppWidgetManager, id: Int, session: String, ui: RoutineUi, noted: Set<Long>, today: String) {
        val morning = session == MORNING
        val items = ui.items
        val n = items.size
        val k = items.count { it.done }
        val dark = SkyRenderer.inkIsDark(k, n, morning)
        val ink = SkyRenderer.inkColor(k, n, morning)

        // Sky picture sized to this widget, kept small enough for the widget system.
        val opts = mgr.getAppWidgetOptions(id)
        val density = ctx.resources.displayMetrics.density
        val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 300
        val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 500
        var w = (wDp * density).toInt()
        var h = (hDp * density).toInt()
        val scale = min(1f, 900f / max(w, h))
        w = max(120, (w * scale).toInt())
        h = max(120, (h * scale).toInt())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        SkyRenderer.draw(Canvas(bitmap), w.toFloat(), h.toFloat(), k, n, morning)
        val allDone = n > 0 && k == n && !ui.paused
        // while the celebration plays, the static fireworks stay out so nothing twitches at the start
        if (allDone && celebrating != session) Sparkles.draw(Canvas(bitmap), w.toFloat(), h.toFloat(), density, today, morning)

        val showPhotos = DisplayPrefs.showPhotos(ctx)
        val rv = RemoteViews(ctx.packageName, R.layout.widget_routine)
        rv.setImageViewBitmap(R.id.bg, bitmap)

        rv.setTextViewText(R.id.title, if (morning) "MORNING" else "EVENING")
        rv.setTextColor(R.id.title, ink)
        val day = ui.courseDay
        val len = ui.courseLength
        val sub: CharSequence = when {
            allDone -> "All done ✓"
            day == null -> ""
            ui.paused -> "Paused"
            len != null && day > len -> "Course ended"
            else -> android.text.SpannableString("Day $day of $len").apply {
                // "of N" is smaller so the day number itself is the big thing
                val cut = "Day $day".length
                setSpan(android.text.style.RelativeSizeSpan(0.42f), cut, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        rv.setTextViewText(R.id.sub, if (DisplayPrefs.flag(ctx, DisplayPrefs.WIDGET_DAY) || ui.paused || allDone) sub else "")
        rv.setTextColor(R.id.sub, ink)
        // once everything is done the big line says "All done", and the day moves to the right, above the first row
        val dayRight = if (allDone && day != null && len != null && day <= len && DisplayPrefs.flag(ctx, DisplayPrefs.WIDGET_DAY)) "Day $day of $len" else ""
        rv.setTextViewText(R.id.day_right, dayRight)
        rv.setTextColor(R.id.day_right, ink)
        rv.setTextViewText(R.id.progress, if (DisplayPrefs.flag(ctx, DisplayPrefs.WIDGET_COUNT)) "$k / $n" else "")
        rv.setTextColor(R.id.progress, ink)

        val inWindow = ActiveWindows.isActive(session, LocalTime.now())
        val locked = !inWindow && !isUnlocked(ctx, session)
        rv.setTextViewText(
            R.id.lock,
            when {
                locked -> "🔒 Locked · tap to unlock"
                !inWindow -> "🔓 Unlocked for today"
                else -> ""
            },
        )
        rv.setTextColor(R.id.lock, ink)
        rv.setOnClickPendingIntent(R.id.lock, actionIntent(ctx, ACTION_UNLOCK, session, -1))

        rv.removeAllViews(R.id.rows)
        val rowBg = when {
            !dark -> R.drawable.row_bg_light
            morning -> R.drawable.row_bg_dark_m
            else -> R.drawable.row_bg_dark_n
        }
        val iconBg = when {
            !dark -> R.drawable.ic_bg_light
            morning -> R.drawable.ic_bg_dark_m
            else -> R.drawable.ic_bg_dark_n
        }
        val checkOff = when {
            !dark -> R.drawable.check_off_light
            morning -> R.drawable.check_off_dark_m
            else -> R.drawable.check_off_dark_n
        }
        val checkOn = if (morning) R.drawable.check_on_m else R.drawable.check_on_n

        // A small floating button that opens the app
        rv.setInt(R.id.open_app, "setBackgroundResource", rowBg)
        rv.setTextColor(R.id.open_app, ink)
        rv.setOnClickPendingIntent(
            R.id.open_app,
            PendingIntent.getActivity(
                ctx, 9100 + (if (morning) 0 else 1),
                Intent(ctx, com.pasha.skincare.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )

        items.take(MAX_ROWS).forEachIndexed { index, item ->
            val row = RemoteViews(ctx.packageName, R.layout.widget_row)
            row.setInt(R.id.row_root, "setBackgroundResource", rowBg)
            // outside its time window (and not unlocked) the rows look slightly grayed out
            row.setFloat(R.id.row_root, "setAlpha", if (locked) 0.6f else 1f)
            val iconRes = BodyIcons.resFor(item.icon)
            val iconPhoto = BodyIcons.photoName(item.icon)?.let { n -> Photos.load(ctx, n, 200)?.let { Photos.circle(it, 120) } }
            row.setInt(R.id.row_icon, "setBackgroundResource", if (iconRes != null || iconPhoto != null) R.drawable.ic_bg_white else iconBg)
            if (iconPhoto != null) {
                row.setTextViewText(R.id.row_icon, "")
                row.setViewVisibility(R.id.row_icon_img, View.VISIBLE)
                row.setImageViewBitmap(R.id.row_icon_img, iconPhoto)
            } else if (iconRes != null) {
                row.setTextViewText(R.id.row_icon, "")
                row.setViewVisibility(R.id.row_icon_img, View.VISIBLE)
                row.setImageViewResource(R.id.row_icon_img, iconRes)
            } else {
                row.setTextViewText(R.id.row_icon, item.icon)
                row.setViewVisibility(R.id.row_icon_img, View.GONE)
            }
            row.setTextViewText(R.id.row_title, item.title)
            row.setTextColor(R.id.row_title, ink)
            row.setTextViewText(R.id.row_sub, item.subtitle)
            row.setTextColor(R.id.row_sub, ink)
            row.setImageViewResource(R.id.row_check, if (item.done) checkOn else checkOff)
            row.setOnClickPendingIntent(R.id.row_root, actionIntent(ctx, ACTION_TOGGLE, session, index))
            val photoName = item.photo
            val thumb = if (showPhotos && photoName != null) {
                Photos.load(ctx, photoName, 160)?.let { Photos.circle(it, 96) }
            } else null
            if (thumb != null) {
                row.setViewVisibility(R.id.row_photo, View.VISIBLE)
                row.setImageViewBitmap(R.id.row_photo, thumb)
            } else {
                row.setViewVisibility(R.id.row_photo, View.GONE)
            }
            row.setViewVisibility(R.id.row_note, if (DisplayPrefs.flag(ctx, DisplayPrefs.WIDGET_NOTES)) View.VISIBLE else View.GONE)
            row.setImageViewResource(R.id.row_note, if (item.treatmentId in noted) R.drawable.ic_note_on else R.drawable.ic_note_off)
            row.setInt(R.id.row_note, "setColorFilter", ink)
            row.setOnClickPendingIntent(
                R.id.row_note,
                if (locked) actionIntent(ctx, ACTION_TOGGLE, session, -1) else noteIntent(ctx, session, item.treatmentId, today),
            )
            rv.addView(R.id.rows, row)
        }

        rv.setViewVisibility(R.id.empty, if (items.isEmpty()) View.VISIBLE else View.GONE)
        rv.setTextColor(R.id.empty, ink)

        mgr.updateAppWidget(id, rv)
    }

    /** Wakes the widgets when an active window opens or closes, so the lock follows the clock. */
    private fun scheduleNextBoundary(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, 9001,
            Intent(ctx, WidgetActionReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.set(AlarmManager.RTC, ActiveWindows.nextBoundaryMillis() + 1000, pi)
    }
}

abstract class BaseWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetUpdater.updateAll(context)
    }
}

class MorningWidgetProvider : BaseWidgetProvider()
class EveningWidgetProvider : BaseWidgetProvider()

/** Protects against stacked-up widget taps: one tap at a time, and the same row only once per moment. */
object TapGuard {
    val mutex = Mutex()
    private const val WINDOW_MS = 700L
    private val last = HashMap<String, Long>()

    @Synchronized
    fun accept(session: String, index: Int): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        val key = "$session:$index"
        val prev = last[key]
        if (prev != null && now - prev < WINDOW_MS) return false
        last[key] = now
        return true
    }
}

class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val session = intent.getStringExtra("session")
                var celebrate = false
                when (intent.action) {
                    ACTION_TOGGLE -> {
                        val index = intent.getIntExtra("index", -1)
                        if (session != null) {
                            if (WidgetUpdater.isLocked(app, session)) {
                                AppLog.i("Widget", "Tap ignored: $session widget is locked")
                            } else if (!TapGuard.accept(session, index)) {
                                // A burst of taps on the same row (or a stalled queue releasing all at once) counts once.
                                AppLog.i("Widget", "Tap ignored: repeated tap on $session row $index")
                            } else TapGuard.mutex.withLock {
                                val dao = AppDb.get(app).dao()
                                val today = LocalDate.now().toString()
                                val ui = RoutineRepo.snapshot(dao, session, today)
                                val item = ui.items.getOrNull(index)
                                if (item != null) {
                                    RoutineRepo.toggle(dao, session, item.treatmentId, today)
                                    if (!item.done) {
                                        com.pasha.skincare.Sounds.widgetChecked(app, ui.items.count { it.done }, ui.items.size, session == MORNING)
                                        if (ui.items.count { !it.done } == 1) celebrate = true
                                    }
                                }
                            }
                        }
                    }
                    ACTION_UNLOCK -> if (session != null) {
                        WidgetUpdater.unlockForToday(app, session)
                        AppLog.i("Widget", "$session widget unlocked for today")
                    }
                    else -> AppLog.i("Widget", "Refresh: ${intent.action}")
                }
                if (celebrate && session != null) WidgetUpdater.celebrating = session
                WidgetUpdater.updateAllNow(app)
                if (celebrate && session != null) {
                    try {
                        WidgetUpdater.playCelebration(app, session)
                    } finally {
                        WidgetUpdater.celebrating = null
                    }
                    WidgetUpdater.updateAllNow(app) // back to the crisp, full-size finished picture
                }
            } catch (e: Exception) {
                AppLog.e("Widget", "Action ${intent.action} failed", e)
            } finally {
                // Finish at once: holding the tap open makes Android queue the next taps behind it and replay them later.
                pending.finish()
            }
        }
    }
}

/**
 * Decoration for the widget once everything is done: firework bursts drawn as rays, sparkles and thin smoke lines.
 * It never tints the sky itself, so the background keeps its lightest (morning) or darkest (evening) colour.
 * p runs from 0 to 1: rockets of smoke climb, bursts open, sparkles pop in. At p = 1 it is the finished picture.
 */
object Sparkles {
    private fun clamp01(x: Float) = x.coerceIn(0f, 1f)

    fun draw(canvas: Canvas, w: Float, h: Float, density: Float, seedText: String, morning: Boolean, p: Float = 1f, fade: Float = 1f) {
        // fade 0 = bright burst, fade 1 = only faint hints of it (the resting look)
        val night = if (morning) 1f else 0.6f // night traces are gentler than the day ones
        val k = (1f - 0.8f * fade) * night
        val rnd = java.util.Random(seedText.hashCode().toLong())
        val colors = if (morning)
            intArrayOf(0xFFD86B94.toInt(), 0xFFFF9F1C.toInt(), 0xFFFFB444.toInt(), 0xFF06C28F.toInt(), 0xFFB388FF.toInt(), 0xFF4CA6F0.toInt())
        else
            intArrayOf(0xFFFFD166.toInt(), 0xFFFFFFFF.toInt(), 0xFF9BD0FF.toInt(), 0xFFFF9EC0.toInt(), 0xFFB9A4FF.toInt(), 0xFF7BFFD0.toInt())
        val smoke = if (morning) 0xFFB8607F.toInt() else 0xFFFFFFFF.toInt()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val base = minOf(w, h)
        val centres = listOf(0.18f to 0.30f, 0.80f to 0.24f, 0.50f to 0.46f, 0.92f to 0.62f, 0.07f to 0.66f)

        // thin smoke lines rising to each burst, drawn progressively
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeCap = android.graphics.Paint.Cap.ROUND
        centres.forEachIndexed { i, (fx, fy) ->
            val x = fx * w
            val y = fy * h
            val full = android.graphics.Path()
            full.moveTo(x + (rnd.nextFloat() - 0.5f) * 20f * density, h)
            full.cubicTo(x - 16f * density, h * 0.8f, x + 18f * density, (h + y) / 2f, x, y)
            val rp = clamp01((p - i * 0.1f) / 0.3f)
            if (rp > 0f) {
                val seg = android.graphics.Path()
                val pm = android.graphics.PathMeasure(full, false)
                pm.getSegment(0f, pm.length * rp, seg, true)
                paint.strokeWidth = 2.2f * density
                paint.color = smoke
                paint.alpha = (70 * night).toInt()
                canvas.drawPath(seg, paint)
                paint.strokeWidth = 5f * density
                paint.alpha = (26 * night).toInt()
                canvas.drawPath(seg, paint)
            }
        }

        // bursts: rays with a bright dot at the tip
        centres.forEachIndexed { bi, (fx, fy) ->
            val cx = fx * w
            val cy = fy * h
            val r = base * (0.16f + 0.05f * (bi % 3))
            val col = colors[(bi + rnd.nextInt(2)) % colors.size]
            val col2 = colors[(bi * 2 + 3) % colors.size]
            val rays = 18
            val bp = clamp01((p - bi * 0.1f - 0.2f) / 0.4f)
            val ease = 1f - (1f - bp) * (1f - bp)
            for (j in 0 until rays) {
                val a = j * 6.2832f / rays + rnd.nextFloat() * 0.1f
                val inner = r * 0.3f
                val outerFull = r * (0.75f + rnd.nextFloat() * 0.3f)
                if (bp <= 0f) continue
                val outer = inner + (outerFull - inner) * ease
                val c = if (j % 2 == 0) col else col2
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = (1.8f + 0.7f * (1f - fade)) * density
                paint.color = c
                paint.alpha = (255 * k).toInt()
                canvas.drawLine(cx + kotlin.math.cos(a) * inner, cy + kotlin.math.sin(a) * inner, cx + kotlin.math.cos(a) * outer, cy + kotlin.math.sin(a) * outer, paint)
                paint.style = android.graphics.Paint.Style.FILL
                canvas.drawCircle(cx + kotlin.math.cos(a) * outer * 1.08f, cy + kotlin.math.sin(a) * outer * 1.08f, 2.4f * density, paint)
            }
            if (bp > 0f) {
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = 0xFFFFFFFF.toInt()
                paint.alpha = (230 * k).toInt()
                canvas.drawCircle(cx, cy, 3f * density * (1f + (1f - bp) * 3f), paint)
            }
        }

        // four-pointed sparkles popping in around
        val path = android.graphics.Path()
        paint.style = android.graphics.Paint.Style.FILL
        repeat(22) { n ->
            val cx = rnd.nextFloat() * w
            val cy = rnd.nextFloat() * h
            val rFull = (3f + rnd.nextFloat() * 7f) * density
            paint.color = colors[rnd.nextInt(colors.size)]
            paint.alpha = ((170 + rnd.nextInt(80)) * k).toInt()
            val sp = clamp01((p - 0.15f - (n % 11) * 0.05f) / 0.2f)
            if (sp > 0f) {
                // a little overshoot so they pop
                val r = rFull * (sp + 0.5f * kotlin.math.sin(sp * 3.1416f) * (1f - sp))
                path.reset()
                path.moveTo(cx, cy - r)
                path.quadTo(cx, cy, cx + r, cy)
                path.quadTo(cx, cy, cx, cy + r)
                path.quadTo(cx, cy, cx - r, cy)
                path.quadTo(cx, cy, cx, cy - r)
                canvas.drawPath(path, paint)
            }
        }
    }
}
