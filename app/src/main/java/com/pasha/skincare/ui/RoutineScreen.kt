package com.pasha.skincare.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.OutlinedButton
import com.pasha.skincare.DayStatus
import com.pasha.skincare.DisplayPrefs
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pasha.skincare.AppViewModel
import com.pasha.skincare.EVENING
import com.pasha.skincare.MORNING
import com.pasha.skincare.RoutineItem
import com.pasha.skincare.RoutineUi
import com.pasha.skincare.data.Note
import java.time.LocalDate

private fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Morning and evening side by side: swipe left or right to move between them.
 * The sky fills the whole screen, and the navigation buttons float on top of it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RoutineScreen(vm: AppViewModel, onNavigate: (Int) -> Unit) {
    val morningUi by vm.morningRoutine.collectAsStateWithLifecycle()
    val eveningUi by vm.eveningRoutine.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val course by vm.course.collectAsStateWithLifecycle()
    val week by vm.weekStrip.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val showPhotos = remember { com.pasha.skincare.DisplayPrefs.showPhotos(context) }
    val today = LocalDate.now().toString()
    val startPage = remember { if (vm.autoSessionNow() == EVENING) 1 else 0 }
    val pager = rememberPagerState(initialPage = startPage) { 2 }
    var noteTarget by remember { mutableStateOf<Pair<String, RoutineItem>?>(null) }

    val current = if (pager.currentPage == 0) morningUi else eveningUi
    val currentMorning = pager.currentPage == 0
    val ink = Color(SkyRenderer.inkColor(current.items.count { it.done }, current.items.size, currentMorning))
    val dark = SkyRenderer.inkIsDark(current.items.count { it.done }, current.items.size, currentMorning)

    // Phone status and navigation icons follow the sky: dark icons on a pale sky, white on a dark one.
    val view = LocalView.current
    SideEffect {
        val w = view.context.findActivity()?.window
        if (w != null) {
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = dark
            c.isAppearanceLightNavigationBars = dark
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val w = view.context.findActivity()?.window
            if (w != null) {
                val c = WindowCompat.getInsetsController(w, view)
                c.isAppearanceLightStatusBars = true
                c.isAppearanceLightNavigationBars = true
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val ui = if (page == 0) morningUi else eveningUi
            RoutinePage(
                ui = ui, page = page, notes = notes, today = today, showPhotos = showPhotos, week = week,
                onToggle = { vm.toggle(ui.session, it) },
                onResume = { vm.resumeCourse() },
                onNote = { noteTarget = ui.session to it },
            )
        }
        FloatingNav(
            ink = ink, dark = dark, accent = Color(SkyRenderer.accent(currentMorning)),
            onNavigate = onNavigate,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    noteTarget?.let { (session, item) ->
        val existing = notes.firstOrNull { it.date == today && it.session == session && it.treatmentId == item.treatmentId }
        NoteDialog(
            title = item.title,
            subtitle = (if (session == MORNING) "Morning" else "Evening") + " · today",
            existing = existing,
            onSave = { texts ->
                course?.let { vm.saveNote(it.id, today, session, item.treatmentId, texts) }
                noteTarget = null
            },
            onDelete = if (existing != null) {
                { vm.deleteNote(today, session, item.treatmentId); noteTarget = null }
            } else null,
            onDismiss = { noteTarget = null },
        )
    }
}

@Composable
private fun RoutinePage(
    ui: RoutineUi,
    page: Int,
    notes: List<Note>,
    today: String,
    showPhotos: Boolean,
    week: List<Pair<LocalDate, DayStatus>>,
    onToggle: (RoutineItem) -> Unit,
    onResume: () -> Unit,
    onNote: (RoutineItem) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val notePreview = remember { DisplayPrefs.flag(context, DisplayPrefs.NOTE_PREVIEW) }
    val showWeek = remember { DisplayPrefs.flag(context, DisplayPrefs.WEEK_STRIP) }
    var celebrate by remember { mutableStateOf(0) }
    var prevK by remember { mutableStateOf(ui.items.count { it.done }) }
    val tap: (RoutineItem) -> Unit = { item ->
        if (!item.done) {
            val last = ui.items.count { !it.done } == 1
            if (DisplayPrefs.flag(context, DisplayPrefs.HAPTIC)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (DisplayPrefs.flag(context, DisplayPrefs.SOUND)) { if (last) DoneSound.fanfare() else DoneSound.play() }
        }
        onToggle(item)
    }
    LaunchedEffect(ui.items.count { it.done }, ui.items.size) {
        val now = ui.items.count { it.done }
        if (ui.items.isNotEmpty() && now == ui.items.size && prevK < now) celebrate += 1
        prevK = now
    }
    val morning = ui.session == MORNING
    val n = ui.items.size
    val k = ui.items.count { it.done }
    val ink = Color(SkyRenderer.inkColor(k, n, morning))
    val dark = SkyRenderer.inkIsDark(k, n, morning)
    val accent = Color(SkyRenderer.accent(morning))
    val rowFill = Color.White.copy(alpha = if (dark) 0.36f else 0.14f)
    val bottomSpace = 120.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { c -> SkyRenderer.draw(c.nativeCanvas, size.width, size.height, k, n, morning) }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp)) {
            val day = ui.courseDay
            val len = ui.courseLength
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        if (morning) "MORNING" else "EVENING",
                        color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 3.sp,
                    )
                    when {
                        ui.paused -> Row(verticalAlignment = Alignment.Bottom) {
                            Text("Paused", color = ink, fontWeight = FontWeight.Bold, fontSize = 48.sp, lineHeight = 52.sp)
                            if (day != null) Text("  after day $day", color = ink.copy(alpha = 0.8f), fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        day == null -> {}
                        len != null && day > len ->
                            Text("Course ended", color = ink, fontWeight = FontWeight.Bold, fontSize = 34.sp)
                        else -> Row(verticalAlignment = Alignment.Bottom) {
                            Text("Day $day", color = ink, fontWeight = FontWeight.Bold, fontSize = 54.sp, lineHeight = 58.sp)
                            Text(
                                "  of $len", color = ink.copy(alpha = 0.8f), fontSize = 18.sp,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("$k / $n", color = ink, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                    if (n > 0 && k == n) Text("All done", color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(Modifier.padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 0..1) {
                            Box(
                                Modifier.size(8.dp).clip(CircleShape)
                                    .background(if (i == page) ink else ink.copy(alpha = 0.3f)),
                            )
                        }
                    }
                }
            }
            if (showWeek && week.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    week.forEach { (date, status) ->
                        val isToday = date == LocalDate.now()
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.US),
                                color = ink.copy(alpha = 0.75f), fontSize = 11.sp,
                            )
                            Box(
                                Modifier.padding(top = 3.dp).size(34.dp).clip(CircleShape)
                                    .background(
                                        when (status) {
                                            DayStatus.COMPLETE -> accent
                                            DayStatus.PARTIAL -> accent.copy(alpha = 0.4f)
                                            else -> Color.Transparent
                                        },
                                    )
                                    .border(
                                        BorderStroke(
                                            if (isToday) 2.5.dp else 1.2.dp,
                                            when {
                                                status == DayStatus.MISSED -> Color(0xFFE5645F)
                                                isToday -> ink
                                                status == DayStatus.NONE -> ink.copy(alpha = 0.15f)
                                                else -> ink.copy(alpha = 0.45f)
                                            },
                                        ),
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    date.dayOfMonth.toString(), fontSize = 13.sp,
                                    color = if (status == DayStatus.COMPLETE) Color.White else ink.copy(alpha = if (status == DayStatus.NONE) 0.5f else 1f),
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
            if (ui.paused) {
                Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("The course is on hold. Nothing is due today.", color = ink, fontSize = 15.sp)
                    OutlinedButton(onClick = onResume, modifier = Modifier.padding(top = 12.dp)) { Text("Resume the course", color = ink) }
                }
            } else if (ui.items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No treatments yet.\nAdd them in Settings, then put them in the routine.",
                        color = ink, fontSize = 14.sp,
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = bottomSpace),
                ) {
                    items(ui.items, key = { it.treatmentId }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (item.done) rowFill.copy(alpha = rowFill.alpha * 0.7f) else rowFill)
                                .border(BorderStroke(1.4.dp, ink.copy(alpha = 0.6f)), RoundedCornerShape(18.dp))
                                .clickable { tap(item) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(if (BodyIcons.isPicture(item.icon)) Color.White else ink.copy(alpha = 0.16f))
                                    .border(BorderStroke(1.dp, ink.copy(alpha = 0.5f)), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { BodyIcon(item.icon, 58.dp, 24.sp, whiteCircle = false) }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(item.title, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                                Text(item.subtitle, color = ink.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 2)
                                if (notePreview) {
                                    val n = notes.firstOrNull { it.date == today && it.session == ui.session && it.treatmentId == item.treatmentId }
                                    val line = n?.let { listOf(it.positive, it.negative, it.side, it.general, it.other).firstOrNull { t -> t.isNotBlank() } }
                                    if (line != null) Text(line, color = accent, fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.Medium)
                                }
                            }
                            val photo = item.photo
                            if (showPhotos && photo != null) {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape)
                                        .border(BorderStroke(1.dp, ink.copy(alpha = 0.5f)), CircleShape),
                                ) { PhotoThumb(photo, 44.dp) }
                                Box(Modifier.width(6.dp))
                            }
                            val hasNote = notes.any { it.date == today && it.session == ui.session && it.treatmentId == item.treatmentId }
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).clickable { onNote(item) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.Edit, contentDescription = "Note",
                                    tint = if (hasNote) accent else ink.copy(alpha = 0.7f),
                                    modifier = Modifier.size(if (hasNote) 24.dp else 20.dp),
                                )
                            }
                            Box(Modifier.width(6.dp))
                            val pop = remember { Animatable(1f) }
                            LaunchedEffect(item.done) {
                                if (item.done) {
                                    pop.snapTo(0.6f)
                                    pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 380f))
                                }
                            }
                            Box(
                                Modifier
                                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (item.done) accent else Color.Transparent)
                                    .border(
                                        BorderStroke(if (item.done) 1.2.dp else 2.dp, if (item.done) ink.copy(alpha = 0.6f) else ink),
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.done) {
                                    Icon(Icons.Default.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        if (celebrate > 0) Fireworks(key = celebrate)
    }
}

/** The four main buttons, floating over the sky instead of sitting in a bar. */
@Composable
private fun FloatingNav(ink: Color, dark: Boolean, accent: Color, onNavigate: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(30.dp)
    val items: List<Triple<String, ImageVector, Int>> = listOf(
        Triple("Routine", Icons.Default.Home, 0),
        Triple("Calendar", Icons.Default.DateRange, 1),
        Triple("Notes", Icons.Default.Edit, 2),
        Triple("Settings", Icons.Default.Settings, 3),
    )
    Row(
        modifier
            .navigationBarsPadding()
            .padding(bottom = 14.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (dark) 0.42f else 0.24f))
            .border(BorderStroke(1.2.dp, ink.copy(alpha = 0.45f)), shape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (label, icon, index) ->
            val selected = index == 0
            Column(
                Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (selected) accent.copy(alpha = 0.35f) else Color.Transparent)
                    .clickable { if (!selected) onNavigate(index) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, contentDescription = label, tint = ink, modifier = Modifier.size(24.dp))
                Text(label, color = ink, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

/** Sounds for checking treatments. */
object DoneSound {
    /** A short, soft tick. */
    fun play() {
        try {
            val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 35)
            tg.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 130)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tg.release() }, 400)
        } catch (_: Exception) { }
    }

    /** A bright little rising fanfare, made from plain sine notes, for when the last treatment is done. */
    fun fanfare() {
        Thread {
            try {
                val rate = 22050
                val notes = listOf(
                    doubleArrayOf(523.25) to 0.14, doubleArrayOf(659.25) to 0.14, doubleArrayOf(783.99) to 0.14,
                    doubleArrayOf(1046.5, 1318.5, 1568.0) to 0.9,
                )
                val data = ArrayList<Short>()
                for ((freqs, dur) in notes) {
                    val n = (rate * dur).toInt()
                    for (i in 0 until n) {
                        val t = i / rate.toDouble()
                        val env = minOf(1.0, i / 160.0) * Math.exp(-t * if (dur > 0.5) 3.2 else 7.0)
                        var v = 0.0
                        for (f in freqs) v += Math.sin(2 * Math.PI * f * t) * 0.6 + Math.sin(4 * Math.PI * f * t) * 0.18
                        v = v / freqs.size * env * 0.55
                        data.add((v * 32767).toInt().coerceIn(-32768, 32767).toShort())
                    }
                }
                val arr = data.toShortArray()
                val track = android.media.AudioTrack.Builder()
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    )
                    .setAudioFormat(
                        android.media.AudioFormat.Builder()
                            .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build(),
                    )
                    .setBufferSizeInBytes(arr.size * 2)
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                    .build()
                track.write(arr, 0, arr.size)
                track.play()
                Thread.sleep(arr.size * 1000L / rate + 250)
                track.release()
            } catch (_: Exception) { }
        }.start()
    }
}

private class Spark(val angle: Float, val speed: Float, val size: Float)
private class Burst(val x: Float, val y: Float, val delay: Float, val color: Color, val sparks: List<Spark>)

/** A few firework bursts that rise, spread and fade over about three seconds. Touches pass through. */
@Composable
fun Fireworks(key: Int) {
    val bursts = remember(key) {
        val rnd = java.util.Random(key * 7919L)
        val palette = listOf(0xFFFFD166, 0xFFEF476F, 0xFF06D6A0, 0xFF73B1FF, 0xFFFFFFFF, 0xFFD86B94).map { Color(it) }
        List(6) { i ->
            Burst(
                x = 0.15f + rnd.nextFloat() * 0.7f, y = 0.15f + rnd.nextFloat() * 0.4f,
                delay = i * 0.11f, color = palette[rnd.nextInt(palette.size)],
                sparks = List(42) { Spark(rnd.nextFloat() * 6.2832f, 0.35f + rnd.nextFloat() * 0.65f, 2.5f + rnd.nextFloat() * 3f) },
            )
        }
    }
    val t = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { t.animateTo(1f, androidx.compose.animation.core.tween(3200, easing = androidx.compose.animation.core.LinearEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val reach = minOf(w, h) * 0.42f
        bursts.forEach { b ->
            val u = ((t.value - b.delay) / 0.55f)
            if (u in 0f..1f) {
                val ease = 1f - (1f - u) * (1f - u)
                b.sparks.forEach { s ->
                    val dx = kotlin.math.cos(s.angle) * s.speed * reach * ease
                    val dy = kotlin.math.sin(s.angle) * s.speed * reach * ease + u * u * 70f
                    val a = (1f - u).coerceIn(0f, 1f)
                    drawCircle(b.color.copy(alpha = a), radius = s.size * (1.2f - u * 0.7f) * density, center = Offset(b.x * w + dx, b.y * h + dy))
                }
                // a quick bright flash at the centre
                if (u < 0.15f) drawCircle(Color.White.copy(alpha = 0.7f * (1f - u / 0.15f)), radius = 26f * density * (0.5f + u * 5f), center = Offset(b.x * w, b.y * h))
            }
        }
    }
}
