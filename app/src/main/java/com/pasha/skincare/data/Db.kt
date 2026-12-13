package com.pasha.skincare.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Body parts
    @Query("SELECT * FROM BodyPart WHERE archived = 0 ORDER BY sortOrder, id")
    fun bodyParts(): Flow<List<BodyPart>>

    @Query("SELECT * FROM BodyPart")
    fun allBodyParts(): Flow<List<BodyPart>>

    @Query("SELECT * FROM BodyPart WHERE id = :id")
    suspend fun bodyPartById(id: Long): BodyPart?

    @Query("SELECT COUNT(*) FROM BodyPart")
    suspend fun bodyPartCount(): Int

    @Insert
    suspend fun insertBodyPart(b: BodyPart): Long

    // Products
    @Query("SELECT * FROM Product WHERE archived = 0 ORDER BY name COLLATE NOCASE")
    fun products(): Flow<List<Product>>

    @Query("SELECT * FROM Product")
    fun allProducts(): Flow<List<Product>>

    @Query("SELECT * FROM Product WHERE id = :id")
    suspend fun productById(id: Long): Product?

    @Insert
    suspend fun insertProduct(p: Product): Long

    @Update
    suspend fun updateProduct(p: Product)

    // Treatments
    @Query("SELECT * FROM Treatment WHERE archived = 0 ORDER BY id")
    fun treatments(): Flow<List<Treatment>>

    @Query("SELECT * FROM Treatment")
    fun allTreatments(): Flow<List<Treatment>>

    @Query("SELECT * FROM Treatment WHERE id = :id")
    suspend fun treatmentById(id: Long): Treatment?

    @Insert
    suspend fun insertTreatment(t: Treatment): Long

    @Update
    suspend fun updateTreatment(t: Treatment)

    // Course
    @Query("SELECT * FROM Course WHERE status = 'ACTIVE' ORDER BY id DESC LIMIT 1")
    fun activeCourse(): Flow<Course?>

    @Query("SELECT * FROM Course WHERE status = 'ACTIVE' ORDER BY id DESC LIMIT 1")
    suspend fun activeCourseOnce(): Course?

    @Query("SELECT COUNT(*) FROM Course")
    suspend fun courseCount(): Int

    @Insert
    suspend fun insertCourse(c: Course): Long

    @Update
    suspend fun updateCourse(c: Course)

    // Assignments
    @Query(
        "SELECT * FROM Assignment WHERE courseId = :courseId AND session = :session AND dayType = :dayType " +
            "AND validFrom <= :date AND (validTo IS NULL OR validTo >= :date) ORDER BY position, id"
    )
    fun assignmentsOn(courseId: Long, session: String, date: String, dayType: String): Flow<List<Assignment>>

    @Query(
        "SELECT * FROM Assignment WHERE courseId = :courseId AND session = :session AND dayType = :dayType " +
            "AND validFrom <= :date AND (validTo IS NULL OR validTo >= :date) ORDER BY position, id"
    )
    suspend fun assignmentsOnOnce(courseId: Long, session: String, date: String, dayType: String): List<Assignment>

    @Insert
    suspend fun insertAssignment(a: Assignment): Long

    @Query("UPDATE Assignment SET validTo = :validTo WHERE id = :id")
    suspend fun closeAssignment(id: Long, validTo: String)

    @Query("UPDATE Assignment SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    // Removing (archiving) library items. Past daily records keep their own copies, so history is untouched.
    @Query("UPDATE Product SET archived = 1 WHERE id = :id")
    suspend fun archiveProduct(id: Long)

    @Query("UPDATE Treatment SET archived = 1 WHERE id = :id")
    suspend fun archiveTreatment(id: Long)

    @Query("UPDATE Treatment SET archived = 1 WHERE productId = :productId")
    suspend fun archiveTreatmentsOfProduct(productId: Long)

    @Query("SELECT id FROM Treatment WHERE productId = :productId AND archived = 0")
    suspend fun treatmentIdsOfProduct(productId: Long): List<Long>

    @Query("UPDATE Assignment SET validTo = :validTo WHERE treatmentId = :treatmentId AND (validTo IS NULL OR validTo > :validTo)")
    suspend fun closeAssignmentsOfTreatment(treatmentId: Long, validTo: String)

    // Daily records
    @Query("SELECT * FROM DailyRecord WHERE date = :date AND session = :session")
    fun records(date: String, session: String): Flow<List<DailyRecord>>

    @Query("SELECT * FROM DailyRecord WHERE date = :date AND session = :session AND treatmentId = :treatmentId LIMIT 1")
    suspend fun record(date: String, session: String, treatmentId: Long): DailyRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(r: DailyRecord): Long

    // One-shot reads (used by widgets and the diagnostic report)
    @Query("SELECT * FROM BodyPart")
    suspend fun allBodyPartsOnce(): List<BodyPart>

    @Query("SELECT * FROM Product")
    suspend fun allProductsOnce(): List<Product>

    @Query("SELECT * FROM Treatment")
    suspend fun allTreatmentsOnce(): List<Treatment>

    @Query("SELECT * FROM DailyRecord WHERE date = :date AND session = :session")
    suspend fun recordsOnce(date: String, session: String): List<DailyRecord>

    @Query("SELECT * FROM Assignment ORDER BY id")
    suspend fun allAssignmentsOnce(): List<Assignment>

    @Query("SELECT COUNT(*) FROM Product")
    suspend fun productCount(): Int

    @Query("SELECT COUNT(*) FROM Treatment")
    suspend fun treatmentCount(): Int

    @Query("SELECT COUNT(*) FROM Assignment")
    suspend fun assignmentCount(): Int

    @Query("SELECT COUNT(*) FROM DailyRecord")
    suspend fun recordCount(): Int

    @Query("SELECT * FROM DailyRecord ORDER BY id DESC LIMIT :limit")
    suspend fun recentRecords(limit: Int): List<DailyRecord>

    // Courses (all, history)
    @Query("SELECT * FROM Course ORDER BY id DESC")
    fun allCourses(): Flow<List<Course>>

    @Query("SELECT * FROM Course ORDER BY id")
    suspend fun allCoursesOnce(): List<Course>

    @Query("SELECT * FROM Course WHERE id = :id")
    suspend fun courseById(id: Long): Course?

    @Query("UPDATE Course SET status = 'COMPLETED' WHERE id = :id")
    suspend fun completeCourse(id: Long)

    @Query("SELECT * FROM Assignment WHERE courseId = :courseId ORDER BY id")
    fun assignmentsForCourse(courseId: Long): Flow<List<Assignment>>

    @Query("SELECT * FROM Assignment WHERE courseId = :courseId AND validTo IS NULL ORDER BY session, position, id")
    suspend fun openAssignmentsOfCourse(courseId: Long): List<Assignment>

    @Query("UPDATE Assignment SET validTo = :validTo WHERE courseId = :courseId AND validTo IS NULL")
    suspend fun closeOpenAssignmentsOfCourse(courseId: Long, validTo: String)

    @Query("SELECT * FROM DailyRecord WHERE courseId = :courseId")
    fun recordsForCourse(courseId: Long): Flow<List<DailyRecord>>

    @Query("SELECT * FROM DailyRecord ORDER BY id")
    suspend fun allRecordsOnce(): List<DailyRecord>

    // Notes
    @Query("SELECT * FROM Note ORDER BY date DESC, id DESC")
    fun notes(): Flow<List<Note>>

    @Query("SELECT * FROM Note ORDER BY id")
    suspend fun allNotesOnce(): List<Note>

    @Query("SELECT * FROM Note WHERE date = :date AND session = :session AND treatmentId = :treatmentId LIMIT 1")
    suspend fun noteFor(date: String, session: String, treatmentId: Long): Note?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(n: Note): Long

    @Query("DELETE FROM Note WHERE id = :id")
    suspend fun deleteNote(id: Long)

    // Course pauses
    @Query("SELECT * FROM CoursePause WHERE courseId = :courseId ORDER BY id")
    fun pausesFor(courseId: Long): Flow<List<CoursePause>>

    @Query("SELECT * FROM CoursePause WHERE courseId = :courseId ORDER BY id")
    suspend fun pausesOnce(courseId: Long): List<CoursePause>

    @Query("SELECT * FROM CoursePause ORDER BY id")
    suspend fun allPausesOnce(): List<CoursePause>

    @Insert
    suspend fun insertPause(p: CoursePause): Long

    @Update
    suspend fun updatePause(p: CoursePause)

    @Query("DELETE FROM CoursePause WHERE id = :id")
    suspend fun deletePause(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restorePauses(list: List<CoursePause>)

    @Query("SELECT * FROM Appointment WHERE id = :id")
    suspend fun appointmentById(id: Long): Appointment?

    // Appointments
    @Query("SELECT * FROM Appointment ORDER BY date, time")
    fun appointments(): Flow<List<Appointment>>

    @Query("SELECT * FROM Appointment ORDER BY id")
    suspend fun allAppointmentsOnce(): List<Appointment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppointment(a: Appointment): Long

    @Query("DELETE FROM Appointment WHERE id = :id")
    suspend fun deleteAppointment(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreAppointments(list: List<Appointment>)

    // Backup and restore
    @Query("SELECT * FROM ChangeLog ORDER BY id")
    suspend fun allLogsOnce(): List<ChangeLog>

    @Query("SELECT * FROM ChangeLog ORDER BY id DESC")
    fun allLogs(): Flow<List<ChangeLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreBodyParts(list: List<BodyPart>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreProducts(list: List<Product>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreTreatments(list: List<Treatment>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreCourses(list: List<Course>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreAssignments(list: List<Assignment>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreRecords(list: List<DailyRecord>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreNotes(list: List<Note>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreLogs(list: List<ChangeLog>)

    // Change log
    @Insert
    suspend fun insertLog(l: ChangeLog)

    @Query("SELECT * FROM ChangeLog ORDER BY id DESC LIMIT :limit")
    suspend fun recentLogs(limit: Int): List<ChangeLog>
}

@Database(
    entities = [
        BodyPart::class, Product::class, Treatment::class, Course::class,
        Assignment::class, DailyRecord::class, ChangeLog::class, Note::class, Appointment::class, CoursePause::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile
        private var instance: AppDb? = null

        fun get(context: Context): AppDb =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDb::class.java,
                    "skincare.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { instance = it }
            }
    }
}

/** Version 2 adds the Note table. Nothing else changes, so existing data is kept. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `Note` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`courseId` INTEGER NOT NULL, `date` TEXT NOT NULL, `session` TEXT NOT NULL, " +
                "`treatmentId` INTEGER NOT NULL, `positive` TEXT NOT NULL, `negative` TEXT NOT NULL, " +
                "`side` TEXT NOT NULL, `general` TEXT NOT NULL, `other` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_Note_date_session_treatmentId` ON `Note` (`date`, `session`, `treatmentId`)"
        )
    }
}

/** Version 3 adds the Appointment table. Nothing else changes, so existing data is kept. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `Appointment` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`date` TEXT NOT NULL, `time` TEXT, `title` TEXT NOT NULL, `doctor` TEXT NOT NULL, `notes` TEXT NOT NULL)"
        )
    }
}

/** Version 4 adds the CoursePause table. Nothing else changes, so existing data is kept. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `CoursePause` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`courseId` INTEGER NOT NULL, `fromDate` TEXT NOT NULL, `toDate` TEXT)"
        )
    }
}

/**
 * Version 5 splits every routine into a weekday set and a weekend set. Each existing assignment becomes a weekday one,
 * and an identical weekend copy is added, so nothing looks different until the person edits one of them.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `Assignment` ADD COLUMN `dayType` TEXT NOT NULL DEFAULT 'WEEKDAY'")
        db.execSQL(
            "INSERT INTO `Assignment` (`courseId`, `session`, `treatmentId`, `position`, `validFrom`, `validTo`, `dayType`) " +
                "SELECT `courseId`, `session`, `treatmentId`, `position`, `validFrom`, `validTo`, 'WEEKEND' FROM `Assignment` WHERE `dayType` = 'WEEKDAY'"
        )
    }
}
