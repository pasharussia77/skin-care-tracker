package com.pasha.skincare

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Small synthesized sounds, so no sound files are needed. */
object Sounds {
    private const val RATE = 22050

    private fun play(samples: ShortArray) {
        Thread {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(samples.size * 1000L / RATE + 250)
                track.release()
            } catch (_: Exception) { }
        }.start()
    }

    /** One note with a bell-like shine and a long soft decay. */
    private fun bell(freq: Double, seconds: Double, decay: Double, level: Double, out: DoubleArray, offset: Int) {
        val n = (RATE * seconds).toInt()
        for (i in 0 until n) {
            val t = i / RATE.toDouble()
            val attack = minOf(1.0, i / 90.0)
            // partials of a struck bell: each higher one fades faster
            val v = Math.sin(2 * Math.PI * freq * t) * Math.exp(-t * decay) +
                0.45 * Math.sin(2 * Math.PI * freq * 2.76 * t) * Math.exp(-t * decay * 2.4) +
                0.25 * Math.sin(2 * Math.PI * freq * 5.4 * t) * Math.exp(-t * decay * 4.5)
            if (offset + i < out.size) out[offset + i] += v * attack * level
        }
    }

    private fun toShorts(d: DoubleArray): ShortArray =
        ShortArray(d.size) { (d[it].coerceIn(-1.0, 1.0) * 32767).toInt().toShort() }

    // A two-octave pentatonic scale, so any step sounds pleasant next to the others (E5 up to A6 is noticeably higher each time).
    private val scale = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.7, 1318.5, 1568.0, 1760.0)

    /**
     * The chime for the Nth checked treatment. Morning climbs from the lowest note to the highest,
     * evening starts on the highest and sinks to the lowest. The very last treatment plays the celebration instead.
     * doneBefore = how many were already done, total = how many there are.
     */
    fun step(doneBefore: Int, total: Int, morning: Boolean) {
        if (total <= 0) return
        if (doneBefore >= total - 1) { celebrate(morning); return }
        val steps = total - 1 // single chimes before the final celebration
        val pos = if (steps <= 1) 0 else Math.round(doneBefore * (scale.size - 1).toDouble() / (steps - 1)).toInt()
        val idx = if (morning) pos else scale.size - 1 - pos
        val f = scale[idx.coerceIn(0, scale.size - 1)]
        val d = DoubleArray((RATE * 1.0).toInt())
        bell(f, 1.0, 4.5, 0.34, d, 0)
        bell(f * 1.5, 0.7, 7.0, 0.1, d, (RATE * 0.03).toInt()) // a soft fifth above, for shine
        play(toShorts(d))
    }

    /** Three bells (rising in the morning, falling at night) with a shower of tiny bells on top. */
    fun celebrate(morning: Boolean) {
        val d = DoubleArray((RATE * 3.2).toInt())
        val notes = if (morning) listOf(1046.5, 1318.5, 1568.0) else listOf(1568.0, 1318.5, 1046.5)
        val gap = (RATE * 0.19).toInt()
        notes.forEachIndexed { i, f ->
            bell(f, 2.6, 1.9, 0.3, d, i * gap)
            bell(f * 2.0, 1.2, 4.0, 0.08, d, i * gap)
        }
        // the closing chord rings together
        val at = notes.size * gap
        notes.forEach { f -> bell(f, 2.4, 2.1, 0.14, d, at) }
        // "rain shine": many tiny, quiet, very high bells scattered over about two seconds
        val rnd = java.util.Random()
        repeat(34) {
            val t = 0.25 + rnd.nextDouble() * 2.0
            val f = 2400.0 + rnd.nextDouble() * 3600.0
            bell(f, 0.4, 13.0, 0.05 + rnd.nextDouble() * 0.07, d, (RATE * t).toInt())
        }
        play(toShorts(d))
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
    fun widgetChecked(ctx: Context, doneBefore: Int, total: Int, morning: Boolean) {
        if (DisplayPrefs.flag(ctx, DisplayPrefs.SOUND)) step(doneBefore, total, morning)
        if (DisplayPrefs.flag(ctx, DisplayPrefs.HAPTIC)) buzz(ctx, doneBefore >= total - 1)
    }
}
