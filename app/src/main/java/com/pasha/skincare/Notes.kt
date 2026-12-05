package com.pasha.skincare

import com.pasha.skincare.data.AppDao
import com.pasha.skincare.data.Note

/** Saving notes, shared by the app and the widget note screen. */
object NotesRepo {
    /** texts = positive, negative, side, general, other. Empty fields stay empty; an all-empty note is removed. */
    suspend fun save(dao: AppDao, courseId: Long, date: String, session: String, treatmentId: Long, texts: List<String>) {
        val existing = dao.noteFor(date, session, treatmentId)
        val t = texts.map { it.trim() }
        if (t.all { it.isEmpty() }) {
            if (existing != null) {
                dao.deleteNote(existing.id)
                AppLog.i("Note", "Note removed: $session treatment #$treatmentId on $date")
            }
            return
        }
        dao.upsertNote(
            Note(
                id = existing?.id ?: 0,
                courseId = existing?.courseId ?: courseId,
                date = date, session = session, treatmentId = treatmentId,
                positive = t[0], negative = t[1], side = t[2], general = t[3], other = t[4],
                updatedAt = System.currentTimeMillis(),
            ),
        )
        AppLog.i("Note", "Note saved: $session treatment #$treatmentId on $date")
    }

    suspend fun delete(dao: AppDao, date: String, session: String, treatmentId: Long) {
        dao.noteFor(date, session, treatmentId)?.let { dao.deleteNote(it.id) }
    }
}
