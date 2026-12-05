package com.pasha.skincare.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pasha.skincare.ActiveWindows
import com.pasha.skincare.AppLog
import com.pasha.skincare.AppViewModel
import com.pasha.skincare.Backup
import com.pasha.skincare.EVENING
import com.pasha.skincare.Files
import com.pasha.skincare.MORNING
import com.pasha.skincare.PdfExport
import com.pasha.skincare.Reminders
import com.pasha.skincare.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.util.Date
import java.util.Locale

// ---- Active time windows ----

@Composable
internal fun WindowsScreen(back: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    val seen = tick // read so the screen refreshes after a change
    var picking by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    fun pick(session: String, isStart: Boolean) { picking = session to isStart }
    picking?.let { (session, isStart) ->
        TimeWheelDialog(
            title = (if (session == MORNING) "Morning " else "Evening ") + (if (isStart) "opens at" else "closes at"),
            initial = if (isStart) ActiveWindows.start(session) else ActiveWindows.end(session),
            onConfirm = { t ->
                val s = if (isStart) t else ActiveWindows.start(session)
                val e = if (isStart) ActiveWindows.end(session) else t
                if (s.isBefore(e)) {
                    ActiveWindows.set(session, s, e)
                    error = ""
                    WidgetUpdater.updateAll(context)
                    Reminders.scheduleNext(context)
                    tick += 1
                } else {
                    error = "The window must open before it closes."
                }
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
    Header("Active time windows", back)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Inside a window you can check treatments and edit notes freely. Outside it the widget locks until you unlock it.",
            fontSize = 14.sp,
        )
        for (session in listOf(MORNING, EVENING)) {
            Text(if (session == MORNING) "Morning" else "Evening", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { pick(session, true) }) { Text("Opens ${fmt(ActiveWindows.start(session), seen)}") }
                OutlinedButton(onClick = { pick(session, false) }) { Text("Closes ${fmt(ActiveWindows.end(session), seen)}") }
            }
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    }
}

private fun fmt(t: LocalTime, @Suppress("UNUSED_PARAMETER") refresh: Int): String =
    java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.US).format(t)

// ---- Notifications ----

