package com.pasha.skincare

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.lifecycleScope
import com.pasha.skincare.data.AppDb
import com.pasha.skincare.data.Note
import com.pasha.skincare.ui.NoteDialog
import com.pasha.skincare.widget.WidgetUpdater
import kotlinx.coroutines.launch

/** The note screen opened from the note button on a widget row. It floats over the home screen. */
class NoteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = intent.getStringExtra("session") ?: MORNING
        val treatmentId = intent.getLongExtra("treatmentId", -1L)
        val date = intent.getStringExtra("date") ?: java.time.LocalDate.now().toString()
        val dao = AppDb.get(this).dao()
        setContent {
            AppTheme {
                val loaded by produceState<Triple<Note?, String, Long?>?>(null) {
                    val note = dao.noteFor(date, session, treatmentId)
                    val t = dao.treatmentById(treatmentId)
                    val product = t?.let { dao.productById(it.productId) }
                    val part = t?.let { dao.bodyPartById(it.bodyPartId) }
                    val title = t?.name?.takeIf { it.isNotBlank() } ?: product?.name ?: "Treatment"
                    val sub = (if (session == MORNING) "Morning" else "Evening") + " · " + date +
                        (part?.name?.let { " · $it" } ?: "")
                    value = Triple(note, "$title\n$sub", dao.activeCourseOnce()?.id)
                }
                val data = loaded
                if (data != null) {
                    val (existing, titleSub, courseId) = data
                    val parts = titleSub.split("\n")
                    NoteDialog(
                        title = parts[0],
                        subtitle = parts.getOrElse(1) { "" },
                        existing = existing,
                        onSave = { texts ->
                            lifecycleScope.launch {
                                if (courseId != null) NotesRepo.save(dao, courseId, date, session, treatmentId, texts)
                                WidgetUpdater.updateAllNow(applicationContext)
                                finish()
                            }
                        },
                        onDelete = if (existing != null) {
                            {
                                lifecycleScope.launch {
                                    NotesRepo.delete(dao, date, session, treatmentId)
                                    WidgetUpdater.updateAllNow(applicationContext)
                                    finish()
                                }
                            }
                        } else null,
                        onDismiss = { finish() },
                    )
                }
            }
        }
    }
}
