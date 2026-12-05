package com.pasha.skincare

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Sounds are pre-rendered recordings in res/raw (glass-bell chimes with a soft string pad, and two celebrations
 * with a mark tree). Ten chimes cover a session: morning climbs from the first to the last, evening sinks back.
 * Every file is level-matched, so nothing jumps out; the in-app slider scales them all.
 */
object Sounds {
    /** 0.05 to 1.0. The person sets it in Settings, Routine display. */
    @Volatile
    var volume: Float = 0.5f

    fun init(ctx: Context) { volume = DisplayPrefs.soundVolume(ctx) }

    private val chimes = intArrayOf(
        R.raw.chime_0, R.raw.chime_1, R.raw.chime_2, R.raw.chime_3, R.raw.chime_4,
        R.raw.chime_5, R.raw.chime_6, R.raw.chime_7, R.raw.chime_8, R.raw.chime_9,
    )

    // The night set avoids B, so notes piling up never lean toward a minor chord.
    private val eveningChimes = intArrayOf(
        R.raw.evening_chime_0, R.raw.evening_chime_1, R.raw.evening_chime_2, R.raw.evening_chime_3, R.raw.evening_chime_4,
        R.raw.evening_chime_5, R.raw.evening_chime_6, R.raw.evening_chime_7, R.raw.evening_chime_8, R.raw.evening_chime_9,
    )

    /** Players that are still sounding. Held here so the system cannot clean one up half way through its fade-out. */
    private val live = java.util.Collections.synchronizedSet(HashSet<MediaPlayer>())

    private const val CHIME_MS = 4000L
    private const val CELEBRATION_MS = 5800L

    /** How long the sound for this check lasts, so a widget tap can stay alive until it has fully faded. */
    fun lengthMs(doneBefore: Int, total: Int): Long = (if (doneBefore >= total - 1) CELEBRATION_MS else CHIME_MS) + 300L

    private fun play(ctx: Context, res: Int) {
        val app = ctx.applicationContext
        val vol = volume
        Thread {
            try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
                val mp = MediaPlayer.create(app, res, attrs, AudioManager.AUDIO_SESSION_ID_GENERATE) ?: return@Thread
                mp.setVolume(vol, vol)
                live.add(mp)
                mp.setOnCompletionListener { live.remove(it); it.release() }
                mp.setOnErrorListener { p, _, _ -> live.remove(p); p.release(); true }
                mp.start()
            } catch (_: Exception) { }
        }.start()
    }

    /**
     * The chime for the Nth checked treatment (up to ten distinct ones). Morning climbs from the first chime
     * to the last, evening starts on the last and sinks. The very last treatment plays the celebration instead.
     */
    fun step(ctx: Context, doneBefore: Int, total: Int, morning: Boolean) {
        if (total <= 0) return
        if (doneBefore >= total - 1) { celebrate(ctx, morning); return }
        val steps = total - 1
        val last = chimes.size - 1
        val pos = if (steps <= 1) 0 else Math.round(doneBefore * last.toDouble() / (steps - 1)).toInt()
        val idx = if (morning) pos else last - pos
        play(ctx, (if (morning) chimes else eveningChimes)[idx.coerceIn(0, last)])
    }

    /** Rising bells and a swelling string chord with a mark-tree sweep (morning), or the settling version (evening). */
    fun celebrate(ctx: Context, morning: Boolean) {
        play(ctx, if (morning) R.raw.celebrate_morning else R.raw.celebrate_evening)
    }

    private fun vibrator(ctx: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    private fun buzz(ctx: Context, big: Boolean) {
        try {
            val v = vibrator(ctx) ?: return
            if (big) v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 70, 60, 70, 140), -1))
            else v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) { }
    }

    /** Feedback for a treatment checked from a widget, following the person's settings. */
    fun widgetChecked(ctx: Context, doneBefore: Int, total: Int, morning: Boolean): Long {
        var soundMs = 0L
        if (DisplayPrefs.flag(ctx, DisplayPrefs.SOUND)) { step(ctx, doneBefore, total, morning); soundMs = lengthMs(doneBefore, total) }
        if (DisplayPrefs.flag(ctx, DisplayPrefs.HAPTIC)) buzz(ctx, doneBefore >= total - 1)
        return soundMs
    }
}