@Composable
internal fun NotificationsScreen(back: () -> Unit) {
    val context = LocalContext.current
    var onStart by remember { mutableStateOf(Reminders.notifyOnStart(context)) }
    var beforeEnd by remember { mutableStateOf(Reminders.notifyBeforeEnd(context)) }
    var lead by remember { mutableIntStateOf(Reminders.leadMinutes(context)) }
    var appt by remember { mutableStateOf(Reminders.notifyAppointments(context)) }
    var granted by remember { mutableStateOf(Reminders.permissionGranted(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    Header("Notifications", back)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!granted && Build.VERSION.SDK_INT >= 33) {
            Text("Notifications are switched off for this app on your phone.", color = MaterialTheme.colorScheme.error)
            Button(onClick = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tell me when a session opens", Modifier.weight(1f))
            Switch(checked = onStart, onCheckedChange = { onStart = it; Reminders.setNotifyOnStart(context, it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Remind me before a session closes if treatments are not done", Modifier.weight(1f))
            Switch(checked = beforeEnd, onCheckedChange = { beforeEnd = it; Reminders.setNotifyBeforeEnd(context, it) })
        }
        if (beforeEnd) {
            Text("How long before it closes", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 120).forEach { m ->
                    val label = if (m < 60) "$m min" else "${m / 60} h"
                    if (m == lead) {
                        Button(onClick = {}) { Text(label) }
                    } else {
                        OutlinedButton(onClick = { lead = m; Reminders.setLeadMinutes(context, m) }) { Text(label) }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Remind me about doctor appointments (1 hour before, or 8:00 that morning if no time is set)", Modifier.weight(1f))
            Switch(checked = appt, onCheckedChange = { appt = it; Reminders.setNotifyAppointments(context, it) })
        }
        OutlinedButton(onClick = { Reminders.showTest(context) }) { Text("Send a test notification") }
        Text(
            "Reminders only appear for sessions that have treatments in them. Android may delay a reminder by a few minutes to save battery.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- Backup and restore ----

@Composable
internal fun BackupScreen(back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pendingJson by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                    }
                    if (text.isNullOrBlank()) status = "That file is empty." else pendingJson = text
                } catch (e: Exception) {
                    AppLog.e("Backup", "Could not read the chosen file", e)
                    status = "Could not read that file: ${e.message}"
                }
            }
        }
    }
    Header("Backup and recovery", back)
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "A backup is one file with everything: libraries, courses, routines, every daily record, notes, the change log and your settings.",
            fontSize = 14.sp,
        )
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        val json = withContext(Dispatchers.IO) { Backup.toJson(context) }
                        Files.share(context, "backups", "skincare-backup-${Files.stamp()}.json", json.toByteArray(), "application/json", "Skin Care Tracker backup")
                        status = "Backup created. Choose where to send or save it."
                    } catch (e: Exception) {
                        AppLog.e("Backup", "Backup failed", e)
                        status = "Could not create the backup: ${e.message}"
                    }
                    busy = false
                }
            },
        ) { Text("Create backup and share") }
        OutlinedButton(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        val json = withContext(Dispatchers.IO) { Backup.toJson(context) }
                        val name = Files.saveToDownloads(context, "skincare-backup-${Files.stamp()}.json", json.toByteArray(), "application/json")
                        status = if (name != null) "Saved to Downloads as $name" else "Saving to Downloads needs Android 10 or newer. Use the share button."
                    } catch (e: Exception) {
                        AppLog.e("Backup", "Save to Downloads failed", e)
                        status = "Could not save the backup: ${e.message}"
                    }
                    busy = false
                }
            },
        ) { Text("Save backup to Downloads") }
        HorizontalDivider()
        Text("Restore", fontWeight = FontWeight.Bold)
        Text("Restoring replaces everything on this phone with the contents of the backup file. A copy of the current data is kept first.", fontSize = 13.sp)
        OutlinedButton(enabled = !busy, onClick = { picker.launch(arrayOf("*/*")) }) { Text("Restore from a backup file") }
        if (status.isNotEmpty()) Text(status, fontSize = 14.sp)
    }
    pendingJson?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingJson = null },
            title = { Text("Replace everything?") },
            text = { Text("All data on this phone will be replaced by the backup. This cannot be undone, but a copy of the current data is kept.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingJson = null
                    busy = true
                    status = "Restoring..."
                    scope.launch {
                        try {
                            val summary = withContext(Dispatchers.IO) { Backup.restore(context, json) }
                            status = "Restored: $summary."
                        } catch (e: Exception) {
                            AppLog.e("Backup", "Restore failed", e)
                            status = "Could not restore: ${e.message}"
                        }
                        busy = false
                    }
                }) { Text("Restore", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingJson = null }) { Text("Cancel") } },
        )
    }
}

// ---- PDF export ----

@Composable
internal fun ExportScreen(back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Header("Export to PDF", back)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Creates a readable report with course dates, every day's morning and evening treatments and whether they were done, notes with their categories, and the treatment changes.",
            fontSize = 14.sp,
        )
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        val pdf = withContext(Dispatchers.IO) { PdfExport.build(context) }
                        Files.share(context, "exports", "skincare-report-${Files.stamp()}.pdf", pdf, "application/pdf", "Skin treatment report")
                        status = "Report created. Choose where to send or save it."
                    } catch (e: Exception) {
                        AppLog.e("Export", "PDF failed", e)
                        status = "Could not create the PDF: ${e.message}"
                    }
                    busy = false
                }
            },
        ) { Text("Create PDF and share") }
        OutlinedButton(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        val pdf = withContext(Dispatchers.IO) { PdfExport.build(context) }
                        val name = Files.saveToDownloads(context, "skincare-report-${Files.stamp()}.pdf", pdf, "application/pdf")
                        status = if (name != null) "Saved to Downloads as $name" else "Saving to Downloads needs Android 10 or newer. Use the share button."
                    } catch (e: Exception) {
                        AppLog.e("Export", "PDF save failed", e)
                        status = "Could not save the PDF: ${e.message}"
                    }
                    busy = false
                }
            },
        ) { Text("Save PDF to Downloads") }
        if (status.isNotEmpty()) Text(status, fontSize = 14.sp)
    }
}

// ---- Search ----

