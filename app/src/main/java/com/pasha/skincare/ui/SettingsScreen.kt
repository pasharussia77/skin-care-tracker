package com.pasha.skincare.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.pasha.skincare.AppLog
import com.pasha.skincare.DiagnosticReport
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pasha.skincare.AppViewModel
import com.pasha.skincare.EVENING
import com.pasha.skincare.MORNING
import com.pasha.skincare.data.BodyPart
import com.pasha.skincare.data.Product
import com.pasha.skincare.data.Treatment
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: AppViewModel) {
    var screen by rememberSaveable { mutableStateOf("home") }
    BackHandler(enabled = screen != "home") { screen = "home" }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        when (screen) {
            "home" -> SettingsHome { screen = it }
            "bodyparts" -> BodyPartsScreen(vm) { screen = "home" }
            "products" -> ProductsScreen(vm) { screen = "home" }
            "treatments" -> TreatmentsScreen(vm) { screen = "home" }
            "course" -> CourseScreen(vm) { screen = "home" }
            "morning" -> RoutineEditor(vm, MORNING) { screen = "home" }
            "evening" -> RoutineEditor(vm, EVENING) { screen = "home" }
            "diagnostics" -> DiagnosticsScreen(vm) { screen = "home" }
        }
    }
}

@Composable
private fun SettingsHome(open: (String) -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Treatment management", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        listOf(
            "bodyparts" to "Body Parts Library",
            "products" to "Medicine and Products Library",
            "treatments" to "Treatments Library",
            "course" to "Current Course",
            "morning" to "Morning Routine",
            "evening" to "Evening Routine",
            "diagnostics" to "Diagnostic report",
        ).forEach { (key, label) ->
            Card(Modifier.fillMaxWidth().clickable { open(key) }) {
                Text(label, Modifier.padding(16.dp), fontSize = 16.sp)
            }
        }
        Text(
            "Application preferences, notifications, backup and export come in later steps.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Header(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
private fun <T> Picker(label: String, items: List<T>, selected: T?, text: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (selected == null) label else "$label: ${text(selected)}")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach {
                DropdownMenuItem(text = { Text(text(it)) }, onClick = { onSelect(it); open = false })
            }
        }
    }
}

// ---- Body parts ----

@Composable
private fun BodyPartsScreen(vm: AppViewModel, back: () -> Unit) {
    val parts by vm.bodyParts.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    Header("Body Parts", back) { TextButton(onClick = { adding = true }) { Text("+ Add") } }
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        items(parts, key = { it.id }) { p: BodyPart ->
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.icon, fontSize = 24.sp, modifier = Modifier.padding(end = 12.dp))
                Text(p.name, fontSize = 16.sp)
            }
            HorizontalDivider()
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var icon by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New body part") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(icon, { icon = it }, label = { Text("Icon (one emoji)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = { vm.addBodyPart(name, icon); adding = false },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

// ---- Products ----

@Composable
private fun ProductsScreen(vm: AppViewModel, back: () -> Unit) {
    val products by vm.products.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Product?>(null) }
    var adding by remember { mutableStateOf(false) }
    Header("Medicines and Products", back) { TextButton(onClick = { adding = true }) { Text("+ Add") } }
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        items(products, key = { it.id }) { p: Product ->
            Column(Modifier.fillMaxWidth().clickable { editing = p }.padding(vertical = 12.dp)) {
                Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                if (!p.description.isNullOrBlank()) Text(p.description, fontSize = 13.sp)
            }
            HorizontalDivider()
        }
    }
    if (adding || editing != null) {
        val current = editing
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var desc by remember(current) { mutableStateOf(current?.description ?: "") }
        val close = { adding = false; editing = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(if (current == null) "New medicine or product" else "Edit medicine or product") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description (optional)") })
                    Text("Photos come in a later step.", fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        if (current == null) vm.addProduct(name, desc) else vm.updateProduct(current, name, desc)
                        close()
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        )
    }
}

// ---- Treatments ----

