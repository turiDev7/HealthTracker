package dev.turidev.healthtracker

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ScreenData(
    val date: LocalDate = LocalDate.now(), val from: LocalDate = LocalDate.now(),
    val to: LocalDate = LocalDate.now(), val weights: List<Weight> = emptyList(),
    val doses: List<Dose> = emptyList(), val activities: List<ActivityDay> = emptyList(),
    val schedules: List<Schedule> = emptyList(), val groups: List<DoseGroup> = emptyList(),
    val goal: Long? = 1000, val ready: Boolean = false, val error: String? = null, val activityName: String = "Cinta de andar", val deletedIds: Set<Long> = emptySet()
)
class TrackerModel(app: Application) : AndroidViewModel(app) {
    private val repo = TrackerRepository(TrackerDatabase.get(app))
    var data by mutableStateOf(ScreenData())
        private set
    var date by mutableStateOf(LocalDate.now())
        private set
    var anchor by mutableStateOf(LocalDate.now())
        private set
    var monthly by mutableStateOf(false)
        private set
    private var revision = 0
    init { refresh() }
    fun selectDate(value: LocalDate) { date = minOf(value, LocalDate.now()); refresh() }
    fun period(value: Boolean) { monthly = value; anchor = LocalDate.now(); refresh() }
    fun movePeriod(direction: Long) {
        anchor = if (monthly) anchor.plusMonths(direction) else anchor.plusWeeks(direction)
        refresh()
    }
    fun refresh() {
        val token = ++revision
        val selected = date
        val (first, last) = TrackingMetrics.period(anchor, monthly)
        viewModelScope.launch {
            try {
                repo.initialize()
                val start = minOf(first, selected)
                val end = maxOf(last, selected)
                repo.prepare(start, end)
                val result = ScreenData(selected, first, last, repo.weights(start, end),
                    repo.doses(start, end), repo.activities(start, end), repo.schedules(), repo.groups(),
                    repo.preference("goal")?.let { it.toLongOrNull() } ?: if (repo.preference("goal") == null) 1000 else null, true)
                if (token == revision) data = result.copy(activityName = repo.preference("activityName") ?: "Cinta de andar", deletedIds = repo.deletedIds())
            } catch (e: Exception) { if (token == revision) data = data.copy(error = e.message ?: "Error de almacenamiento") }
        }
    }
    private fun edit(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block(); refresh() }
            catch (e: Exception) { data = data.copy(error = e.message ?: "Error al guardar") }
        }
    }
    fun weight(day: LocalDate, grams: Long?) = edit { repo.weight(day, grams) }
    fun activity(day: LocalDate, meters: Long?) = edit { repo.activity(day, meters) }
    fun take(dose: Dose, taken: Boolean) = edit { repo.take(dose, taken) }
    fun takeGroup(doses: List<Dose>) = edit { doses.forEach { repo.take(it, true) } }
    fun add(name: String, group: String, time: String) = edit { repo.add(name, group, time); reschedule() }
    fun change(schedule: Schedule, name: String?, group: String, time: String) = edit { repo.change(schedule, name, group, time); reschedule() }
    fun remove(schedule: Schedule) = edit { repo.remove(schedule); reschedule() }
    fun renameGroup(old: String, new: String?) = edit { repo.renameGroup(old, new); reschedule() }
    fun group(name: String) = edit { repo.group(name) }
    fun goal(meters: Long?) = edit { repo.goal(meters) }
    fun reminder(kind: String, value: String) = edit { repo.putPreference("reminder:" + kind, value); reschedule() }
    fun reschedule() { ReminderScheduler.schedule(getApplication()) }
    var pendingBackup by mutableStateOf<BackupData?>(null)
        private set
    fun activityName(name: String) = edit { repo.putPreference("activityName", name) }
    fun export(uri: android.net.Uri) {
        viewModelScope.launch {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val json = BackupCodec.encode(repo.backup())
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                        ?: error("No se pudo abrir el archivo")
                }
            } catch (e: Exception) { data = data.copy(error = e.message ?: "Error al exportar") }
        }
    }
    fun readBackup(uri: android.net.Uri) {
        viewModelScope.launch {
            try {
                pendingBackup = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val result = StringBuilder()
                        val buffer = CharArray(8192)
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            result.append(buffer, 0, count)
                            require(result.length <= 20_000_000) { "Copia demasiado grande" }
                        }
                        result.toString()
                    } ?: error("No se pudo abrir el archivo")
                    BackupCodec.decode(text)
                }
            } catch (e: Exception) { data = data.copy(error = e.message ?: "Copia inválida") }
        }
    }
    fun cancelRestore() { pendingBackup = null }
    fun restore() {
        val backup = pendingBackup ?: return
        pendingBackup = null
        edit { repo.restore(backup); reschedule() }
    }
    fun clearError() { data = data.copy(error = null) }
}



