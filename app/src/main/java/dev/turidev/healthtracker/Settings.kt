package dev.turidev.healthtracker

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalTime

private fun validTime(value: String) = runCatching { LocalTime.parse(value).toString().length >= 5 && value.matches(Regex("[0-2][0-9]:[0-5][0-9]")) }.getOrDefault(false)

@Composable fun Settings(model: TrackerModel, requestNotifications: () -> Unit, exactAlarms: () -> Unit, export: () -> Unit, importBackup: () -> Unit) {
    var editing by remember { mutableStateOf<Schedule?>(null) }
    var removing by remember { mutableStateOf<Schedule?>(null) }
    var supplementDialog by remember { mutableStateOf(false) }
    var groupDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<String?>(null) }
    var goalDialog by remember { mutableStateOf(false) }
    var activityDialog by remember { mutableStateOf(false) }
    var reminder by remember { mutableStateOf("") }
    Page {
        Panel {
            Text("Suplementos", style = MaterialTheme.typography.titleLarge)
            Text("Los cambios de horario y las bajas se aplican desde mañana.")
            model.data.schedules.filter { it.supplementId !in model.data.deletedIds }.groupBy { it.supplementId }.values.map { it.maxByOrNull { s -> s.id }!! }.forEach { schedule ->
                Text(schedule.name + " · " + schedule.time + " · " + schedule.groupName.ifBlank { "Individual" })
                Row {
                    TextButton(onClick = { editing = schedule; supplementDialog = true }) { Text("Editar") }
                    TextButton(onClick = { removing = schedule }) { Text("Eliminar") }
                    if (schedule.endExclusive == null) {
                        TextButton(onClick = { model.change(schedule, null, "", schedule.time) }) { Text("Desactivar") }
                    } else {
                        TextButton(onClick = { model.change(schedule, schedule.name, schedule.groupName, schedule.time) }) { Text("Activar") }
                    }
                }
            }
            Button(onClick = { editing = null; supplementDialog = true }) { Text("Añadir suplemento") }
        }
        Panel {
            Text("Grupos", style = MaterialTheme.typography.titleLarge)
            if (model.data.groups.isEmpty()) Text("Sin grupos")
            model.data.groups.forEach { group ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(group.name, Modifier.weight(1f))
                    TextButton(onClick = { editingGroup = group.name }) { Text("Editar") }
                    TextButton(onClick = { model.renameGroup(group.name, null) }) { Text("Eliminar") }
                }
            }
            Text("También puedes crear un grupo al añadir un suplemento.")
            TextButton(onClick = { groupDialog = true }) { Text("Crear grupo") }
        }
        Panel {
            Text("Actividad diaria", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { activityDialog = true }) { Text("Editar nombre: " + model.data.activityName) }
            Text("Objetivo en km")
            Text(model.data.goal?.let { (it / 1000.0).toString() + " km" } ?: "Sin objetivo")
            TextButton(onClick = { goalDialog = true }) { Text("Configurar objetivo") }
            TextButton(onClick = { model.goal(null) }) { Text("Quitar objetivo") }
        }
        Panel {
            Text("Copia de seguridad", style = MaterialTheme.typography.titleLarge)
            Text("Exporta tus datos a un archivo para conservar una copia externa.")
            TextButton(onClick = export) { Text("Exportar") }
            TextButton(onClick = importBackup) { Text("Restaurar") }
        }
        Panel {
            Text("Recordatorios", style = MaterialTheme.typography.titleLarge)
            Text("Los suplementos usan su horario. Android puede retrasar los avisos por ahorro de batería.")
            TextButton(onClick = requestNotifications) { Text("Permitir notificaciones") }
            TextButton(onClick = exactAlarms) { Text("Permitir alarmas exactas") }
            TextButton(onClick = { reminder = "weight" }) { Text("Horario de peso") }
            TextButton(onClick = { reminder = "activity" }) { Text("Horario de cinta") }
        }
    }

    removing?.let { schedule ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text("Eliminar suplemento") },
            text = { Text("Se conservarán las tomas históricas. La baja se aplica desde mañana.") },
            confirmButton = { TextButton(onClick = { model.remove(schedule); removing = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } })
    }
    if (activityDialog) {
        var name by remember { mutableStateOf(model.data.activityName) }
        AlertDialog(onDismissRequest = { activityDialog = false }, title = { Text("Nombre de actividad en km") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { model.activityName(name.trim()); activityDialog = false }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { activityDialog = false }) { Text("Cancelar") } })
    }
    if (supplementDialog) {
        val existing = editing
        var name by remember { mutableStateOf(existing?.name ?: "") }
        var group by remember { mutableStateOf(existing?.groupName ?: "") }
        var time by remember { mutableStateOf(existing?.time ?: "09:00") }
        AlertDialog(onDismissRequest = { supplementDialog = false }, title = { Text("Suplemento") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                    OutlinedTextField(group, { group = it }, label = { Text("Grupo opcional") }, singleLine = true)
                    OutlinedTextField(time, { time = it }, label = { Text("Hora HH:mm") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && validTime(time), onClick = {
                    if (existing == null) model.add(name.trim(), group.trim(), time)
                    else model.change(existing, name.trim(), group.trim(), time)
                    supplementDialog = false
                }) { Text("Guardar") }
            }, dismissButton = { TextButton(onClick = { supplementDialog = false }) { Text("Cancelar") } })
    }
    if (groupDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { groupDialog = false }, title = { Text("Crear grupo") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Nombre") }) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { model.group(name.trim()); groupDialog = false }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { groupDialog = false }) { Text("Cancelar") } })
    }
    editingGroup?.let { old ->
        var name by remember(old) { mutableStateOf(old) }
        AlertDialog(onDismissRequest = { editingGroup = null }, title = { Text("Editar grupo") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { model.renameGroup(old, name.trim()); editingGroup = null }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { editingGroup = null }) { Text("Cancelar") } })
    }
    if (goalDialog) {
        var value by remember { mutableStateOf(model.data.goal?.let { (it / 1000.0).toString() } ?: "") }
        val km = value.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it < 10000 }
        AlertDialog(onDismissRequest = { goalDialog = false }, title = { Text("Objetivo diario en km") },
            text = { OutlinedTextField(value, { value = it }, singleLine = true) },
            confirmButton = { TextButton(enabled = km != null, onClick = { model.goal((km!! * 1000).toLong()); goalDialog = false }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { goalDialog = false }) { Text("Cancelar") } })
    }
    if (reminder.isNotEmpty()) {
        val kind = reminder
        var time by remember { mutableStateOf(if (kind == "weight") "20:00" else "21:00") }
        AlertDialog(onDismissRequest = { reminder = "" }, title = { Text("Horario HH:mm") },
            text = { OutlinedTextField(time, { time = it }, singleLine = true) },
            confirmButton = { TextButton(enabled = validTime(time), onClick = { model.reminder(kind, time); reminder = "" }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { model.reminder(kind, "off"); reminder = "" }) { Text("Desactivar") } })
    }
}



