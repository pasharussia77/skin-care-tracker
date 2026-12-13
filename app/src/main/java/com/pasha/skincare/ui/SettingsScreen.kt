package com.pasha.skincare.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.pasha.skincare.Photos
import com.pasha.skincare.StarterMedicines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
            "previous" -> PreviousCoursesScreen(vm) { screen = "home" }
            "windows" -> WindowsScreen { screen = "home" }
            "display" -> DisplayScreen { screen = "home" }
            "notifications" -> NotificationsScreen { screen = "home" }
            "backup" -> BackupScreen { screen = "home" }
            "export" -> ExportScreen { screen = "home" }
            "search" -> SearchScreen(vm) { screen = "home" }
            "changelog" -> ChangeLogScreen(vm) { screen = "home" }
            "update" -> UpdateScreen { screen = "home" }
        }
    }
}

@Composable
private fun SettingsHome(open: (String) -> Unit) {
    @Composable
    fun group(title: String, items: List<Pair<String, String>>) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        items.forEach { (key, label) ->
            Card(Modifier.fillMaxWidth().clickable { open(key) }) {
                Text(label, Modifier.padding(16.dp), fontSize = 16.sp)
            }
        }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        group(
            "Treatment management",
            listOf(
                "bodyparts" to "Body Parts Library",
                "products" to "Medicine and Products Library",
                "treatments" to "Treatments Library",
                "course" to "Current Course",
                "morning" to "Morning Routine",
                "evening" to "Evening Routine",
                "previous" to "Previous Courses",
            ),
        )
        group(
            "Application preferences",
            listOf(
                "windows" to "Active time windows",
                "display" to "Routine display",
                "notifications" to "Notifications",
                "backup" to "Backup and recovery",
                "export" to "Export to PDF",
                "search" to "Search",
                "changelog" to "Treatment change log",
                "update" to "App update",
                "diagnostics" to "Diagnostic report",
            ),
        )
    }
}

@Composable
internal fun Header(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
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
internal fun <T> Picker(
    label: String, items: List<T>, selected: T?, text: (T) -> String,
    leading: (@Composable (T) -> Unit)? = null, onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            if (selected != null && leading != null) { leading(selected); Spacer(Modifier.width(8.dp)) }
            Text(if (selected == null) label else "$label: ${text(selected)}")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach {
                DropdownMenuItem(
                    text = { Text(text(it)) },
                    leadingIcon = if (leading != null) ({ leading(it) }) else null,
                    onClick = { onSelect(it); open = false },
                )
            }
        }
    }
}

