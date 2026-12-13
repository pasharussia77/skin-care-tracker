package com.pasha.skincare.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// ---- Definitions (what things ARE) ----

/** Which of the two routine sets applies on a day: Monday to Friday, or Saturday and Sunday. */
const val WEEKDAY = "WEEKDAY"
const val WEEKEND = "WEEKEND"

fun dayTypeOf(date: java.time.LocalDate): String =
    if (date.dayOfWeek == java.time.DayOfWeek.SATURDAY || date.dayOfWeek == java.time.DayOfWeek.SUNDAY) WEEKEND else WEEKDAY

fun dayTypeOf(date: String): String = dayTypeOf(java.time.LocalDate.parse(date))

@Entity
data class BodyPart(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
)

@Entity
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val photoPath: String? = null,
    val description: String? = null,
    val archived: Boolean = false,
)

@Entity
data class Treatment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bodyPartId: Long,
    val productId: Long,
    val procedure: String,
    val name: String? = null,
    val archived: Boolean = false,
)

@Entity
data class Course(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startDate: String, // ISO yyyy-MM-dd
    val durationDays: Int,
    val pauseExtends: Boolean = true,
    val status: String = "ACTIVE", // ACTIVE or COMPLETED
)

// ---- Routine assignments (WHEN a treatment is scheduled) ----
// validFrom/validTo make assignments time-ranged, so removing a treatment on day 20
// never erases days 1-19.

@Entity
data class Assignment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val session: String, // MORNING or EVENING
    val treatmentId: Long,
    val position: Int,
    val validFrom: String,
    val validTo: String? = null,
    val dayType: String = WEEKDAY,
)

// ---- Daily records (what actually HAPPENED) ----
// Each record keeps its own copy of the names and instructions that applied that day.

@Entity(indices = [Index(value = ["date", "session", "treatmentId"], unique = true)])
data class DailyRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val date: String,
    val session: String,
    val treatmentId: Long,
    val completed: Boolean,
    val completedAt: Long? = null,
    val bodyPartName: String,
    val bodyPartIcon: String,
    val productName: String,
    val procedure: String,
    val treatmentName: String? = null,
)

@Entity
data class ChangeLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val text: String,
)

// ---- Notes (the treatment journal) ----
// One note per treatment per session per day, with five category fields.

@Entity(indices = [Index(value = ["date", "session", "treatmentId"], unique = true)])
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val date: String,
    val session: String,
    val treatmentId: Long,
    val positive: String,
    val negative: String,
    val side: String,
    val general: String,
    val other: String,
    val updatedAt: Long,
) {
    fun isEmpty() = positive.isBlank() && negative.isBlank() && side.isBlank() && general.isBlank() && other.isBlank()
}

// ---- Course pauses (days when the course is on hold) ----
// toDate is the last paused day; null means the course is still paused.

@Entity
data class CoursePause(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val fromDate: String,
    val toDate: String? = null,
)

// ---- Doctor appointments (not tied to a course, so they stay visible against any course) ----

@Entity
data class Appointment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String, // ISO yyyy-MM-dd
    val time: String? = null, // HH:mm, optional
    val title: String,
    val doctor: String = "",
    val notes: String = "",
)
