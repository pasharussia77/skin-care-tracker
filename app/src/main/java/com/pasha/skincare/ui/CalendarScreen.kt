package com.pasha.skincare.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pasha.skincare.AppViewModel
import com.pasha.skincare.DayItem
import com.pasha.skincare.CourseMath
import com.pasha.skincare.DayStatus
import com.pasha.skincare.EVENING
import com.pasha.skincare.History
import com.pasha.skincare.MORNING
import com.pasha.skincare.data.Appointment
import com.pasha.skincare.data.Note
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val DONE = Color(0xFF4CAF7D)
private val PARTLY = Color(0xFFF2B84B)
private val MISSED = Color(0xFFE5645F)
private val APPT = Color(0xFF1E9BA8)
private val BAND_PAUSED = Color(0xFF8A8590).copy(alpha = 0.22f)
private val BAND_PLANNED = Color(0xFF5E8BD6).copy(alpha = 0.14f) // night blue, very light
private val BAND_PASSED = Color(0xFFD86B94).copy(alpha = 0.26f) // morning pink, a bit darker

/** The whole course as a month calendar. Tap a day to see, and correct, what was done. courseId null = the active course. */
@Composable
fun CalendarScreen(vm: AppViewModel, courseId: Long? = null, onBack: (() -> Unit)? = null) {
    val active by vm.course.collectAsStateWithLifecycle()
    val courses by vm.allCourses.collectAsStateWithLifecycle()
    val cid = courseId ?: active?.id
    val course = courses.firstOrNull { it.id == cid }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (onBack != null) {
            Header(course?.name ?: "Course", onBack)
        } else {
            Text("Calendar", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 4.dp))
        }
        if (course == null || cid == null) {
            Box(Modifier.fillMaxSize().padding(24.dp)) { Text("No course yet. Set one up in Settings, Current Course.") }
            return@Column
        }
        CalendarBody(vm, cid)
    }
}

