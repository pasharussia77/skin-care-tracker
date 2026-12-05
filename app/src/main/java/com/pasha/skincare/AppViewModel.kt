package com.pasha.skincare

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pasha.skincare.data.AppDb
import com.pasha.skincare.data.Assignment
import com.pasha.skincare.data.BodyPart
import com.pasha.skincare.data.ChangeLog
import com.pasha.skincare.data.Course
import com.pasha.skincare.data.DailyRecord
import com.pasha.skincare.data.Product
import com.pasha.skincare.data.Treatment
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
import java.time.temporal.ChronoUnit

const val MORNING = "MORNING"
const val EVENING = "EVENING"

data class RoutineItem(
    val treatmentId: Long,
    val icon: String,
    val title: String,
    val subtitle: String,
    val done: Boolean,
)

data class RoutineUi(
    val session: String,
    val courseName: String?,
    val courseDay: Int?,
    val courseLength: Int?,
    val items: List<RoutineItem>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDb.get(app).dao()

    // Default active windows (becomes a setting in a later step).
    private val morningStart = LocalTime.of(5, 30)
    private val morningEnd = LocalTime.of(11, 0)
    private val eveningStart = LocalTime.of(15, 0)
    private val eveningEnd = LocalTime.of(23, 0)

    val bodyParts = dao.bodyParts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val products = dao.products().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val treatments = dao.treatments().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val course: StateFlow<Course?> = dao.activeCourse().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val allBodyParts = dao.allBodyParts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val allProducts = dao.allProducts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val allTreatments = dao.allTreatments().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val todayFlow = flow {
        while (true) {
            emit(LocalDate.now().toString())
            delay(30_000)
        }
    }.distinctUntilChanged()

    private val autoSession = flow {
        while (true) {
            emit(autoSessionNow())
            delay(30_000)
        }
    }.distinctUntilChanged()

    private val manualSession = MutableStateFlow<String?>(null)

    private val currentSession = combine(autoSession, manualSession) { auto, manual -> manual ?: auto }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MORNING)

    val routine: StateFlow<RoutineUi> = combine(dao.activeCourse(), currentSession, todayFlow) { c, s, d ->
        Triple(c, s, d)
    }.flatMapLatest { (c, s, d) ->
        if (c == null) {
            flowOf(RoutineUi(s, null, null, null, emptyList()))
        } else {
            combine(
                dao.assignmentsOn(c.id, s, d),
                allTreatments,
                allProducts,
                allBodyParts,
                dao.records(d, s),
            ) { assignments, trs, prs, bps, recs ->
                val items = assignments.mapNotNull { a ->
                    val t = trs.firstOrNull { it.id == a.treatmentId } ?: return@mapNotNull null
                    val product = prs.firstOrNull { it.id == t.productId }
                    val part = bps.firstOrNull { it.id == t.bodyPartId }
                    val done = recs.firstOrNull { it.treatmentId == t.id }?.completed == true
                    RoutineItem(
                        treatmentId = t.id,
                        icon = part?.icon ?: "•",
                        title = t.name?.takeIf { it.isNotBlank() } ?: (product?.name ?: "Treatment"),
                        subtitle = listOfNotNull(part?.name, t.procedure.takeIf { it.isNotBlank() })
                            .joinToString(" · "),
                        done = done,
                    )
                }
                val day = (ChronoUnit.DAYS.between(LocalDate.parse(c.startDate), LocalDate.parse(d)) + 1).toInt()
                RoutineUi(s, c.name, day, c.durationDays, items)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RoutineUi(MORNING, null, null, null, emptyList()))

    init {
        viewModelScope.launch { seed() }
    }

    private fun autoSessionNow(): String {
        val now = LocalTime.now()
        return when {
            !now.isBefore(morningStart) && now.isBefore(morningEnd) -> MORNING
            !now.isBefore(eveningStart) && now.isBefore(eveningEnd) -> EVENING
            now.isBefore(morningStart) -> MORNING
            now.isBefore(eveningStart) -> EVENING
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

    fun switchSession() {
        manualSession.value = if (routine.value.session == MORNING) EVENING else MORNING
    }

    fun toggle(item: RoutineItem) {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            val date = LocalDate.now().toString()
            val session = currentSession.value
            val existing = dao.record(date, session, item.treatmentId)
            val nowDone = existing?.completed != true
            val t = dao.treatmentById(item.treatmentId) ?: return@launch
            val product = dao.productById(t.productId)
            val part = dao.bodyPartById(t.bodyPartId)
            dao.upsertRecord(
                DailyRecord(
                    id = existing?.id ?: 0,
                    courseId = c.id,
                    date = date,
                    session = session,
                    treatmentId = t.id,
                    completed = nowDone,
                    completedAt = if (nowDone) System.currentTimeMillis() else null,
                    bodyPartName = part?.name ?: "",
                    bodyPartIcon = part?.icon ?: "",
                    productName = product?.name ?: "",
                    procedure = t.procedure,
                    treatmentName = t.name,
                ),
            )
        }
    }

    // ---- Libraries ----

    fun addBodyPart(name: String, icon: String) {
        viewModelScope.launch {
            dao.insertBodyPart(BodyPart(name = name.trim(), icon = icon.ifBlank { "•" }, sortOrder = bodyParts.value.size))
            log("Added body part: ${name.trim()}")
        }
    }

    fun addProduct(name: String, description: String) {
        viewModelScope.launch {
            dao.insertProduct(Product(name = name.trim(), description = description.trim().ifBlank { null }))
            log("Added medicine/product: ${name.trim()}")
        }
    }

    fun updateProduct(p: Product, name: String, description: String) {
        viewModelScope.launch {
            dao.updateProduct(p.copy(name = name.trim(), description = description.trim().ifBlank { null }))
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

    // ---- Course ----

    fun saveCourse(name: String, startDate: String, durationDays: Int) {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            dao.updateCourse(c.copy(name = name.trim(), startDate = startDate, durationDays = durationDays))
            log("Course changed: ${name.trim()}, start $startDate, $durationDays days")
        }
    }

    // ---- Routines ----

    /** Sets the full ordered list of treatments for a session, starting today. History stays intact. */
    fun setRoutine(session: String, orderedTreatmentIds: List<Long>) {
        viewModelScope.launch {
            val c = dao.activeCourseOnce() ?: return@launch
            val today = LocalDate.now()
            val current = dao.assignmentsOnOnce(c.id, session, today.toString())
            val label = if (session == MORNING) "Morning" else "Evening"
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
                        ),
                    )
                    log("$label routine: added treatment #$tid")
                }
            }
        }
    }

    /** Treatment ids currently in a session, in order (for the routine editor). */
    suspend fun routineIds(session: String): List<Long> {
        val c = dao.activeCourseOnce() ?: return emptyList()
        return dao.assignmentsOnOnce(c.id, session, LocalDate.now().toString()).map { it.treatmentId }
    }

    private suspend fun log(text: String) {
        dao.insertLog(ChangeLog(at = System.currentTimeMillis(), text = text))
    }
}