@Composable
private fun TreatmentsScreen(vm: AppViewModel, back: () -> Unit) {
    val treatments by vm.treatments.collectAsStateWithLifecycle()
    val parts by vm.bodyParts.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Treatment?>(null) }
    var adding by remember { mutableStateOf(false) }
    Header("Treatments", back) { TextButton(onClick = { adding = true }) { Text("+ Add") } }
    if (parts.isEmpty() || products.isEmpty()) {
        Text(
            "Add at least one medicine or product first.",
            Modifier.padding(16.dp),
        )
    }
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        items(treatments, key = { it.id }) { t: Treatment ->
            val part = parts.firstOrNull { it.id == t.bodyPartId }
            val product = products.firstOrNull { it.id == t.productId }
            Column(Modifier.fillMaxWidth().clickable { editing = t }.padding(vertical = 12.dp)) {
                Text(
                    t.name?.takeIf { it.isNotBlank() } ?: (product?.name ?: "?"),
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                )
                Text("${part?.icon ?: ""} ${part?.name ?: "?"} · ${product?.name ?: "?"}", fontSize = 13.sp)
                if (t.procedure.isNotBlank()) Text(t.procedure, fontSize = 13.sp)
            }
            HorizontalDivider()
        }
    }
    if ((adding || editing != null) && parts.isNotEmpty() && products.isNotEmpty()) {
        val current = editing
        var part by remember(current) { mutableStateOf(parts.firstOrNull { it.id == current?.bodyPartId }) }
        var product by remember(current) { mutableStateOf(products.firstOrNull { it.id == current?.productId }) }
        var procedure by remember(current) { mutableStateOf(current?.procedure ?: "") }
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        val close = { adding = false; editing = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(if (current == null) "New treatment" else "Edit treatment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Picker("Body part", parts, part, { "${it.icon} ${it.name}" }) { part = it }
                    Picker("Medicine / product", products, product, { it.name }) { product = it }
                    OutlinedTextField(procedure, { procedure = it }, label = { Text("How to apply") })
                    OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = part != null && product != null,
                    onClick = {
                        val b = part!!.id
                        val p = product!!.id
                        if (current == null) vm.addTreatment(b, p, procedure, name)
                        else vm.updateTreatment(current, b, p, procedure, name)
                        close()
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        )
    }
}

// ---- Course ----

@Composable
private fun CourseScreen(vm: AppViewModel, back: () -> Unit) {
    val course by vm.course.collectAsStateWithLifecycle()
    Header("Current Course", back)
    val c = course ?: return
    var name by remember(c.id) { mutableStateOf(c.name) }
    var start by remember(c.id) { mutableStateOf(c.startDate) }
    var days by remember(c.id) { mutableStateOf(c.durationDays.toString()) }
    val startOk = runCatching { LocalDate.parse(start) }.isSuccess
    val daysOk = days.toIntOrNull()?.let { it in 1..3650 } == true
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("Course name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            start, { start = it }, label = { Text("Start date (yyyy-mm-dd)") },
            singleLine = true, isError = !startOk, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            days, { days = it }, label = { Text("Duration in days") },
            singleLine = true, isError = !daysOk, modifier = Modifier.fillMaxWidth(),
        )
        if (startOk && daysOk) {
            val end = LocalDate.parse(start).plusDays(days.toLong() - 1)
            Text("Expected last day: $end")
        }
        Button(
            enabled = name.isNotBlank() && startOk && daysOk,
            onClick = { vm.saveCourse(name, start, days.toInt()); back() },
        ) { Text("Save") }
    }
}

// ---- Routine editor ----

@Composable
private fun ColumnScope.RoutineEditor(vm: AppViewModel, session: String, back: () -> Unit) {
    val treatments by vm.treatments.collectAsStateWithLifecycle()
    val parts by vm.bodyParts.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val selected = remember { mutableStateListOf<Long>() }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(session) {
        selected.clear()
        selected.addAll(vm.routineIds(session))
        loaded = true
    }
    fun label(id: Long): String {
        val t = treatments.firstOrNull { it.id == id } ?: return "(removed treatment)"
        val part = parts.firstOrNull { it.id == t.bodyPartId }
        val product = products.firstOrNull { it.id == t.productId }
        return "${part?.icon ?: ""} ${t.name?.takeIf { it.isNotBlank() } ?: product?.name ?: "?"} · ${part?.name ?: ""}"
    }
    Header(if (session == MORNING) "Morning Routine" else "Evening Routine", back)
    if (!loaded) return
    LazyColumn(Modifier.padding(horizontal = 16.dp).weight(1f)) {
        item { Text("In this routine (changes start today)", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 8.dp)) }
        if (selected.isEmpty()) item { Text("Nothing yet. Add treatments from the list below.", fontSize = 13.sp) }
        items(selected.toList(), key = { "in$it" }) { id ->
            val index = selected.indexOf(id)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label(id), Modifier.weight(1f))
                IconButton(enabled = index > 0, onClick = {
                    selected.removeAt(index); selected.add(index - 1, id)
                }) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Up") }
                IconButton(enabled = index < selected.size - 1, onClick = {
                    selected.removeAt(index); selected.add(index + 1, id)
                }) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Down") }
                IconButton(onClick = { selected.remove(id) }) { Icon(Icons.Default.Close, contentDescription = "Remove") }
            }
            HorizontalDivider()
        }
        item { Text("Available treatments", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)) }
        val available = treatments.filter { it.id !in selected }
        if (available.isEmpty()) item { Text("No other treatments. Create more in the Treatments Library.", fontSize = 13.sp) }
        items(available, key = { "av${it.id}" }) { t ->
            Row(
                Modifier.fillMaxWidth().clickable { selected.add(t.id) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("+  ${label(t.id)}")
            }
            HorizontalDivider()
        }
    }
    Button(
        onClick = { vm.setRoutine(session, selected.toList()); back() },
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) { Text("Save routine") }
}

// ---- Diagnostic report ----

@Composable
private fun DiagnosticsScreen(vm: AppViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Header("Diagnostic report", back)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Creates a text file that describes what the app is doing inside: version, phone, data counts, " +
                "widgets, recent changes, and any errors or crashes. Send the file to Claude in the chat so " +
                "problems can be found. It does not include photos.",
            fontSize = 14.sp,
        )
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        DiagnosticReport.share(context, vm.buildReport())
                        status = "Report created. Choose where to send or save it."
                    } catch (e: Exception) {
                        AppLog.e("Report", "Could not create report", e)
                        status = "Could not create the report: ${e.message}"
                    }
                    busy = false
                }
            },
        ) { Text("Create and share report") }
        OutlinedButton(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        val name = DiagnosticReport.saveToDownloads(context, vm.buildReport())
                        status = if (name != null) "Saved to Downloads as $name" else "Saving to Downloads needs Android 10 or newer. Use the share button."
                    } catch (e: Exception) {
                        AppLog.e("Report", "Could not save report", e)
                        status = "Could not save the report: ${e.message}"
                    }
                    busy = false
                }
            },
        ) { Text("Save to Downloads") }
        if (status.isNotEmpty()) Text(status, fontSize = 13.sp)
    }
}
