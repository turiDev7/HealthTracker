package dev.turidev.healthtracker

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

data class BackupData(
    val weights: List<Weight>, val supplements: List<Supplement>, val groups: List<DoseGroup>,
    val schedules: List<Schedule>, val doses: List<Dose>, val activities: List<ActivityDay>,
    val preferences: List<Preference>
)

object BackupCodec {
    private fun array(values: List<JSONObject>) = JSONArray().also { a -> values.forEach { a.put(it) } }
    private fun obj(vararg pairs: Pair<String, Any?>) = JSONObject().also { o ->
        pairs.forEach { (key, value) -> o.put(key, value ?: JSONObject.NULL) }
    }
    fun encode(b: BackupData): String = obj(
        "version" to 1,
        "weights" to array(b.weights.map { obj("day" to it.day, "grams" to it.grams) }),
        "supplements" to array(b.supplements.map { obj("id" to it.id, "name" to it.name) }),
        "groups" to array(b.groups.map { obj("name" to it.name) }),
        "schedules" to array(b.schedules.map { obj("id" to it.id, "supplementId" to it.supplementId,
            "name" to it.name, "group" to it.groupName, "time" to it.time, "start" to it.start, "end" to it.endExclusive) }),
        "doses" to array(b.doses.map { obj("key" to it.key, "day" to it.day, "scheduleId" to it.scheduleId,
            "name" to it.name, "group" to it.groupName, "time" to it.time, "taken" to it.taken, "takenAt" to it.takenAt) }),
        "activities" to array(b.activities.map { obj("day" to it.day, "goal" to it.goalMeters, "meters" to it.meters) }),
        "preferences" to array(b.preferences.map { obj("key" to it.key, "value" to it.value) })
    ).toString()
    fun decode(text: String): BackupData {
        val root = JSONObject(text)
        require(root.getInt("version") == 1) { "Versión de copia incompatible" }
        fun <T> read(name: String, parse: (JSONObject) -> T): List<T> {
            val a = root.getJSONArray(name)
            return (0 until a.length()).map { parse(a.getJSONObject(it)) }
        }
        fun date(s: String) = LocalDate.parse(s).toString()
        fun time(s: String) = LocalTime.parse(s).toString().let { LocalTime.parse(s).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) }
        fun JSONObject.optionalString(k: String) = if (isNull(k)) null else getString(k)
        fun JSONObject.optionalLong(k: String) = if (isNull(k)) null else getLong(k).also { require(it >= 0) }
        return BackupData(
            read("weights") { Weight(date(it.getString("day")), it.getLong("grams").also { n -> require(n in 1..999999) }) },
            read("supplements") { Supplement(it.getLong("id"), it.getString("name")) },
            read("groups") { DoseGroup(it.getString("name")) },
            read("schedules") { Schedule(it.getLong("id"), it.getLong("supplementId"), it.getString("name"),
                it.getString("group"), time(it.getString("time")), date(it.getString("start")), it.optionalString("end")?.let(::date)) },
            read("doses") { Dose(it.getString("key"), date(it.getString("day")), it.getLong("scheduleId"),
                it.getString("name"), it.getString("group"), time(it.getString("time")), it.getBoolean("taken"), it.optionalString("takenAt")) },
            read("activities") { ActivityDay(date(it.getString("day")), it.optionalLong("goal"), it.optionalLong("meters")) },
            read("preferences") { Preference(it.getString("key"), it.getString("value")) }
        ).also {
            require(it.schedules.all { s -> s.id > 0 && s.supplementId > 0 })
            require(it.doses.all { d -> d.key == d.day + ":" + d.scheduleId })
        }
    }
}
