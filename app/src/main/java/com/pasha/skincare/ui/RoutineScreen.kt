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
                ui = ui, page = page, notes = notes, today = today, showPhotos = showPhotos,
                onToggle = { vm.toggle(ui.session, it) },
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
    onToggle: (RoutineItem) -> Unit,
    onNote: (RoutineItem) -> Unit,
) {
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
            if (ui.items.isEmpty()) {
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
                                .height(72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (item.done) rowFill.copy(alpha = rowFill.alpha * 0.7f) else rowFill)
                                .border(BorderStroke(1.4.dp, ink.copy(alpha = 0.6f)), RoundedCornerShape(18.dp))
                                .clickable { onToggle(item) }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(if (BodyIcons.resFor(item.icon) != null) Color.White else ink.copy(alpha = 0.16f))
                                    .border(BorderStroke(1.dp, ink.copy(alpha = 0.5f)), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { BodyIcon(item.icon, 58.dp, 24.sp, whiteCircle = false) }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(item.title, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                                Text(item.subtitle, color = ink.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 2)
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
                            Box(
                                Modifier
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