@Composable
private fun CalendarBody(vm: AppViewModel, cid: Long) {
    val courses by vm.allCourses.collectAsStateWithLifecycle()
    val course = courses.first { it.id == cid }
    val assignments by remember(cid) { vm.assignmentsForCourse(cid) }.collectAsStateWithLifecycle(emptyList())
    val records by remember(cid) { vm.recordsForCourse(cid) }.collectAsStateWithLifecycle(emptyList())
    val pauses by remember(cid) { vm.pausesForCourse(cid) }.collectAsStateWithLifecycle(emptyList())
    val allNotes by vm.notes.collectAsStateWithLifecycle()
    val appts by vm.appointments.collectAsStateWithLifecycle()
    val treatments by vm.allTreatments.collectAsStateWithLifecycle()
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val parts by vm.allBodyParts.collectAsStateWithLifecycle()

    val start = LocalDate.parse(course.startDate)
    val today = LocalDate.now()
    val end = CourseMath.endDate(course, pauses, today)
    val firstShown = when {
        today.isBefore(start) -> start
        today.isAfter(end) -> end
        else -> today
    }
    var month by remember(cid) { mutableStateOf(YearMonth.from(firstShown)) }
    var selected by remember(cid) { mutableStateOf(firstShown) }
    var noteTarget by remember { mutableStateOf<Triple<String, String, DayItem>?>(null) }
    var apptEdit by remember { mutableStateOf<Appointment?>(null) }

    val notes = allNotes.filter { it.courseId == cid }
    val todayIso = today.toString()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        val total = course.durationDays
        val dayNo = CourseMath.dayNumber(course, pauses, today)
        when {
            CourseMath.isPaused(pauses, today, today) && !today.isBefore(start) -> Text("Paused", fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
            today.isBefore(start) -> Text("Starts ${prettyDate(course.startDate)}", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
            dayNo > total -> Text("Course ended", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            else -> Row(verticalAlignment = Alignment.Bottom) {
                Text("Day $dayNo", fontSize = 54.sp, lineHeight = 58.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("  of $total", fontSize = 18.sp, modifier = Modifier.padding(bottom = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            course.name + " · " + prettyDate(course.startDate) + " to " + prettyDate(end.toString()) + if (course.status == "COMPLETED") " · completed" else "",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { month = month.minusMonths(1) }) { Text("‹", fontSize = 22.sp) }
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            TextButton(onClick = { month = month.plusMonths(1) }) { Text("›", fontSize = 22.sp) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val offset = month.atDay(1).dayOfWeek.value % 7
        val cells = offset + month.lengthOfMonth()
        val weeks = (cells + 6) / 7
        for (w in 0 until weeks) {
            Row(Modifier.fillMaxWidth()) {
                for (d in 0 until 7) {
                    val idx = w * 7 + d
                    val dayOfMonth = idx - offset + 1
                    if (dayOfMonth < 1 || dayOfMonth > month.lengthOfMonth()) {
                        Box(Modifier.weight(1f).height(52.dp))
                    } else {
                        val date = month.atDay(dayOfMonth)
                        val inCourse = !date.isBefore(start) && !date.isAfter(end)
                        val paused = inCourse && CourseMath.isPaused(pauses, date, today)
                        val status = if (inCourse && !paused) History.status(date.toString(), todayIso, assignments, records) else DayStatus.NONE
                        val dayCats = notes.filter { it.date == date.toString() }
                            .flatMap { it.filledCats() }.distinct()
                        DayCell(
                            modifier = Modifier.weight(1f),
                            number = dayOfMonth, status = status, inCourse = inCourse,
                            isToday = date == today, isSelected = date == selected, cats = dayCats,
                            hasAppt = appts.any { it.date == date.toString() },
                            band = when {
                                !inCourse -> Color.Transparent
                                paused -> BAND_PAUSED
                                date.isAfter(today) -> BAND_PLANNED
                                else -> BAND_PASSED
                            },
                        ) { selected = date }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(DONE, "Done"); Legend(PARTLY, "Partly"); Legend(MISSED, "Missed"); Legend(APPT, "Doctor")
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(BAND_PASSED, "Course, passed"); Legend(BAND_PLANNED, "Course, planned"); Legend(BAND_PAUSED, "Paused")
        }

        // ---- Day detail ----
        val dateIso = selected.toString()
        val future = selected.isAfter(today)
        val selInCourse = !selected.isBefore(start) && !selected.isAfter(end)
        val selPaused = selInCourse && CourseMath.isPaused(pauses, selected, today)
        Text(
            prettyDate(dateIso) + if (selInCourse) "  ·  " + (if (selPaused) "paused" else "Day ${CourseMath.dayNumber(course, pauses, selected, today)}") else "  ·  outside the course",
            fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
        )
        val dayAppts = appts.filter { it.date == dateIso }
        dayAppts.forEach { a ->
            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { apptEdit = a }) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(APPT))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(a.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        val line = listOf(a.time?.let { prettyTime(it) }, a.doctor.ifBlank { null }).filterNotNull().joinToString(" · ")
                        if (line.isNotBlank()) Text(line, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (a.notes.isNotBlank()) Text(a.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Edit", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        OutlinedButton(onClick = { apptEdit = Appointment(date = dateIso, title = "") }, modifier = Modifier.padding(top = 4.dp)) {
            Text("+ Doctor appointment")
        }
        if (!selInCourse) Text("Treatments are only shown for days inside the course.", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (future && selInCourse) Text("This day is in the future.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (selPaused) Text("The course was on hold this day.", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (session in if (selInCourse && !selPaused) listOf(MORNING, EVENING) else emptyList()) {
            val items = History.items(dateIso, session, assignments, records, treatments, products, parts)
            Text(
                (if (session == MORNING) "Morning" else "Evening") + if (items.isNotEmpty()) "  ${items.count { it.done }}/${items.size}" else "",
                fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
            if (items.isEmpty()) {
                Text("No treatments scheduled.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items.forEach { item ->
                val note = notes.firstOrNull { it.date == dateIso && it.session == session && it.treatmentId == item.treatmentId }
                DayRow(
                    item = item, note = note, canCheck = !future,
                    onToggle = { vm.toggleOn(cid, dateIso, session, item.treatmentId) },
                    onNote = { noteTarget = Triple(dateIso, session, item) },
                )
            }
        }
        Box(Modifier.height(24.dp))
    }

    apptEdit?.let { a ->
        AppointmentDialog(
            initial = a,
            onSave = { vm.saveAppointment(it); apptEdit = null },
            onDelete = if (a.id != 0L) { { vm.deleteAppointment(a); apptEdit = null } } else null,
            onDismiss = { apptEdit = null },
        )
    }

    noteTarget?.let { (dateIso, session, item) ->
        val existing = notes.firstOrNull { it.date == dateIso && it.session == session && it.treatmentId == item.treatmentId }
        NoteDialog(
            title = item.title,
            subtitle = prettyDate(dateIso) + " · " + (if (session == MORNING) "Morning" else "Evening"),
            existing = existing,
            onSave = { texts -> vm.saveNote(cid, dateIso, session, item.treatmentId, texts); noteTarget = null },
            onDelete = if (existing != null) {
                { vm.deleteNote(dateIso, session, item.treatmentId); noteTarget = null }
            } else null,
            onDismiss = { noteTarget = null },
        )
    }
}

@Composable
private fun DayCell(
    modifier: Modifier,
    number: Int,
    status: DayStatus,
    inCourse: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    cats: List<NoteCat>,
    hasAppt: Boolean,
    band: Color,
    onClick: () -> Unit,
) {
    val fill = when (status) {
        DayStatus.COMPLETE -> DONE
        DayStatus.PARTIAL -> PARTLY
        else -> Color.Transparent
    }
    val textColor = when {
        status == DayStatus.COMPLETE -> Color.White
        status == DayStatus.PARTIAL -> Color(0xFF3B2A00)
        status == DayStatus.MISSED -> MISSED
        !inCourse -> Color(0xFFBBB5C0)
        else -> Color(0xFF333333)
    }
    Column(
        modifier.height(52.dp).background(band).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(fill)
                .border(
                    when {
                        isSelected -> BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
                        status == DayStatus.MISSED -> BorderStroke(1.5.dp, MISSED)
                        isToday -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
                        else -> BorderStroke(0.dp, Color.Transparent)
                    },
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) { Text(number.toString(), color = textColor, fontSize = 13.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal) }
        Box(Modifier.height(10.dp).padding(top = 2.dp), contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasAppt) Box(Modifier.size(7.dp).clip(CircleShape).background(APPT))
                if (cats.isNotEmpty()) CatDots(cats.take(5), 6)
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Text(label, Modifier.padding(start = 5.dp), fontSize = 12.sp)
    }
}

@Composable
private fun DayRow(item: DayItem, note: Note?, canCheck: Boolean, onToggle: () -> Unit, onNote: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = canCheck, onClick = onToggle)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).border(BorderStroke(1.dp, Color(0x55808080)), CircleShape), contentAlignment = Alignment.Center) {
                BodyIcon(item.icon, 44.dp, 22.sp)
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                if (item.subtitle.isNotBlank()) Text(item.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onNote), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Edit, contentDescription = "Note",
                    tint = if (note != null) MaterialTheme.colorScheme.primary else Color(0xFF8A8590),
                    modifier = Modifier.size(if (note != null) 24.dp else 20.dp),
                )
            }
            Box(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (item.done) DONE else Color.Transparent)
                    .border(BorderStroke(if (item.done) 1.dp else 2.dp, if (item.done) DONE else Color(0xFF555555)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (item.done) Icon(Icons.Default.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AppointmentDialog(initial: Appointment, onSave: (Appointment) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var pickingTime by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(initial.title) }
    var doctor by remember { mutableStateOf(initial.doctor) }
    var notes by remember { mutableStateOf(initial.notes) }
    var time by remember { mutableStateOf(initial.time) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New appointment" else "Appointment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(prettyDate(initial.date), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(title, { title = it }, label = { Text("What (e.g. Dermatologist)") }, singleLine = true)
                OutlinedTextField(doctor, { doctor = it }, label = { Text("Doctor or clinic (optional)") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickingTime = true }) { Text(time?.let { prettyTime(it) } ?: "Set time") }
                    if (time != null) TextButton(onClick = { time = null }) { Text("No time") }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, minLines = 2)
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = { onSave(initial.copy(title = title.trim(), doctor = doctor.trim(), notes = notes.trim(), time = time)) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MISSED) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
    if (pickingTime) {
        TimeWheelDialog(
            title = "Appointment time",
            initial = time?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() } ?: java.time.LocalTime.of(9, 0),
            onConfirm = { t -> time = "%02d:%02d".format(t.hour, t.minute); pickingTime = false },
            onDismiss = { pickingTime = false },
        )
    }
}