@Composable
private fun ConfirmDelete(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DeleteButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) { Text("Delete") }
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
                Box(Modifier.padding(end = 12.dp)) { BodyIcon(p.icon, 36.dp, 24.sp) }
                Text(p.name, fontSize = 16.sp)
            }
            HorizontalDivider()
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var icon by remember { mutableStateOf("") }
        var picture by remember { mutableStateOf<String?>(null) }
        var cropSource by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        val camFile = remember { java.io.File(ctx.cacheDir, "photos/capture.jpg") }
        val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            if (ok) scope.launch { cropSource = withContext(Dispatchers.IO) { Photos.decodeFile(camFile, 1600) } }
        }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) scope.launch { cropSource = withContext(Dispatchers.IO) { Photos.decodeUri(ctx, uri, 1600) } }
        }
        val cancel = {
            picture?.let { Photos.delete(ctx, it) }
            adding = false
        }
        AlertDialog(
            onDismissRequest = cancel,
            title = { Text("New body part") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    Text("Picture", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        picture?.let { PhotoThumb(it, 72.dp) }
                        Column {
                            OutlinedButton(onClick = {
                                camFile.parentFile?.mkdirs()
                                camFile.delete()
                                take.launch(androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", camFile))
                            }) { Text("Take photo") }
                            OutlinedButton(onClick = {
                                pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) { Text("Choose from gallery") }
                            if (picture != null) TextButton(onClick = { picture?.let { Photos.delete(ctx, it) }; picture = null }) { Text("Remove picture") }
                        }
                    }
                    if (picture == null) OutlinedTextField(icon, { icon = it }, label = { Text("or an emoji instead") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = { vm.addBodyPart(name, picture?.let { "photo:$it" } ?: icon); adding = false },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
        )
        cropSource?.let { src ->
            CropDialog(
                source = src,
                onDone = { cropped ->
                    picture?.let { Photos.delete(ctx, it) }
                    picture = Photos.save(ctx, cropped)
                    camFile.delete()
                    cropSource = null
                },
                onCancel = { cropSource = null },
            )
        }
    }
}

// ---- Products ----

@Composable
private fun ProductsScreen(vm: AppViewModel, back: () -> Unit) {
    val products by vm.products.collectAsStateWithLifecycle()
    val allTreatments by vm.treatments.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Product?>(null) }
    var deleting by remember { mutableStateOf<Product?>(null) }
    var adding by remember { mutableStateOf(false) }
    val starterCtx = LocalContext.current
    Header("Medicines and Products", back) { TextButton(onClick = { adding = true }) { Text("+ Add") } }
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        item {
            TextButton(onClick = {
                vm.addStarterMedicines { r ->
                    android.widget.Toast.makeText(
                        starterCtx,
                        when {
                            r.added == 0 && r.updated == 0 -> "All starter medicines are already here"
                            r.updated == 0 -> "Added ${r.added} starter medicine(s)"
                            r.added == 0 -> "Brighter pictures applied to ${r.updated} medicine(s)"
                            else -> "Added ${r.added}, brighter pictures for ${r.updated}"
                        },
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }) { Text("Add the ${StarterMedicines.count} starter medicines (with pictures)") }
            HorizontalDivider()
        }
        items(products, key = { it.id }) { p: Product ->
            Row(Modifier.fillMaxWidth().clickable { editing = p }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                p.photoPath?.let { PhotoThumb(it, 48.dp); Box(Modifier.padding(end = 12.dp)) }
                Column {
                    Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    if (!p.description.isNullOrBlank()) Text(p.description, fontSize = 13.sp)
                }
            }
            HorizontalDivider()
        }
    }
    deleting?.let { p ->
        val n = allTreatments.count { it.productId == p.id }
        ConfirmDelete(
            title = "Delete ${p.name}?",
            message = (if (n > 0) "Its $n treatment(s) will be deleted too. " else "") +
                "They disappear from the lists and from routines starting today. Past days stay in your history.",
            onConfirm = { vm.deleteProduct(p) },
            onDismiss = { deleting = null },
        )
    }
    if (adding || editing != null) {
        val current = editing
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var desc by remember(current) { mutableStateOf(current?.description ?: "") }
        var photo by remember(current) { mutableStateOf(current?.photoPath) }
        var cropSource by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        val camFile = remember { java.io.File(ctx.cacheDir, "photos/capture.jpg") }
        val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            if (ok) scope.launch { cropSource = withContext(Dispatchers.IO) { Photos.decodeFile(camFile, 1600) } }
        }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) scope.launch { cropSource = withContext(Dispatchers.IO) { Photos.decodeUri(ctx, uri, 1600) } }
        }
        val close = { adding = false; editing = null }
        // A picture chosen in this dialog but not saved is thrown away on cancel.
        val cancel = {
            val p = photo
            if (p != null && p != current?.photoPath) Photos.delete(ctx, p)
            close()
        }
        AlertDialog(
            onDismissRequest = cancel,
            title = { Text(if (current == null) "New medicine or product" else "Edit medicine or product") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description (optional)") })
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        photo?.let { PhotoThumb(it, 84.dp) }
                        Column {
                            OutlinedButton(onClick = {
                                camFile.parentFile?.mkdirs()
                                camFile.delete()
                                take.launch(androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", camFile))
                            }) { Text("Take photo") }
                            OutlinedButton(onClick = {
                                pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) { Text("Choose from gallery") }
                            if (photo != null) {
                                TextButton(onClick = {
                                    val p = photo
                                    if (p != null && p != current?.photoPath) Photos.delete(ctx, p)
                                    photo = null
                                }) { Text("Remove photo") }
                            }
                        }
                    }
                    if (current != null) DeleteButton { deleting = current; close() }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        if (current == null) vm.addProduct(name, desc, photo) else vm.updateProduct(current, name, desc, photo)
                        close()
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
        )
        cropSource?.let { src ->
            CropDialog(
                source = src,
                onDone = { cropped ->
                    val old = photo
                    if (old != null && old != current?.photoPath) Photos.delete(ctx, old)
                    photo = Photos.save(ctx, cropped)
                    camFile.delete()
                    cropSource = null
                },
                onCancel = { cropSource = null },
            )
        }
    }
}

// ---- Treatments ----

@Composable
private fun TreatmentsScreen(vm: AppViewModel, back: () -> Unit) {
    val treatments by vm.treatments.collectAsStateWithLifecycle()
    val parts by vm.bodyParts.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Treatment?>(null) }
    var deleting by remember { mutableStateOf<Treatment?>(null) }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BodyIcon(part?.icon ?: "", 22.dp, 13.sp)
                    Text(" ${part?.name ?: "?"} · ${product?.name ?: "?"}", fontSize = 13.sp)
                }
                if (t.procedure.isNotBlank()) Text(t.procedure, fontSize = 13.sp)
            }
            HorizontalDivider()
        }
    }
    deleting?.let { t ->
        ConfirmDelete(
            title = "Delete this treatment?",
            message = "It disappears from the lists and from routines starting today. Past days stay in your history.",
            onConfirm = { vm.deleteTreatment(t) },
            onDismiss = { deleting = null },
        )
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
                    Picker("Body part", parts, part, { it.name }, leading = { BodyIcon(it.icon, 32.dp, 22.sp) }) { part = it }
                    Picker("Medicine / product", products, product, { it.name }, leading = { p ->
                        if (p.photoPath != null) PhotoThumb(p.photoPath, 32.dp) else Spacer(Modifier.size(32.dp))
                    }) { product = it }
                    OutlinedTextField(procedure, { procedure = it }, label = { Text("How to apply") })
                    OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true)
                    if (current != null) DeleteButton { deleting = current; close() }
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
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        HorizontalDivider()
        var extending by remember { mutableStateOf(false) }
        var starting by remember { mutableStateOf(false) }
        if (startOk) {
            val last = LocalDate.parse(c.startDate).plusDays(c.durationDays.toLong() - 1)
            if (LocalDate.now().isAfter(last)) Text("This course has ended. You can extend it or start a new one.", color = MaterialTheme.colorScheme.error)
        }
        OutlinedButton(onClick = { extending = true }) { Text("Extend this course") }
        OutlinedButton(onClick = { starting = true }) { Text("Finish this course and start a new one") }
        HorizontalDivider()
        val pauses by remember(c.id) { vm.pausesForCourse(c.id) }.collectAsStateWithLifecycle(emptyList())
        val pausedNow = pauses.any { it.toDate == null }
        val pausedDays = com.pasha.skincare.CourseMath.pausedDaysThrough(pauses, LocalDate.now().plusYears(50))
        Text("Pausing the course", fontWeight = FontWeight.Bold)
        Text(
            "While paused, nothing is due, reminders stay quiet and widgets show Paused. " +
                "Choose what a pause does to the end date:",
            fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.pauseExtends) Button(onClick = {}) { Text("A: Extend the course") } else OutlinedButton(onClick = { vm.setPauseExtends(true) }) { Text("A: Extend the course") }
            if (!c.pauseExtends) Button(onClick = {}) { Text("B: Fixed end date") } else OutlinedButton(onClick = { vm.setPauseExtends(false) }) { Text("B: Fixed end date") }
        }
        Text(
            if (c.pauseExtends) "A: paused days are not counted. Day numbers stop and the last day moves later."
            else "B: days keep counting and the last day stays where it is. Paused days are simply skipped.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (pausedNow) {
            Button(onClick = { vm.resumeCourse() }) { Text("Resume the course") }
        } else {
            OutlinedButton(onClick = { vm.pauseCourse() }) { Text("Pause the course from today") }
        }
        if (pausedDays > 0) Text("Paused days so far: $pausedDays", fontSize = 12.sp)
        if (extending) {
            var extra by remember { mutableStateOf("7") }
            AlertDialog(
                onDismissRequest = { extending = false },
                title = { Text("Extend course") },
                text = { OutlinedTextField(extra, { extra = it }, label = { Text("Extra days") }, singleLine = true) },
                confirmButton = {
                    TextButton(enabled = extra.toIntOrNull()?.let { it in 1..3650 } == true, onClick = {
                        vm.extendCourse(extra.toInt()); extending = false; back()
                    }) { Text("Extend") }
                },
                dismissButton = { TextButton(onClick = { extending = false }) { Text("Cancel") } },
            )
        }
        if (starting) {
            var newName by remember { mutableStateOf("") }
            var newStart by remember { mutableStateOf(LocalDate.now().toString()) }
            var newDays by remember { mutableStateOf(c.durationDays.toString()) }
            var copy by remember { mutableStateOf(true) }
            val ok = newName.isNotBlank() && runCatching { LocalDate.parse(newStart) }.isSuccess &&
                newDays.toIntOrNull()?.let { it in 1..3650 } == true
            AlertDialog(
                onDismissRequest = { starting = false },
                title = { Text("Start a new course") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("The current course moves to Previous Courses with all its records.", fontSize = 13.sp)
                        OutlinedTextField(newName, { newName = it }, label = { Text("New course name") }, singleLine = true)
                        OutlinedTextField(newStart, { newStart = it }, label = { Text("Start date (yyyy-mm-dd)") }, singleLine = true)
                        OutlinedTextField(newDays, { newDays = it }, label = { Text("Duration in days") }, singleLine = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Keep the current morning and evening routines", Modifier.weight(1f), fontSize = 13.sp)
                            androidx.compose.material3.Switch(checked = copy, onCheckedChange = { copy = it })
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = ok, onClick = {
                        vm.startNewCourse(newName, newStart, newDays.toInt(), copy); starting = false; back()
                    }) { Text("Start") }
                },
                dismissButton = { TextButton(onClick = { starting = false }) { Text("Cancel") } },
            )
        }
    }
}

