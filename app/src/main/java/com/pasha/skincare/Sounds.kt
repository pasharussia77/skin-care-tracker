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
    private const val RATE = 44100

    /** 0.05 to 1.0. The person sets it in Settings, Routine display. */
    @Volatile
    var volume: Float = 0.5f

    fun init(ctx: Context) { volume = DisplayPrefs.soundVolume(ctx) }

    private fun play(samples: ShortArray) {
        val vol = volume
        Thread {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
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
                track.setVolume(vol)
                track.play()
                Thread.sleep(samples.size * 1000L / RATE + 250)
                track.release()
            } catch (_: Exception) { }
        }.start()
    }

    /**
     * One bell note. The extra partials are exact multiples of the pitch (2x and 3x), so the ear still hears
     * the intended note even on a phone speaker that cannot play the lowest octave well.
     * Low notes get extra level, since small speakers make them sound much quieter.
     */
    private fun bell(freq: Double, seconds: Double, decay: Double, level: Double, out: DoubleArray, offset: Int) {
        val n = (RATE * seconds).toInt()
        val boost = Math.pow(1000.0 / freq, 0.7).coerceIn(0.7, 2.2)
        for (i in 0 until n) {
            val t = i / RATE.toDouble()
            val attack = minOf(1.0, i / 120.0)
            val v = Math.sin(2 * Math.PI * freq * t) * Math.exp(-t * decay) +
                0.55 * Math.sin(2 * Math.PI * freq * 2 * t) * Math.exp(-t * decay * 1.8) +
                0.3 * Math.sin(2 * Math.PI * freq * 3 * t) * Math.exp(-t * decay * 2.6)
            if (offset + i < out.size) out[offset + i] += v * attack * level * boost
        }
    }

    /** Tiny glints with no pitch: a very short burst of bright, noisy ticks, like a handful of sparkles. */
    private fun glint(out: DoubleArray, offset: Int, level: Double, rnd: java.util.Random) {
        val n = (RATE * 0.05).toInt()
        val f1 = 5200.0 + rnd.nextDouble() * 5000.0
        val f2 = f1 * (1.3 + rnd.nextDouble() * 0.5)
        var prev = 0.0
        for (i in 0 until n) {
            val t = i / RATE.toDouble()
            val env = Math.exp(-t * 110.0) * minOf(1.0, i / 25.0)
            val noise = rnd.nextDouble() * 2 - 1
            val bright = noise - prev // differencing keeps only the high part of the noise
            prev = noise
            val v = (Math.sin(2 * Math.PI * f1 * t) * 0.5 + Math.sin(2 * Math.PI * f2 * t) * 0.3 + bright * 0.35) * env
            if (offset + i < out.size) out[offset + i] += v * level
        }
    }

    /** Scale so the loudest point sits at the given fraction of full scale. Keeps every sound comfortably quiet. */
    private fun toShorts(d: DoubleArray, peak: Double): ShortArray {
        val max = d.maxOf { Math.abs(it) }.coerceAtLeast(1e-6)
        val k = peak / max
        return ShortArray(d.size) { (d[it] * k * 32767).toInt().coerceIn(-32768, 32767).toShort() }
    }

    // A two-octave pentatonic scale, so any step sounds pleasant next to the others.
    private val scale = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.7, 1318.5, 1568.0, 1760.0)

    /**
     * The chime for the Nth checked treatment. Morning climbs from the lowest note to the highest,
     * evening starts on the highest and sinks to the lowest. The very last treatment plays the celebration instead.
     */
    fun step(doneBefore: Int, total: Int, morning: Boolean) {
        if (total <= 0) return
        if (doneBefore >= total - 1) { celebrate(morning); return }
        val steps = total - 1
        val pos = if (steps <= 1) 0 else Math.round(doneBefore * (scale.size - 1).toDouble() / (steps - 1)).toInt()
        val idx = if (morning) pos else scale.size - 1 - pos
        val d = DoubleArray((RATE * 0.9).toInt())
        bell(scale[idx.coerceIn(0, scale.size - 1)], 0.9, 5.0, 0.4, d, 0) // a single note, nothing added above it
        play(toShorts(d, 0.5))
    }

    /** Three bells (rising in the morning, falling at night) with a shower of pitchless sparkles over them. */
    fun celebrate(morning: Boolean) {
        val d = DoubleArray((RATE * 3.2).toInt())
        val notes = if (morning) listOf(1046.5, 1318.5, 1568.0) else listOf(1568.0, 1318.5, 1046.5)
        val gap = (RATE * 0.19).toInt()
        notes.forEachIndexed { i, f -> bell(f, 2.4, 2.0, 0.3, d, i * gap) }
        val at = notes.size * gap
        notes.forEach { f -> bell(f, 2.2, 2.2, 0.12, d, at) }
        // sparkle shower: lots of tiny glints, thickest at first and thinning out
        val rnd = java.util.Random()
        repeat(70) {
            val u = rnd.nextDouble()
            val t = 0.2 + u * u * 2.3
            glint(d, (RATE * t).toInt(), 0.18 + rnd.nextDouble() * 0.2, rnd)
        }
        play(toShorts(d, 0.55))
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
