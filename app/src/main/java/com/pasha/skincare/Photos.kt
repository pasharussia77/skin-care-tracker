package com.pasha.skincare

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.InputStream
import kotlin.math.max

/** Medicine photos live in the app's own folder. The database stores only the file name. */
object Photos {
    fun dir(ctx: Context): File = File(ctx.filesDir, "photos").apply { mkdirs() }

    fun file(ctx: Context, name: String): File = File(dir(ctx), name)

    fun save(ctx: Context, bmp: Bitmap): String {
        val name = "p_${System.currentTimeMillis()}.jpg"
        file(ctx, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return name
    }

    fun delete(ctx: Context, name: String) {
        try { file(ctx, name).delete() } catch (_: Exception) { }
    }

    fun decodeUri(ctx: Context, uri: Uri, maxSide: Int = 1600): Bitmap? =
        decode({ ctx.contentResolver.openInputStream(uri) }, maxSide)

    fun decodeFile(f: File, maxSide: Int = 1600): Bitmap? =
        if (f.exists()) decode({ f.inputStream() }, maxSide) else null

    fun load(ctx: Context, name: String, maxSide: Int): Bitmap? = decodeFile(file(ctx, name), maxSide)

    private fun decode(open: () -> InputStream?, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val raw = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: return null
        val orientation = try {
            open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
                ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        }
        val longest = max(raw.width, raw.height)
        if (longest > maxSide) {
            val s = maxSide.toFloat() / longest
            m.postScale(s, s)
        }
        return if (m.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    }

    /** A round picture for widgets, which cannot clip to a circle themselves. */
    fun circle(src: Bitmap, px: Int): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val scaled = Bitmap.createScaledBitmap(src, px, px, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawCircle(px / 2f, px / 2f, px / 2f, paint)
        return out
    }
}

object DisplayPrefs {
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun showPhotos(ctx: Context) = prefs(ctx).getBoolean("show_photos", true)
    fun setShowPhotos(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("show_photos", on).apply() }

    // Other on/off display choices (names, with the value they have until changed)
    const val HAPTIC = "done_haptic"
    const val SOUND = "done_sound"
    const val NOTE_PREVIEW = "note_preview"
    const val WIDGET_NOTES = "widget_notes"
    const val WIDGET_DAY = "widget_day"
    const val WIDGET_COUNT = "widget_count"
    const val WEEK_STRIP = "week_strip"
    const val WIDGET_ANIM = "widget_anim"

    fun soundVolume(ctx: Context): Float = prefs(ctx).getFloat("sound_volume", 0.5f)
    fun setSoundVolume(ctx: Context, v: Float) { prefs(ctx).edit().putFloat("sound_volume", v).apply() }

    fun flag(ctx: Context, key: String): Boolean = prefs(ctx).getBoolean(key, key != NOTE_PREVIEW && key != WEEK_STRIP)
    fun setFlag(ctx: Context, key: String, on: Boolean) { prefs(ctx).edit().putBoolean(key, on).apply() }
}
