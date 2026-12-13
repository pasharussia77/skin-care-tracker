package com.pasha.skincare

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pasha.skincare.data.AppDb
import com.pasha.skincare.data.Assignment
import com.pasha.skincare.data.BodyPart
import com.pasha.skincare.data.ChangeLog
import com.pasha.skincare.data.Course
import com.pasha.skincare.data.Product
import com.pasha.skincare.data.Treatment
import com.pasha.skincare.widget.WidgetUpdater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

const val MORNING = "MORNING"
const val EVENING = "EVENING"

data class RoutineItem(
    val treatmentId: Long,
    val icon: String,
    val title: String,
    val subtitle: String,
    val done: Boolean,
    val photo: String? = null,
)

data class RoutineUi(
    val session: String,
    val courseName: String?,
    val courseDay: Int?,
    val courseLength: Int?,
    val items: List<RoutineItem>,
    val paused: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDb.get(app).dao()

    val bodyParts = dao.bodyParts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val products = dao.products().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val treatments = dao.treatments().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val course: StateFlow<Course?> = dao.activeCourse().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val allBodyParts = dao.allBodyParts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allProducts = dao.allProducts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allTreatments = dao.allTreatments().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val notes = dao.notes().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val appointments = dao.appointments().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allCourses = dao.allCourses().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allLogs = dao.allLogs().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun assignmentsForCourse(courseId: Long) = dao.assignmentsForCourse(courseId)
    fun recordsForCourse(courseId: Long) = dao.recordsForCourse(courseId)

    private val todayFlow = flow {
        while (true) {
            emit(LocalDate.now().toString())
            delay(30_000)
        }
    }.distinctUntilChanged()

    /** The routine for one session (morning or evening) for today, kept up to date from the database. */
    private fun routineFlow(session: String): StateFlow<RoutineUi> =
        combine(dao.activeCourse(), todayFlow) { c, d -> c to d }
            .flatMapLatest { (c, d) ->
                if (c == null) {
                    flowOf(RoutineUi(session, null, null, null, emptyList()))
                } else {
                    combine(
                        combine(dao.assignmentsOn(c.id, session, d, com.pasha.skincare.data.dayTypeOf(d)), dao.pausesFor(c.id)) { a, p -> a to p },
                        allTreatments,
                        allProducts,
                        allBodyParts,
                        dao.records(d, session),
                    ) { (assignments, pauses), trs, prs, bps, recs ->
                        RoutineRepo.buildUi(session, c, d, assignments, trs, prs, bps, recs, pauses)
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, RoutineUi(session, null, null, null, emptyList()))

    /** This week (Monday to Sunday) for the active course: how each day went. Days outside the course or paused are NONE. */
    val weekStrip: StateFlow<List<Pair<LocalDate, DayStatus>>> =
        combine(dao.activeCourse(), todayFlow) { c, d -> c to d }
            .flatMapLatest { (c, d) ->
                if (c == null) {
                    flowOf(emptyList())
                } else {
                    combine(dao.assignmentsForCourse(c.id), dao.recordsForCourse(c.id), dao.pausesFor(c.id)) { a, r, p ->
                        val today = LocalDate.parse(d)
                        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
                        val start = LocalDate.parse(c.startDate)
                        val end = CourseMath.endDate(c, p, today)
                        (0..6).map { i ->
                            val day = monday.plusDays(i.toLong())
                            val inCourse = !day.isBefore(start) && !day.isAfter(end)
                            day to if (!inCourse || CourseMath.isPaused(p, day, today)) DayStatus.NONE else History.status(day.toString(), d, a, r)
                        }
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun pausesForCourse(courseId: Long) = dao.pausesFor(courseId)

    val morningRoutine: StateFlow<RoutineUi> = routineFlow(MORNING)
    val eveningRoutine: StateFlow<RoutineUi> = routineFlow(EVENING)

    init {
        viewModelScope.launch { seed() }
    }

    /** The session that is open now, or the next one coming up. */
    fun autoSessionNow(): String {
        val now = LocalTime.now()
        return when {
            ActiveWindows.isActive(MORNING, now) -> MORNING
            ActiveWindows.isActive(EVENING, now) -> EVENING
            now.isBefore(ActiveWindows.start(MORNING)) -> MORNING
            now.isBefore(ActiveWindows.start(EVENING)) -> EVENING
            else -> MORNING // after the evening window: next session is tomorrow morning
        }
    }

    private suspend fun seed() {
        if (dao.bodyPartCount() == 0) {
            dao.insertBodyPart(BodyPart(name = "Eyes", icon = "👁", sortOrder = 0))
            dao.insertBodyPart(BodyPart(name = "Hands", icon = "✋", sortOrder = 1))
            dao.insertBodyPart(BodyPart(name = "Feet", icon = "🦶", sortOrder = 2))
        }
        if (dao.courseCount() == 0) {
            dao.insertCourse(Course(name = "My course", startDate = LocalDate.now().toString(), durationDays = 30))
        }
    }

    fun toggle(session: String, item: RoutineItem) {
        viewModelScope.launch {
            RoutineRepo.toggle(dao, session, item.treatmentId, LocalDate.now().toString())
            refreshWidgets()
        }
    }

    /** Checks or unchecks any day's treatment (used by the calendar to correct history). */
    fun toggleOn(courseId: Long, date: String, session: String, treatmentId: Long) {
        viewModelScope.launch {
            RoutineRepo.toggle(dao, session, treatmentId, date, courseId)
            refreshWidgets()
        }
    }

    fun saveNote(courseId: Long, date: String, session: String, treatmentId: Long, texts: List<String>) {
        viewModelScope.launch {
            NotesRepo.save(dao, courseId, date, session, treatmentId, texts)
            refreshWidgets()
        }
    }

    fun deleteNote(date: String, session: String, treatmentId: Long) {
        viewModelScope.launch {
            NotesRepo.delete(dao, date, session, treatmentId)
            refreshWidgets()
        }
    }

    fun saveAppointment(a: com.pasha.skincare.data.Appointment) {
        viewModelScope.launch {
            dao.upsertAppointment(a)
            Reminders.scheduleNext(getApplication())
            log((if (a.id == 0L) "Added" else "Changed") + " appointment: ${a.title} on ${a.date}")
        }
    }

    fun deleteAppointment(a: com.pasha.skincare.data.Appointment) {
        viewModelScope.launch {
            dao.deleteAppointment(a.id)
            Reminders.scheduleNext(getApplication())
            log("Removed appointment: ${a.title} on ${a.date}")
        }
    }

    private fun refreshWidgets() = WidgetUpdater.updateAll(getApplication())

    suspend fun buildReport(): String = DiagnosticReport.build(getApplication())

    // ---- Libraries ----

    fun addBodyPart(name: String, icon: String) {
        viewModelScope.launch {
            dao.insertBodyPart(BodyPart(name = name.trim(), icon = icon.ifBlank { "•" }, sortOrder = bodyParts.value.size))
            log("Added body part: ${name.trim()}")
        }
    }

    fun addProduct(name: String, description: String, photo: String? = null) {
        viewModelScope.launch {
            dao.insertProduct(Product(name = name.trim(), description = description.trim().ifBlank { null }, photoPath = photo))
            log("Added medicine/product: ${name.trim()}")
        }
    }

    /** Adds the ready-made medicines that are not in the library yet, then reports how many were added. */
    fun addStarterMedicines(onDone: (StarterMedicines.Result) -> Unit) {
        viewModelScope.launch {
            val n = StarterMedicines.addMissing(getApplication(), dao)
            log("Starter medicines: ${n.added} added, ${n.updated} pictures refreshed")
            onDone(n)
        }
    }

    fun updateProduct(p: Product, name: String, description: String, photo: String? = p.photoPath) {
        viewModelScope.launch {
            if (p.photoPath != null && p.photoPath != photo) Photos.delete(getApplication(), p.photoPath)
            dao.updateProduct(p.copy(name = name.trim(), description = description.trim().ifBlank { null }, photoPath = photo))
            log("Edited medicine/product: ${name.trim()}")
        }
    }

    fun addTreatment(bodyPartId: Long, productId: Long, procedure: String, name: String) {
        viewModelScope.launch {
            dao.insertTreatment(
                Treatment(
                    bodyPartId = bodyPartId,
                    productId = productId,
                    procedure = procedure.trim(),
                    name = name.trim().ifBlank { null },
                ),
            )
            log("Added treatment")
        }
    }

    fun updateTreatment(t: Treatment, bodyPartId: Long, productId: Long, procedure: String, name: String) {
        viewModelScope.launch {
            dao.updateTreatment(
                t.copy(
                    bodyPartId = bodyPartId,
                    productId = productId,
                    procedure = procedure.trim(),
                    name = name.trim().ifBlank { null },
                ),
            )
            log("Edited treatment")
        }
    }

    /** Removes a treatment from the lists and from every routine starting today. Past days stay in history. */
    fun deleteTreatment(t: Treatment) {
        viewModelScope.launch {
            val yesterday = LocalDate.now().minusDays(1).toString()
            dao.closeAssignmentsOfTreatment(t.id, yesterday)
            dao.archiveTreatment(t.id)
            log("Deleted treatment #${t.id}")
        }
    }

    /** Removes a medicine/product and its treatments the same way. */
    fun deleteProduct(p: Product) {
        viewModelScope.launch {
            val yesterday = LocalDate.now().minusDays(1).toString()
            val ids = dao.treatmentIdsOfProduct(p.id)
            ids.forEach { dao.closeAssignmentsOfTreatment(it, yesterday) }
            dao.archiveTreatmentsOfProduct(p.id)
            dao.archiveProduct(p.id)
            log("Deleted medicine/product: ${p.name} (and ${ids.size} treatment(s))")
        }
    }

    // ---- Course ----

    fun saveCourse(name: String, startDate: String, durationDays: Int) {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            dao.updateCourse(c.copy(name = name.trim(), startDate = startDate, durationDays = durationDays))
            log("Course changed: ${name.trim()}, start $startDate, $durationDays days")
        }
    }

    fun setPauseExtends(extends: Boolean) {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            dao.updateCourse(c.copy(pauseExtends = extends))
            log(if (extends) "Pause setting: pausing extends the course" else "Pause setting: course keeps its fixed end date")
        }
    }

    fun pauseCourse() {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            if (dao.pausesOnce(c.id).any { it.toDate == null }) return@launch
            dao.insertPause(com.pasha.skincare.data.CoursePause(courseId = c.id, fromDate = LocalDate.now().toString()))
            log("Course paused")
        }
    }

    fun resumeCourse() {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            val open = dao.pausesOnce(c.id).firstOrNull { it.toDate == null } ?: return@launch
            val yesterday = LocalDate.now().minusDays(1)
            if (yesterday.isBefore(LocalDate.parse(open.fromDate))) dao.deletePause(open.id)
            else dao.updatePause(open.copy(toDate = yesterday.toString()))
            log("Course resumed")
        }
    }

    /** Adds days to the active course. */
    fun extendCourse(extraDays: Int) {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            dao.updateCourse(c.copy(durationDays = c.durationDays + extraDays))
            log("Course extended by $extraDays days")
        }
    }

    /** Marks the active course completed (kept in Previous Courses) and starts a new one. */
    fun startNewCourse(name: String, startDate: String, durationDays: Int, copyRoutines: Boolean) {
        viewModelScope.launch {
            val old = dao.activeCourseOnce()
            val open = if (old != null) dao.openAssignmentsOfCourse(old.id) else emptyList()
            if (old != null) {
                val end = LocalDate.parse(old.startDate).plusDays(old.durationDays.toLong() - 1)
                val today = LocalDate.now()
                dao.closeOpenAssignmentsOfCourse(old.id, (if (end.isBefore(today)) end else today).toString())
                dao.completeCourse(old.id)
            }
            val newId = dao.insertCourse(Course(name = name.trim(), startDate = startDate, durationDays = durationDays))
            if (copyRoutines) {
                open.forEach {
                    dao.insertAssignment(
                        Assignment(courseId = newId, session = it.session, treatmentId = it.treatmentId, position = it.position, validFrom = startDate, dayType = it.dayType),
                    )
                }
            }
            log("New course started: ${name.trim()}, start $startDate, $durationDays days" + if (old != null) " (previous course completed)" else "")
        }
    }

    // ---- Routines ----

    /** Sets the full ordered list of treatments for a session, starting today. History stays intact. */
    fun setRoutine(session: String, dayType: String, orderedTreatmentIds: List<Long>) {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            val today = LocalDate.now()
            val current = dao.assignmentsOnOnce(c.id, session, today.toString(), dayType)
            val label = (if (dayType == com.pasha.skincare.data.WEEKEND) "Weekend " else "Weekday ") + (if (session == MORNING) "morning" else "evening")
            current.filter { it.treatmentId !in orderedTreatmentIds }.forEach {
                dao.closeAssignment(it.id, today.minusDays(1).toString())
                log("$label routine: removed treatment #${it.treatmentId}")
            }
            orderedTreatmentIds.forEachIndexed { index, tid ->
                val existing = current.firstOrNull { it.treatmentId == tid }
                if (existing != null) {
                    dao.setPosition(existing.id, index)
                } else {
                    dao.insertAssignment(
                        Assignment(
                            courseId = c.id,
                            session = session,
                            treatmentId = tid,
                            position = index,
                            validFrom = today.toString(),
                            dayType = dayType,
                        ),
                    )
                    log("$label routine: added treatment #$tid")
                }
            }
        }
    }

    /** Treatment ids currently in a session, in order (for the routine editor). */
    suspend fun routineIds(session: String, dayType: String): List<Long> {
        val c = dao.activeCourseOnce() ?: return emptyList()
        return dao.assignmentsOnOnce(c.id, session, LocalDate.now().toString(), dayType).map { it.treatmentId }
    }

    private suspend fun log(text: String) {
        dao.insertLog(ChangeLog(at = System.currentTimeMillis(), text = text))
        AppLog.i("Change", text)
        refreshWidgets()
    }
}
