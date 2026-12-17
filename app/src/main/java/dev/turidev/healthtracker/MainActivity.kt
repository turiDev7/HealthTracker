package dev.turidev.healthtracker

import android.Manifest
import android.app.DatePickerDialog
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val model by viewModels<TrackerModel>()
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { model.export(it) } }
    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { model.readBackup(it) } }
    override fun onResume() { super.onResume(); model.reschedule() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model.reschedule()
        setContent {
            MaterialTheme {
                var tab by remember { mutableIntStateOf(0) }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        TabRow(selectedTabIndex = tab) {
                            listOf("Diario", "Progreso", "Ajustes").forEachIndexed { index, label ->
                                Tab(selected = tab == index, onClick = { tab = index; model.refresh() }, text = { Text(label) })
                            }
                        }
                        when (tab) {
                            0 -> Daily(model) { date ->
                                DatePickerDialog(this@MainActivity, { _, y, m, d -> model.selectDate(LocalDate.of(y, m + 1, d)) },
                                    date.year, date.monthValue - 1, date.dayOfMonth).show()
                            }
                            1 -> Progress(model)
                            2 -> Settings(model,
                                requestNotifications = { if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                exactAlarms = {
                                    if (Build.VERSION.SDK_INT >= 31) {
                                        val intent = android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            android.net.Uri.parse("package:" + packageName))
                                        runCatching { startActivity(intent) }
                                    }
                                },
                                export = { exportFile.launch("healthtracker-backup.json") },
                                importBackup = { importFile.launch(arrayOf("application/json", "text/plain")) })
                        }
                        model.pendingBackup?.let {
                            AlertDialog(onDismissRequest = { model.cancelRestore() }, title = { Text("Restaurar copia") },
                                text = { Text("Se sustituirán todos los datos actuales por los de la copia.") },
                                confirmButton = { TextButtonLike("Restaurar") { model.restore() } },
                                dismissButton = { TextButtonLike("Cancelar") { model.cancelRestore() } })
                        }
                        model.data.error?.let { error ->
                            AlertDialog(onDismissRequest = { model.clearError() }, title = { Text("Error") },
                                text = { Text(error) }, confirmButton = { TextButtonLike("Cerrar") { model.clearError() } })
                        }
                    }
                }
            }
        }
    }
}

private fun format(value: Double): String = String.format(Locale.getDefault(), "%.2f", value).trimEnd('0').trimEnd(',', '.')
private fun number(value: String): Double? = value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
private fun dateLabel(day: LocalDate) = day.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale("es")))
@Composable private fun TextButtonLike(text: String, click: () -> Unit) { TextButton(onClick = click) { Text(text) } }
@Composable internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}
@Composable internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
}
@Composable private fun InputDialog(title: String, initial: String, numeric: Boolean = false, onClose: () -> Unit, save: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    val valid = !numeric || number(value) != null
    AlertDialog(onDismissRequest = onClose, title = { Text(title) },
        text = { OutlinedTextField(value, { value = it }, singleLine = true, label = { Text("Valor") }) },
        confirmButton = { TextButton(onClick = { save(value.trim()); onClose() }, enabled = valid) { Text("Guardar") } },
        dismissButton = { TextButtonLike("Cancelar", onClose) })
}

@Composable private fun Daily(model: TrackerModel, pick: (LocalDate) -> Unit) {
    val data = model.data
    val day = model.date
    var dialog by remember { mutableStateOf("") }
    val weight = data.weights.find { it.day == day.toString() }
    val activity = data.activities.find { it.day == day.toString() }
    val doses = data.doses.filter { it.day == day.toString() }
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButtonLike("‹") { model.selectDate(day.minusDays(1)) }
            TextButtonLike(dateLabel(day)) { pick(day) }
            TextButton(onClick = { model.selectDate(day.plusDays(1)) }, enabled = day < LocalDate.now()) { Text("›") }
        }
        Panel {
            Text("Peso", style = MaterialTheme.typography.titleLarge)
            Text(weight?.let { format(it.grams / 1000.0) + " kg" } ?: "Sin registro")
            TextButtonLike("Registrar o editar") { dialog = "weight" }
            if (weight != null) TextButtonLike("Borrar registro") { model.weight(day, null) }
        }
        Panel {
            Text(data.activityName, style = MaterialTheme.typography.titleLarge)
            Text(activity?.meters?.let { format(it / 1000.0) + " km" } ?: "Sin registro")
            Text(activity?.goalMeters?.let { "Objetivo: " + format(it / 1000.0) + " km · " +
                if ((activity.meters ?: 0) >= it) "Cumplido" else "Sin cumplir" } ?: "Sin objetivo")
            TextButtonLike("Registrar o editar") { dialog = "activity" }
            if (activity?.meters != null) TextButtonLike("Borrar registro") { model.activity(day, null) }
        }
        Panel {
            Text("Suplementación", style = MaterialTheme.typography.titleLarge)
            if (doses.isEmpty()) Text("No hay tomas programadas para esta fecha.")
            doses.groupBy { it.groupName to it.time }.forEach { (group, items) ->
                Text((group.first.ifBlank { "Individual" }) + " · " + group.second, style = MaterialTheme.typography.titleMedium)
                items.forEach { dose ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = dose.taken, onCheckedChange = { model.take(dose, it) })
                        Text(dose.name + if (!dose.taken && day < LocalDate.now()) " · Olvidada" else "")
                    }
                }
                if (items.any { !it.taken }) TextButtonLike("Marcar grupo") { model.takeGroup(items.filter { !it.taken }) }
            }
        }
    }
    when (dialog) {
        "weight" -> InputDialog("Peso en kg", weight?.let { format(it.grams / 1000.0) } ?: "", true, { dialog = "" }) {
            number(it)?.takeIf { n -> n > 0 && n < 1000 }?.let { n -> model.weight(day, (n * 1000).toLong()) }
        }
        "activity" -> InputDialog("Distancia en km", activity?.meters?.let { format(it / 1000.0) } ?: "", true, { dialog = "" }) {
            number(it)?.takeIf { n -> n < 10000 }?.let { n -> model.activity(day, (n * 1000).toLong()) }
        }
    }
}

