package com.pasha.skincare.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pasha.skincare.data.Note

/** The five note categories. They are labels for organizing, not medical classifications. */
enum class NoteCat(val label: String, val color: Color) {
    POSITIVE("Positive effects", Color(0xFF4CAF7D)),
    NEGATIVE("Negative effects", Color(0xFFE5645F)),
    SIDE("Side effects", Color(0xFFF0A04B)),
    GENERAL("General observations", Color(0xFF5E8BD6)),
    OTHER("Other", Color(0xFF9A8FA8)),
}

fun Note.textOf(c: NoteCat): String = when (c) {
    NoteCat.POSITIVE -> positive
    NoteCat.NEGATIVE -> negative
    NoteCat.SIDE -> side
    NoteCat.GENERAL -> general
    NoteCat.OTHER -> other
}

fun Note.filledCats(): List<NoteCat> = NoteCat.values().filter { textOf(it).isNotBlank() }

/** Small colored dots, one per filled category. */
@Composable
fun CatDots(cats: List<NoteCat>, dot: Int = 8) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        cats.forEach { Box(Modifier.size(dot.dp).clip(CircleShape).background(it.color)) }
    }
}

/**
 * Create or edit one note. Five compact fields; tapping one opens a bigger text area and closes the previous one.
 * Only fields with text are kept.
 */
@Composable
fun NoteDialog(
    title: String,
    subtitle: String,
    existing: Note?,
    onSave: (List<String>) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val texts = remember { mutableStateListOf(*NoteCat.values().map { c -> existing?.textOf(c) ?: "" }.toTypedArray()) }
    var open by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (subtitle.isNotBlank()) Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                NoteCat.values().forEachIndexed { i, cat ->
                    val expanded = open == i
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cat.color.copy(alpha = if (expanded) 0.14f else 0.08f)),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { open = if (expanded) null else i }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(cat.color))
                            Text(cat.label, Modifier.padding(start = 10.dp).weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            if (!expanded && texts[i].isNotBlank()) {
                                Text(
                                    texts[i].replace('\n', ' ').take(22) + if (texts[i].length > 22) "…" else "",
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else if (!expanded) {
                                Text("+", fontSize = 18.sp, color = cat.color)
                            }
                        }
                        if (expanded) {
                            OutlinedTextField(
                                value = texts[i],
                                onValueChange = { texts[i] = it },
                                minLines = 4,
                                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                            )
                        }
                    }
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Delete this note") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(texts.toList()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun CatChip(cat: NoteCat, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) cat.color else cat.color.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(cat.label, fontSize = 12.sp, color = if (selected) Color.White else Color(0xFF333333))
    }
}

@Composable
fun Divider() = HorizontalDivider()