// ---- Routine editor ----

@Composable
private fun ColumnScope.RoutineEditor(vm: AppViewModel, session: String, back: () -> Unit) {
    val treatments by vm.treatments.collectAsStateWithLifecycle()
    val parts by vm.bodyParts.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val weekdayList = remember { mutableStateListOf<Long>() }
    val weekendList = remember { mutableStateListOf<Long>() }
    var dayType by remember { mutableStateOf(com.pasha.skincare.data.dayTypeOf(java.time.LocalDate.now())) }
    val selected = if (dayType == com.pasha.skincare.data.WEEKEND) weekendList else weekdayList
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(session) {
        weekdayList.clear(); weekendList.clear()
        weekdayList.addAll(vm.routineIds(session, com.pasha.skincare.data.WEEKDAY))
        weekendList.addAll(vm.routineIds(session, com.pasha.skincare.data.WEEKEND))
        loaded = true
    }
    fun label(id: Long): String {
        val t = treatments.firstOrNull { it.id == id } ?: return "(removed treatment)"
        val part = parts.firstOrNull { it.id == t.bodyPartId }
        val product = products.firstOrNull { it.id == t.productId }
        return "${t.name?.takeIf { it.isNotBlank() } ?: product?.name ?: "?"} · ${part?.name ?: ""}"
    }
    fun iconOf(id: Long): String {
        val t = treatments.firstOrNull { it.id == id } ?: return ""
        return parts.firstOrNull { it.id == t.bodyPartId }?.icon ?: ""
    }
    Header(if (session == MORNING) "Morning Routine" else "Evening Routine", back)
    if (!loaded) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            com.pasha.skincare.data.WEEKDAY to "Weekday (Mon to Fri)",
            com.pasha.skincare.data.WEEKEND to "Weekend (Sat, Sun)",
        ).forEach { (type, text) ->
            if (dayType == type) Button(onClick = { }, modifier = Modifier.weight(1f)) { Text(text, fontSize = 13.sp) }
            else OutlinedButton(onClick = { dayType = type }, modifier = Modifier.weight(1f)) { Text(text, fontSize = 13.sp) }
        }
    }
    val haptic = LocalHapticFeedback.current
    val slotPx = with(LocalDensity.current) { 57.dp.toPx() }
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    Column(Modifier.padding(horizontal = 16.dp).weight(1f).verticalScroll(rememberScrollState())) {
        Text("In this routine (changes start today)", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 8.dp))
        if (selected.isEmpty()) {
            Text("Nothing yet. Add treatments from the list below.", fontSize = 13.sp)
        } else {
            Text(
                "Press and hold a treatment, then drag it up or down.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        selected.toList().forEach { id ->
            key(id) {
                val dragging = dragId == id
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(57.dp)
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragY else 0f }
                        .shadow(if (dragging) 6.dp else 0.dp)
                        .background(if (dragging) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .pointerInput(id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragId = id
                                    dragY = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragY += amount.y
                                    val idx = selected.indexOf(id)
                                    if (dragY > slotPx / 2 && idx in 0 until selected.size - 1) {
                                        selected.removeAt(idx); selected.add(idx + 1, id)
                                        dragY -= slotPx
                                    } else if (dragY < -slotPx / 2 && idx > 0) {
                                        selected.removeAt(idx); selected.add(idx - 1, id)
                                        dragY += slotPx
                                    }
                                },
                                onDragEnd = { dragId = null; dragY = 0f },
                                onDragCancel = { dragId = null; dragY = 0f },
                            )
                        },
                ) {
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("☰", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
                        Box(Modifier.padding(end = 10.dp)) { BodyIcon(iconOf(id), 34.dp, 20.sp) }
                        Text(label(id), Modifier.weight(1f))
                        IconButton(onClick = { selected.remove(id) }) { Icon(Icons.Default.Close, contentDescription = "Remove") }
                    }
                    HorizontalDivider()
                }
            }
        }
        Text("Available treatments", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
        val available = treatments.filter { it.id !in selected }
        if (available.isEmpty()) Text("No other treatments. Create more in the Treatments Library.", fontSize = 13.sp)
        available.forEach { t ->
            key("av${t.id}") {
                Row(
                    Modifier.fillMaxWidth().clickable { selected.add(t.id) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("+  ", fontSize = 16.sp)
                    BodyIcon(iconOf(t.id), 28.dp, 18.sp)
                    Text("  ${label(t.id)}")
                }
                HorizontalDivider()
            }
        }
    }
    Button(
        onClick = {
            vm.setRoutine(session, com.pasha.skincare.data.WEEKDAY, weekdayList.toList())
            vm.setRoutine(session, com.pasha.skincare.data.WEEKEND, weekendList.toList())
            back()
        },
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) { Text("Save routine") }
}

