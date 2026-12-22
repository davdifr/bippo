package app.badgecheck.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.DeleteColumn
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.Origin
import app.badgecheck.domain.WorkMode
import app.badgecheck.domain.Workday
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkdayDao {
    @Query("SELECT * FROM giornate WHERE data = :date")
    fun observe(date: LocalDate): Flow<Workday?>

    @Query("SELECT * FROM giornate WHERE data BETWEEN :from AND :until ORDER BY data")
    fun observe(from: LocalDate, until: LocalDate): Flow<List<Workday>>

    @Query("SELECT * FROM giornate")
    fun all(): Flow<List<Workday>>

    @Query("SELECT * FROM giornate WHERE data = :date")
    suspend fun read(date: LocalDate): Workday?

    @Query("SELECT * FROM giornate WHERE data BETWEEN :from AND :until")
    suspend fun read(from: LocalDate, until: LocalDate): List<Workday>

    @Query("SELECT * FROM giornate WHERE data < :today AND entrata IS NOT NULL AND uscita IS NULL")
    suspend fun leftOpen(today: LocalDate): List<Workday>

    @Upsert
    suspend fun save(workday: Workday)

    @Delete
    suspend fun delete(workday: Workday)
}

class Converters {
    @TypeConverter fun fromDate(value: LocalDate?): String? = value?.toString()
    @TypeConverter fun toDate(value: String?): LocalDate? = value?.let(LocalDate::parse)
    @TypeConverter fun fromTime(value: LocalTime?): String? = value?.toString()
    @TypeConverter fun toTime(value: String?): LocalTime? = value?.let(LocalTime::parse)
    @TypeConverter fun fromDateTime(value: LocalDateTime?): String? = value?.toString()
    @TypeConverter fun toDateTime(value: String?): LocalDateTime? = value?.let(LocalDateTime::parse)
    @TypeConverter fun fromMode(value: WorkMode?): String? = value?.stored
    @TypeConverter fun toMode(value: String?): WorkMode? = value?.let { stored -> WorkMode.entries.first { it.stored == stored } }
    @TypeConverter fun fromOrigin(value: Origin?): String? = value?.stored
    @TypeConverter fun toOrigin(value: String?): Origin? = value?.let { stored -> Origin.entries.first { it.stored == stored } }
}

/** Marks weekends and holidays already on record: they used to be worked out from the settings every time. */
class FillWorkingDays : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        val dates = db.query("SELECT data FROM giornate").use { cursor ->
            buildList { while (cursor.moveToNext()) add(LocalDate.parse(cursor.getString(0))) }
        }
        dates.filterNot(AppSettings()::isWorkingDay).forEach {
            db.execSQL("UPDATE giornate SET lavorativa = 0 WHERE data = ?", arrayOf<Any>("$it"))
        }
    }
}

/** Version 0.7 let you move the clock-out by hand: the column is no longer needed. */
@DeleteColumn(tableName = "giornate", columnName = "variazione")
class DropVariation : AutoMigrationSpec

@Database(
    entities = [Workday::class],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5, spec = DropVariation::class),
        AutoMigration(from = 5, to = 6, spec = FillWorkingDays::class),
    ],
)
@TypeConverters(Converters::class)
abstract class BadgeDatabase : RoomDatabase() {
    abstract fun workdays(): WorkdayDao
}
