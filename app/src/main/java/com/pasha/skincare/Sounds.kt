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

    /** A clear, soft chime for every checked treatment. */
    fun chime() {
        val d = DoubleArray((RATE * 0.9).toInt())
        bell(1318.5, 0.9, 5.0, 0.32, d, 0)           // E6
        bell(1975.5, 0.8, 6.5, 0.14, d, (RATE * 0.06).toInt()) // B6, a little sparkle on top
        play(toShorts(d))
    }

    /** A rising run of bells for the last treatment of the session. */
    fun fanfare() {
        val total = RATE * 2.6
        val d = DoubleArray(total.toInt())
        val step = (RATE * 0.13).toInt()
        val run = listOf(659.25, 783.99, 1046.5, 1318.5)
        run.forEachIndexed { i, f -> bell(f, 0.8, 5.0, 0.3, d, i * step) }
        val at = run.size * step
        listOf(1046.5, 1318.5, 1568.0, 2093.0).forEach { f -> bell(f, 2.0, 2.2, 0.2, d, at) }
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
    fun widgetChecked(ctx: Context, last: Boolean) {
        if (DisplayPrefs.flag(ctx, DisplayPrefs.SOUND)) if (last) fanfare() else chime()
        if (DisplayPrefs.flag(ctx, DisplayPrefs.HAPTIC)) buzz(ctx, last)
    }
}
