package dev.turidev.healthtracker

import android.content.Context
import androidx.room.*
import java.time.LocalDate

@Entity data class Weight(@PrimaryKey val day: String, val grams: Long)
@Entity data class Supplement(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)
@Entity data class DoseGroup(@PrimaryKey val name: String)
@Entity data class Schedule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplementId: Long, val name: String, val groupName: String,
    val time: String, val start: String, val endExclusive: String? = null
)
@Entity(indices = [Index("day")]) data class Dose(
    @PrimaryKey val key: String, val day: String, val scheduleId: Long,
    val name: String, val groupName: String, val time: String,
    val taken: Boolean = false, val takenAt: String? = null
)
@Entity data class ActivityDay(@PrimaryKey val day: String, val goalMeters: Long?, val meters: Long? = null)
@Entity data class Preference(@PrimaryKey val key: String, val value: String)

@Dao interface TrackerDao {
    @Query("SELECT * FROM Weight WHERE day BETWEEN :from AND :to ORDER BY day") suspend fun weights(from: String, to: String): List<Weight>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveWeight(value: Weight)
    @Query("DELETE FROM Weight WHERE day = :day") suspend fun deleteWeight(day: String)
    @Insert suspend fun addSupplement(value: Supplement): Long
    @Query("SELECT * FROM Supplement ORDER BY name") suspend fun supplements(): List<Supplement>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addGroup(value: DoseGroup)
    @Query("SELECT * FROM DoseGroup ORDER BY name") suspend fun groups(): List<DoseGroup>
    @Insert suspend fun addSchedule(value: Schedule): Long
    @Query("SELECT * FROM Schedule WHERE start <= :to AND (endExclusive IS NULL OR endExclusive > :from) ORDER BY time") suspend fun schedules(from: String, to: String): List<Schedule>
    @Query("SELECT * FROM Schedule ORDER BY id") suspend fun allSchedules(): List<Schedule>
    @Query("DELETE FROM DoseGroup WHERE name = :name") suspend fun removeGroup(name: String)
    @Query("UPDATE Schedule SET endExclusive = :day WHERE supplementId = :id AND (endExclusive IS NULL OR endExclusive > :day)") suspend fun closeSchedules(id: Long, day: String)
    @Query("DELETE FROM Schedule WHERE supplementId = :id AND start >= :day") suspend fun deleteFutureSchedules(id: Long, day: String)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDose(value: Dose)
    @Update suspend fun updateDose(value: Dose)
    @Query("SELECT * FROM Dose WHERE day BETWEEN :from AND :to ORDER BY day, time, name") suspend fun doses(from: String, to: String): List<Dose>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertActivity(value: ActivityDay)
    @Update suspend fun updateActivity(value: ActivityDay)
    @Query("SELECT * FROM ActivityDay WHERE day BETWEEN :from AND :to ORDER BY day") suspend fun activities(from: String, to: String): List<ActivityDay>
    @Query("SELECT * FROM Preference") suspend fun preferences(): List<Preference>
    @Query("DELETE FROM Weight") suspend fun clearWeights()
    @Query("DELETE FROM Supplement") suspend fun clearSupplements()
    @Query("DELETE FROM DoseGroup") suspend fun clearGroups()
    @Query("DELETE FROM Schedule") suspend fun clearSchedules()
    @Query("DELETE FROM Dose") suspend fun clearDoses()
    @Query("DELETE FROM ActivityDay") suspend fun clearActivities()
    @Query("DELETE FROM Preference") suspend fun clearPreferences()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putPreference(value: Preference)
    @Query("SELECT value FROM Preference WHERE `key` = :key") suspend fun preference(key: String): String?
}

@Database(entities = [Weight::class, Supplement::class, DoseGroup::class, Schedule::class, Dose::class, ActivityDay::class, Preference::class], version = 1, exportSchema = false)
abstract class TrackerDatabase : RoomDatabase() {
    abstract fun tracker(): TrackerDao
    companion object {
        @Volatile private var instance: TrackerDatabase? = null
        fun get(context: Context): TrackerDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TrackerDatabase::class.java, "healthtracker.db")
                .build().also { instance = it }
        }
    }
}

