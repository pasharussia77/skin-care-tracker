package com.pasha.skincare.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pasha.skincare.RoutineItem
import java.time.LocalDate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pasha.skincare.AppViewModel
import com.pasha.skincare.MORNING

@Composable
fun RoutineScreen(vm: AppViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ui by vm.routine.collectAsStateWithLifecycle()
    val morning = ui.session == MORNING
    val n = ui.items.size
    val k = ui.items.count { it.done }
    val ink = Color(SkyRenderer.inkColor(k, n, morning))
    val dark = SkyRenderer.inkIsDark(k, n, morning)
    val accent = Color(SkyRenderer.accent(morning))
    val rowFill = Color.White.copy(alpha = if (dark) 0.36f else 0.14f)
    val notes by vm.notes.collectAsStateWithLifecycle()
    val course by vm.course.collectAsStateWithLifecycle()
    val today = LocalDate.now().toString()
    var noteFor by remember { mutableStateOf<RoutineItem?>(null) }
    val showPhotos = remember { com.pasha.skincare.DisplayPrefs.showPhotos(context) }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { c -> SkyRenderer.draw(c.nativeCanvas, size.width, size.height, k, n, morning) }
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 14.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        if (morning) "MORNING" else "EVENING",
                        color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 3.sp,
                    )
                    val day = ui.courseDay
                    val len = ui.courseLength
                    val sub = when {
                        day == null -> ""
                        len != null && day > len -> "Course ended"
                        else -> "Day $day of $len"
                    }
                    Text(sub, color = ink.copy(alpha = 0.8f), fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("$k / $n", color = ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (morning) "show evening" else "show morning",
                        color = ink.copy(alpha = 0.8f), fontSize = 12.sp,
                        modifier = Modifier.clickable { vm.switchSession() }.padding(top = 2.dp),
                    )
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
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ui.items, key = { it.treatmentId }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (item.done) rowFill.copy(alpha = rowFill.alpha * 0.7f) else rowFill)
                                .border(BorderStroke(1.4.dp, ink.copy(alpha = 0.6f)), RoundedCornerShape(18.dp))
                                .clickable { vm.toggle(item) }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(if (BodyIcons.resFor(item.icon) != null) androidx.compose.ui.graphics.Color.White else ink.copy(alpha = 0.16f))
                                    .border(BorderStroke(1.dp, ink.copy(alpha = 0.5f)), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { BodyIcon(item.icon, 58.dp, 24.sp, whiteCircle = false) }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                            ) {
                                Text(
                                    item.title, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                    maxLines = 1,
                                )
                                Text(
                                    item.subtitle, color = ink.copy(alpha = 0.8f), fontSize = 12.sp,
                                    maxLines = 2,
                                )
                            }
                            if (showPhotos && item.photo != null) {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape).border(BorderStroke(1.dp, ink.copy(alpha = 0.5f)), CircleShape),
                                ) { PhotoThumb(item.photo, 44.dp) }
                                Box(Modifier.width(6.dp))
                            }
                            val hasNote = notes.any { it.date == today && it.session == ui.session && it.treatmentId == item.treatmentId }
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { noteFor = item },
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
                                    .border(BorderStroke(if (item.done) 1.2.dp else 2.dp, if (item.done) ink.copy(alpha = 0.6f) else ink), CircleShape),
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
    noteFor?.let { item ->
        val existing = notes.firstOrNull { it.date == today && it.session == ui.session && it.treatmentId == item.treatmentId }
        NoteDialog(
            title = item.title,
            subtitle = (if (morning) "Morning" else "Evening") + " · today",
            existing = existing,
            onSave = { texts ->
                course?.let { vm.saveNote(it.id, today, ui.session, item.treatmentId, texts) }
                noteFor = null
            },
            onDelete = if (existing != null) {
                { vm.deleteNote(today, ui.session, item.treatmentId); noteFor = null }
            } else null,
            onDismiss = { noteFor = null },
        )
    }
}