// ---- App update ----

@Composable
private fun UpdateScreen(back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<com.pasha.skincare.UpdateInfo?>(null) }
    var downloaded by remember { mutableStateOf<java.io.File?>(null) }
    val installed = remember { com.pasha.skincare.Updater.installedVersion(context) }
    Header("App update", back)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Installed version: $installed", fontSize = 16.sp)
        Button(
            enabled = !busy,
            onClick = {
                busy = true; found = null; downloaded = null; status = "Checking..."
                scope.launch {
                    try {
                        val info = com.pasha.skincare.Updater.check(context)
                        found = info
                        status = if (info == null) "You have the latest version." else "Version ${info.version} is available."
                    } catch (e: Exception) {
                        AppLog.e("Update", "Check failed", e)
                        status = "Could not check: ${e.message}"
                    }
                    busy = false
                }
            },
        ) { Text("Check for updates") }
        val info = found
        if (info != null) {
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val file = downloaded ?: com.pasha.skincare.Updater.download(context, info) { pct ->
                                status = if (pct >= 0) "Downloading... $pct%" else "Downloading..."
                            }.also { downloaded = it }
                            status = if (com.pasha.skincare.Updater.install(context, file)) {
                                "Tap Install on the screen that opened. Your data stays."
                            } else {
                                "Allow this app to install updates on the screen that opened, come back, and tap this button again."
                            }
                        } catch (e: Exception) {
                            AppLog.e("Update", "Download or install failed", e)
                            status = "Could not update: ${e.message}"
                        }
                        busy = false
                    }
                },
            ) { Text("Download and install ${info.version}") }
        }
        if (status.isNotEmpty()) Text(status, fontSize = 14.sp)
    }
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