class TrackerRepository(private val db: TrackerDatabase) {
    private val dao = db.tracker()
    suspend fun backup(): BackupData = db.withTransaction {
        BackupData(dao.weights("0000-01-01", "9999-12-31"), dao.supplements(), dao.groups(),
            dao.allSchedules(), dao.doses("0000-01-01", "9999-12-31"),
            dao.activities("0000-01-01", "9999-12-31"), dao.preferences())
    }
    suspend fun restore(data: BackupData) = db.withTransaction {
        dao.clearDoses(); dao.clearSchedules(); dao.clearSupplements(); dao.clearGroups()
        dao.clearWeights(); dao.clearActivities(); dao.clearPreferences()
        data.weights.forEach { dao.saveWeight(it) }
        data.supplements.forEach { dao.addSupplement(it) }
        data.groups.forEach { dao.addGroup(it) }
        data.schedules.forEach { dao.addSchedule(it) }
        data.doses.forEach { dao.insertDose(it) }
        data.activities.forEach { dao.insertActivity(it) }
        data.preferences.forEach { dao.putPreference(it) }
    }
    suspend fun initialize() = db.withTransaction {
        if (dao.preference("start") == null) dao.putPreference(Preference("start", LocalDate.now().toString()))
    }
    suspend fun prepare(from: LocalDate, to: LocalDate) = db.withTransaction {
        val start = LocalDate.parse(dao.preference("start") ?: LocalDate.now().toString())
        val first = maxOf(from, start)
        val last = minOf(to, LocalDate.now())
        if (first > last) return@withTransaction
        val schedules = dao.schedules(first.toString(), last.toString())
        val configuredGoal = dao.preference("goal")
        val goal = if (configuredGoal == null) 1000L else configuredGoal.toLongOrNull()
        var day = first
        while (day <= last) {
            val date = day.toString()
            dao.insertActivity(ActivityDay(date, goal))
            schedules.filter { it.start <= date && (it.endExclusive == null || date < it.endExclusive) }.forEach {
                dao.insertDose(Dose(date + ":" + it.id, date, it.id, it.name, it.groupName, it.time))
            }
            day = day.plusDays(1)
        }
    }
    suspend fun weights(from: LocalDate, to: LocalDate) = dao.weights(from.toString(), to.toString())
    suspend fun doses(from: LocalDate, to: LocalDate) = dao.doses(from.toString(), to.toString())
    suspend fun activities(from: LocalDate, to: LocalDate) = dao.activities(from.toString(), to.toString())
    suspend fun groups() = dao.groups()
    suspend fun schedules() = dao.allSchedules()
    suspend fun preference(key: String) = dao.preference(key)
    suspend fun putPreference(key: String, value: String) = dao.putPreference(Preference(key, value))
    suspend fun weight(day: LocalDate, grams: Long?) {
        if (grams == null) dao.deleteWeight(day.toString()) else dao.saveWeight(Weight(day.toString(), grams))
    }
    suspend fun activity(day: LocalDate, meters: Long?) = db.withTransaction {
        prepare(day, day)
        val current = dao.activities(day.toString(), day.toString()).firstOrNull()
        if (current != null) dao.updateActivity(current.copy(meters = meters))
        else dao.insertActivity(ActivityDay(day.toString(), null, meters))
    }
    suspend fun take(dose: Dose, taken: Boolean) = dao.updateDose(dose.copy(taken = taken, takenAt = if (taken) java.time.Instant.now().toString() else null))
    suspend fun renameGroup(old: String, new: String?) = db.withTransaction {
        if (new == old) return@withTransaction
        if (new != null) dao.addGroup(DoseGroup(new))
        dao.allSchedules().filter { it.groupName == old && it.endExclusive == null }.forEach {
            change(it, it.name, new ?: "", it.time)
        }
        dao.removeGroup(old)
    }
    suspend fun deletedIds() = dao.preferences().filter { it.key.startsWith("deleted:") }
        .mapNotNull { it.key.removePrefix("deleted:").toLongOrNull() }.toSet()
    suspend fun remove(schedule: Schedule) = db.withTransaction {
        change(schedule, null, "", schedule.time)
        dao.putPreference(Preference("deleted:" + schedule.supplementId, "true"))
    }
    suspend fun group(name: String) = dao.addGroup(DoseGroup(name))
    suspend fun add(name: String, group: String, time: String) = db.withTransaction {
        val id = dao.addSupplement(Supplement(name = name))
        if (group.isNotBlank()) dao.addGroup(DoseGroup(group))
        dao.addSchedule(Schedule(supplementId = id, name = name, groupName = group, time = time, start = LocalDate.now().toString()))
    }
    suspend fun change(schedule: Schedule, name: String?, group: String, time: String) = db.withTransaction {
        val next = LocalDate.now().plusDays(1).toString()
        dao.deleteFutureSchedules(schedule.supplementId, next)
        dao.closeSchedules(schedule.supplementId, next)
        if (name != null) {
            if (group.isNotBlank()) dao.addGroup(DoseGroup(group))
            dao.addSchedule(Schedule(supplementId = schedule.supplementId, name = name, groupName = group, time = time, start = next))
        }
    }
    suspend fun goal(meters: Long?) = db.withTransaction {
        val start = LocalDate.parse(dao.preference("start") ?: LocalDate.now().toString())
        prepare(start, LocalDate.now())
        dao.putPreference(Preference("goal", meters?.toString() ?: ""))
        val today = LocalDate.now()
        prepare(today, today)
        dao.activities(today.toString(), today.toString()).firstOrNull()?.let { dao.updateActivity(it.copy(goalMeters = meters)) }
    }
}




