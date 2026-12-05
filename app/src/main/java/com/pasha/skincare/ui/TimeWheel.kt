package com.pasha.skincare.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "14:05" becomes "2:05 PM". */
fun prettyTime(hhmm: String): String =
    runCatching { LocalTime.parse(hhmm).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)) }.getOrDefault(hhmm)

/** A scrolling wheel: the number in the middle row is the chosen one. Hours and minutes loop around. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(count: Int, label: (Int) -> String, initial: Int, loop: Boolean, width: Dp, onChange: (Int) -> Unit) {
    val rowH = 48.dp
    val rowPx = with(LocalDensity.current) { rowH.toPx() }
    val total = if (loop) count * 300 else count + 2
    val startFirst = if (loop) count * 150 + initial - 1 else initial
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startFirst)
    val centerIdx by remember {
        derivedStateOf { state.firstVisibleItemIndex + (if (state.firstVisibleItemScrollOffset > rowPx / 2) 1 else 0) + 1 }
    }
    LaunchedEffect(state) {
        snapshotFlow { centerIdx }.collect { c ->
            onChange(if (loop) c % count else (c - 1).coerceIn(0, count - 1))
        }
    }
    Box(Modifier.width(width).height(rowH * 3)) {
        LazyColumn(state = state, flingBehavior = rememberSnapFlingBehavior(state)) {
            items(total) { i ->
                val text = if (loop) label(i % count) else if (i == 0 || i == count + 1) "" else label(i - 1)
                val selected = i == centerIdx
                Box(Modifier.fillMaxWidth().height(rowH), contentAlignment = Alignment.Center) {
                    Text(
                        text,
                        fontSize = if (selected) 28.sp else 20.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Samsung-style time picker: three wheels (hour, minute, AM or PM) behind a highlighted window. */
@Composable
fun TimeWheelDialog(title: String, initial: LocalTime, onConfirm: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    var hour by remember { mutableIntStateOf(if (initial.hour % 12 == 0) 11 else initial.hour % 12 - 1) } // index 0..11 = 1..12
    var minute by remember { mutableIntStateOf(initial.minute) }
    var pm by remember { mutableIntStateOf(if (initial.hour >= 12) 1 else 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                // The highlighted window sits behind the middle row.
                Box(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Wheel(12, { (it + 1).toString() }, hour, true, 70.dp) { hour = it }
                    Text(":", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Wheel(60, { "%02d".format(it) }, minute, true, 70.dp) { minute = it }
                    Wheel(2, { if (it == 0) "AM" else "PM" }, pm, false, 76.dp) { pm = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(((hour + 1) % 12) + if (pm == 1) 12 else 0, minute)) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