@Composable private fun Trend(values: List<Double?>, bars: Boolean, label: String) {
    val present = values.filterNotNull()
    if (present.isEmpty()) { Text("Sin datos para el gráfico"); return }
    val low = if (bars) 0.0 else present.minOrNull()!!
    val high = present.maxOrNull()!!
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = label }) {
        val width = size.width
        val height = size.height - 12f
        val step = width / maxOf(1, values.size)
        fun y(n: Double) = height - ((n - low) / maxOf(0.001, high - low) * (height - 12f)).toFloat()
        drawLine(Color.Gray, Offset(0f, height), Offset(width, height), 1f)
        var previous: Offset? = null
        values.forEachIndexed { index, value ->
            if (value == null) { previous = null } else {
                val point = Offset(step * (index + 0.5f), y(value))
                if (bars) drawRect(color, Offset(point.x - step * .35f, point.y), Size(step * .7f, maxOf(1f, height - point.y)))
                else {
                    previous?.let { drawLine(color, it, point, 3f) }
                    drawCircle(color, 4f, point)
                    previous = point
                }
            }
        }
    }
    Text("Escala: " + format(low) + " – " + format(high), style = MaterialTheme.typography.bodySmall)
}

@Composable private fun Progress(model: TrackerModel) {
    val data = model.data
    val end = minOf(data.to, LocalDate.now())
    val days = generateSequence(data.from) { it.plusDays(1) }.takeWhile { it <= end }.toList()
    val weights = days.map { day -> data.weights.find { it.day == day.toString() }?.grams?.div(1000.0) }
    val activity = days.map { day -> data.activities.find { it.day == day.toString() } }
    val doses = data.doses.filter { it.day >= data.from.toString() && it.day <= end.toString() }
    val closed = doses.filter { it.day < LocalDate.now().toString() }
    val activityStats = TrackingMetrics.activity(activity.filterNotNull(), LocalDate.now())
    val doseStats = TrackingMetrics.doses(doses, LocalDate.now())
    val total = activityStats.kilometers
    val measured = weights.filterNotNull()
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButtonLike("Semana") { model.period(false) }
            TextButtonLike("Mes") { model.period(true) }
            Text(if (model.monthly) "· Mes" else "· Semana")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButtonLike("‹") { model.movePeriod(-1) }
            Text(data.from.toString() + " – " + data.to.toString(), Modifier.weight(1f))
            TextButton(onClick = { model.movePeriod(1) }, enabled = data.to < LocalDate.now()) { Text("›") }
        }
        Panel {
            Text("Peso", style = MaterialTheme.typography.titleLarge)
            Text(TrackingMetrics.weightChange(data.weights.filter { it.day >= data.from.toString() && it.day <= end.toString() })?.let { "Cambio: " + format(it) + " kg" } ?: "Se necesitan dos mediciones")
            Trend(weights, false, "Evolución del peso en kg")
        }
        Panel {
            Text(data.activityName, style = MaterialTheme.typography.titleLarge)
            Text("Total: " + format(total) + " km · Media/día: " + format(activityStats.dailyAverage) + " km")
            Text("Cumplidos: " + activityStats.completed + " · Fallados: " + activityStats.missed)
            Text("El día actual puede estar pendiente.")
            Trend(activity.map { it?.meters?.div(1000.0) }, true, "Kilómetros diarios")
        }
        Panel {
            Text("Suplementación", style = MaterialTheme.typography.titleLarge)
            val taken = doseStats.taken
            Text(if (closed.isEmpty()) "Sin tomas de días cerrados" else "Adherencia: " + format(taken * 100.0 / closed.size) + "%")
            Text("Días con olvidos: " + doseStats.missedDays)
            Trend(days.map { day ->
                val expected = closed.filter { it.day == day.toString() }
                if (expected.isEmpty()) null else expected.count { it.taken } * 100.0 / expected.size
            }, true, "Adherencia diaria en porcentaje")
            val scheduleOwners = data.schedules.associate { it.id to it.supplementId }
            doses.groupBy { scheduleOwners[it.scheduleId] ?: -it.scheduleId }.values.forEach { history ->
                val name = history.last().name
                val items = history.filter { it.day < LocalDate.now().toString() }
                Text(name + " · " + items.count { it.taken } + "/" + items.size + " tomas · " +
                    items.filter { !it.taken }.map { it.day }.distinct().size + " días con olvidos")
                Trend(days.map { day ->
                    val planned = items.filter { it.day == day.toString() }
                    if (planned.isEmpty()) null else planned.count { it.taken } * 100.0 / planned.size
                }, true, "Adherencia de " + name)
            }
        }
    }
}








