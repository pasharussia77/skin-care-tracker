package com.pasha.skincare.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pasha.skincare.AppViewModel
import com.pasha.skincare.EVENING
import com.pasha.skincare.data.BodyPart
import com.pasha.skincare.data.Note
import com.pasha.skincare.data.Product
import com.pasha.skincare.data.Treatment
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)

internal fun prettyDate(iso: String): String =
    runCatching { LocalDate.parse(iso).format(dateFmt) }.getOrDefault(iso)

@Composable
fun NotesScreen(vm: AppViewModel) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val treatments by vm.allTreatments.collectAsStateWithLifecycle()
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val parts by vm.allBodyParts.collectAsStateWithLifecycle()
    val courses by vm.allCourses.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    val cats = remember { mutableStateListOf<NoteCat>() }
    var partF by remember { mutableStateOf<BodyPart?>(null) }
    var productF by remember { mutableStateOf<Product?>(null) }
    var treatmentF by remember { mutableStateOf<Treatment?>(null) }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var showFilters by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Note?>(null) }

    fun treatmentTitle(t: Treatment?): String {
        t ?: return "Treatment"
        val p = products.firstOrNull { it.id == t.productId }
        return t.name?.takeIf { it.isNotBlank() } ?: (p?.name ?: "Treatment")
    }

    val rows = notes.filter { n ->
        val t = treatments.firstOrNull { it.id == n.treatmentId }
        val p = products.firstOrNull { it.id == t?.productId }
        val part = parts.firstOrNull { it.id == t?.bodyPartId }
        val text = listOf(n.positive, n.negative, n.side, n.general, n.other, treatmentTitle(t), p?.name ?: "", part?.name ?: "")
            .joinToString("\n").lowercase()
        (query.isBlank() || text.contains(query.trim().lowercase())) &&
            (cats.isEmpty() || cats.any { n.textOf(it).isNotBlank() }) &&
            (partF == null || t?.bodyPartId == partF?.id) &&
            (productF == null || t?.productId == productF?.id) &&
            (treatmentF == null || n.treatmentId == treatmentF?.id) &&
            (from.length != 10 || n.date >= from) &&
            (to.length != 10 || n.date <= to)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp)) {
        Text("Notes", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text("Search notes") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NoteCat.values().forEach { c ->
                CatChip(c, c in cats) { if (c in cats) cats.remove(c) else cats.add(c) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { showFilters = !showFilters }) { Text(if (showFilters) "Hide filters" else "More filters") }
            TextButton(onClick = {
                query = ""; cats.clear(); partF = null; productF = null; treatmentF = null; from = ""; to = ""
            }) { Text("Clear") }
        }
        if (showFilters) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Picker("Body part", parts.filter { !it.archived }, partF, { it.name }) { partF = it }
                Picker("Medicine", products.filter { !it.archived }, productF, { it.name }) { productF = it }
                Picker("Treatment", treatments.filter { !it.archived }, treatmentF, { treatmentTitle(it) }) { treatmentF = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(from, { from = it }, label = { Text("From yyyy-mm-dd") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(to, { to = it }, label = { Text("To yyyy-mm-dd") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        }
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp)) {
                Text(
                    if (notes.isEmpty()) "No notes yet. Tap the pencil next to a treatment, on the Routine screen, a widget, or the Calendar."
                    else "No notes match these filters.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                items(rows, key = { it.id }) { n ->
                    val t = treatments.firstOrNull { it.id == n.treatmentId }
                    val p = products.firstOrNull { it.id == t?.productId }
                    val part = parts.firstOrNull { it.id == t?.bodyPartId }
                    val course = courses.firstOrNull { it.id == n.courseId }
                    val day = course?.let { ChronoUnit.DAYS.between(LocalDate.parse(it.startDate), LocalDate.parse(n.date)) + 1 }
                    Card(Modifier.fillMaxWidth().clickable { editing = n }) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(prettyDate(n.date), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    (if (day != null) "Day $day · " else "") + (if (n.session == EVENING) "Evening" else "Morning"),
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                treatmentTitle(t) + (part?.name?.let { " · $it" } ?: ""),
                                fontSize = 14.sp,
                            )
                            if (p != null) Text(p.name, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            CatDots(n.filledCats(), 10)
                            val first = n.filledCats().firstOrNull()?.let { n.textOf(it) } ?: ""
                            if (first.isNotBlank()) Text(first.replace('\n', ' '), fontSize = 12.sp, maxLines = 2)
                        }
                    }
                }
            }
        }
    }

    editing?.let { n ->
        val t = treatments.firstOrNull { it.id == n.treatmentId }
        NoteDialog(
            title = treatmentTitle(t),
            subtitle = prettyDate(n.date) + " · " + (if (n.session == EVENING) "Evening" else "Morning"),
            existing = n,
            onSave = { texts -> vm.saveNote(n.courseId, n.date, n.session, n.treatmentId, texts); editing = null },
            onDelete = { vm.deleteNote(n.date, n.session, n.treatmentId); editing = null },
            onDismiss = { editing = null },
        )
    }
}
