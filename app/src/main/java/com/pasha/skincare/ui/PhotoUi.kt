package com.pasha.skincare.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pasha.skincare.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** A round thumbnail of a saved medicine photo. */
@Composable
fun PhotoThumb(name: String, size: Dp) {
    val ctx = LocalContext.current
    val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) { Photos.load(ctx, name, 256)?.asImageBitmap() }
    }
    Box(Modifier.size(size).clip(CircleShape).background(Color(0x22808080))) {
        img?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** Move and zoom a picture inside a square frame, rotate it if needed, then keep the square. */
@Composable
fun CropDialog(source: Bitmap, onDone: (Bitmap) -> Unit, onCancel: () -> Unit) {
    val vPx = with(LocalDensity.current) { 320.dp.toPx() }
    var bmp by remember { mutableStateOf(source) }
    fun minScaleOf(b: Bitmap) = max(vPx / b.width, vPx / b.height)
    var scale by remember { mutableFloatStateOf(minScaleOf(source)) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    fun clamp(o: Offset, s: Float, b: Bitmap): Offset {
        val mx = max(0f, (b.width * s - vPx) / 2f)
        val my = max(0f, (b.height * s - vPx) / 2f)
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    val image = remember(bmp) { bmp.asImageBitmap() }

    fun render(): Bitmap {
        val out = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        val k = 512f / vPx
        val left = vPx / 2f - bmp.width * scale / 2f + offset.x
        val top = vPx / 2f - bmp.height * scale / 2f + offset.y
        val m = Matrix()
        m.postScale(scale, scale)
        m.postTranslate(left, top)
        m.postScale(k, k)
        c.drawBitmap(bmp, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onCancel) { Text("Cancel", color = Color.White) }
                TextButton(onClick = { onDone(render()) }) { Text("Use photo", color = Color(0xFFF7A8C4)) }
            }
            Text("Drag to move, pinch to zoom", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
            Canvas(
                Modifier
                    .size(320.dp)
                    .clipToBounds()
                    .background(Color(0xFF222222))
                    .pointerInput(bmp) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val min = minScaleOf(bmp)
                            val ns = (scale * zoom).coerceIn(min, min * 6f)
                            scale = ns
                            offset = clamp(offset + pan, ns, bmp)
                        }
                    },
            ) {
                val w = bmp.width * scale
                val h = bmp.height * scale
                drawImage(
                    image,
                    dstOffset = IntOffset((size.width / 2f - w / 2f + offset.x).roundToInt(), (size.height / 2f - h / 2f + offset.y).roundToInt()),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
                drawRect(Color.White.copy(alpha = 0.9f), style = Stroke(2.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.7f), radius = size.width / 2f - 2.dp.toPx(), style = Stroke(1.5.dp.toPx()))
            }
            Text("The circle shows how it appears in your routine.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = {
                    val m = Matrix().apply { postRotate(90f) }
                    val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                    bmp = rotated
                    scale = minScaleOf(rotated)
                    offset = Offset.Zero
                }) { Text("Rotate", color = Color.White) }
                TextButton(onClick = {
                    scale = minScaleOf(bmp)
                    offset = Offset.Zero
                }) { Text("Reset", color = Color.White) }
            }
        }
    }
}