@Composable
internal fun SearchScreen(vm: AppViewModel, back: () -> Unit) {
    val parts by vm.allBodyParts.collectAsStateWithLifecycle()
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val treatments by vm.allTreatments.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val courses by vm.allCourses.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var openNote by remember { mutableStateOf<com.pasha.skincare.data.Note?>(null) }
    val q = query.trim().lowercase()
    fun has(vararg s: String?) = s.any { it?.lowercase()?.contains(q) == true }

    fun treatmentTitle(t: com.pasha.skincare.data.Treatment): String =
        t.name?.takeIf { it.isNotBlank() } ?: (products.firstOrNull { it.id == t.productId }?.name ?: "Treatment")

    Header("Search", back)
    Column(Modifier.padding(horizontal = 16.dp)) {
        OutlinedTextField(
            query, { query = it }, label = { Text("Medicines, treatments, body parts, notes, courses") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        if (q.length < 2) {
            Text("Type at least two letters.", Modifier.padding(top = 12.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val bp = parts.filter { has(it.name) }
            val pr = products.filter { has(it.name, it.description) }
            val tr = treatments.filter { t ->
                val p = products.firstOrNull { it.id == t.productId }
                val b = parts.firstOrNull { it.id == t.bodyPartId }
                has(t.name, t.procedure, p?.name, b?.name)
            }
            val nt = notes.filter { has(it.positive, it.negative, it.side, it.general, it.other) }
            val co = courses.filter { has(it.name) }
            if (bp.isEmpty() && pr.isEmpty() && tr.isEmpty() && nt.isEmpty() && co.isEmpty()) {
                Text("Nothing found.", Modifier.padding(top = 12.dp))
            }
            LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (bp.isNotEmpty()) item { SectionLabel("Body parts") }
                items(bp, key = { "b${it.id}" }) { Text("${com.pasha.skincare.ui.BodyIcons.textOnly(it.icon)} ${it.name}".trim(), Modifier.padding(vertical = 4.dp)) }
                if (pr.isNotEmpty()) item { SectionLabel("Medicines and products") }
                items(pr, key = { "p${it.id}" }) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(it.name + if (it.archived) "  (deleted)" else "", fontWeight = FontWeight.SemiBold)
                        if (!it.description.isNullOrBlank()) Text(it.description, fontSize = 12.sp)
                    }
                }
                if (tr.isNotEmpty()) item { SectionLabel("Treatments") }
                items(tr, key = { "t${it.id}" }) { t ->
                    val b = parts.firstOrNull { it.id == t.bodyPartId }
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(treatmentTitle(t) + if (t.archived) "  (deleted)" else "", fontWeight = FontWeight.SemiBold)
                        Text(listOfNotNull(b?.name, t.procedure.takeIf { it.isNotBlank() }).joinToString(" · "), fontSize = 12.sp)
                    }
                }
                if (nt.isNotEmpty()) item { SectionLabel("Notes") }
                items(nt, key = { "n${it.id}" }) { n ->
                    val t = treatments.firstOrNull { it.id == n.treatmentId }
                    Column(Modifier.fillMaxWidth().clickable { openNote = n }.padding(vertical = 4.dp)) {
                        Text(prettyDate(n.date) + " · " + (t?.let { treatmentTitle(it) } ?: "Treatment"), fontWeight = FontWeight.SemiBold)
                        val hit = listOf(n.positive, n.negative, n.side, n.general, n.other).firstOrNull { it.lowercase().contains(q) } ?: ""
                        Text(hit.replace('\n', ' '), fontSize = 12.sp, maxLines = 2)
                    }
                }
                if (co.isNotEmpty()) item { SectionLabel("Courses") }
                items(co, key = { "c${it.id}" }) {
                    Text("${it.name}  ·  ${it.startDate}, ${it.durationDays} days" + if (it.status == "COMPLETED") "  (completed)" else "", Modifier.padding(vertical = 4.dp))
                }
            }
        }
    }
    openNote?.let { n ->
        val t = treatments.firstOrNull { it.id == n.treatmentId }
        NoteDialog(
            title = t?.let { treatmentTitle(it) } ?: "Treatment",
            subtitle = prettyDate(n.date) + " · " + (if (n.session == EVENING) "Evening" else "Morning"),
            existing = n,
            onSave = { texts -> vm.saveNote(n.courseId, n.date, n.session, n.treatmentId, texts); openNote = null },
            onDelete = { vm.deleteNote(n.date, n.session, n.treatmentId); openNote = null },
            onDismiss = { openNote = null },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
}

// ---- Change log ----

@Composable
internal fun ChangeLogScreen(vm: AppViewModel, back: () -> Unit) {
    val logs by vm.allLogs.collectAsStateWithLifecycle()
    val df = remember { SimpleDateFormat("MMM d, yyyy  h:mm a", Locale.US) }
    Header("Treatment change log", back)
    if (logs.isEmpty()) {
        Text("No changes yet.", Modifier.padding(16.dp))
    } else {
        LazyColumn(Modifier.padding(horizontal = 16.dp)) {
            items(logs, key = { it.id }) {
                Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                    Text(it.text, fontSize = 14.sp)
                    Text(df.format(Date(it.at)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    }
}

// ---- Previous courses ----

@Composable
internal fun PreviousCoursesScreen(vm: AppViewModel, back: () -> Unit) {
    val courses by vm.allCourses.collectAsStateWithLifecycle()
    var viewing by remember { mutableStateOf<Long?>(null) }
    val v = viewing
    if (v != null) {
        CalendarScreen(vm, courseId = v, onBack = { viewing = null })
        return
    }
    val done = courses.filter { it.status == "COMPLETED" }
    Header("Previous courses", back)
    if (done.isEmpty()) {
        Text("No completed courses yet. When you finish a course it appears here, with its calendar and records.", Modifier.padding(16.dp))
    } else {
        LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(done, key = { it.id }) { c ->
                val end = LocalDate.parse(c.startDate).plusDays(c.durationDays.toLong() - 1)
                Card(Modifier.fillMaxWidth().clickable { viewing = c.id }) {
                    Column(Modifier.padding(14.dp)) {
                        Text(c.name, fontWeight = FontWeight.Bold)
                        Text("${prettyDate(c.startDate)}  to  ${prettyDate(end.toString())}  ·  ${c.durationDays} days", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// ---- Routine display ----

@Composable
internal fun DisplayScreen(back: () -> Unit) {
    val context = LocalContext.current
    var photos by remember { mutableStateOf(com.pasha.skincare.DisplayPrefs.showPhotos(context)) }
    val flags = remember { mutableStateMapOf<String, Boolean>() }
    fun on(key: String) = flags.getOrPut(key) { com.pasha.skincare.DisplayPrefs.flag(context, key) }
    @Composable
    fun Option(key: String, text: String, refreshWidgets: Boolean = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f))
            Switch(checked = on(key), onCheckedChange = {
                flags[key] = it
                com.pasha.skincare.DisplayPrefs.setFlag(context, key, it)
                if (refreshWidgets) WidgetUpdater.updateAll(context)
            })
        }
    }
    Header("Routine display", back)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Routine screen and widgets", fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Show medicine photos on treatment rows", Modifier.weight(1f))
            Switch(checked = photos, onCheckedChange = {
                photos = it
                com.pasha.skincare.DisplayPrefs.setShowPhotos(context, it)
                WidgetUpdater.updateAll(context)
            })
        }
        Text(
            "Add a photo to a medicine in Medicine and Products Library.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Option(com.pasha.skincare.DisplayPrefs.WEEK_STRIP, "Show this week's days under the header on the Routine screen")
        Text("When you check a treatment", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Option(com.pasha.skincare.DisplayPrefs.HAPTIC, "Small vibration")
        Option(com.pasha.skincare.DisplayPrefs.SOUND, "Sounds (a chime for each treatment, and a celebration for the last one)")
        var vol by remember { mutableStateOf(com.pasha.skincare.DisplayPrefs.soundVolume(context)) }
        Text("Sound volume (also follows your phone's media volume)", fontSize = 13.sp)
        androidx.compose.material3.Slider(
            value = vol, onValueChange = { vol = it }, valueRange = 0.05f..1f,
            onValueChangeFinished = {
                com.pasha.skincare.DisplayPrefs.setSoundVolume(context, vol)
                com.pasha.skincare.Sounds.volume = vol
                com.pasha.skincare.Sounds.step(context, 0, 5, true) // a sample so you can hear the level
            },
        )
        Text("Notes", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Option(com.pasha.skincare.DisplayPrefs.NOTE_PREVIEW, "Show today's note under the treatment on the Routine screen")
        Text("Widgets", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Option(com.pasha.skincare.DisplayPrefs.WIDGET_ANIM, "Play a short firework animation when the last treatment is done", false)
        Option(com.pasha.skincare.DisplayPrefs.WIDGET_NOTES, "Show the note button on each row", true)
        Option(com.pasha.skincare.DisplayPrefs.WIDGET_DAY, "Show the day of the course", true)
        Option(com.pasha.skincare.DisplayPrefs.WIDGET_COUNT, "Show how many treatments are done", true)
    }
}
