package dev.turidev.healthtracker

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

object ReminderScheduler {
    private const val CHANNEL = "daily_reminders"
    fun schedule(context: Context) {
        CoroutineScope(Dispatchers.IO).launch { plan(context.applicationContext, false) }
    }
    suspend fun plan(context: Context, deliver: Boolean) {
        val repo = TrackerRepository(TrackerDatabase.get(context))
        repo.initialize()
        val manager = context.getSystemService(AlarmManager::class.java)
        val notifications = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Recordatorios diarios", NotificationManager.IMPORTANCE_DEFAULT))
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        repo.prepare(today, today.plusDays(1))
        val doses = repo.doses(today, today)
        val schedules = repo.schedules()
        val events = mutableListOf<Pair<ZonedDateTime, String>>()
        for (day in listOf(today, today.plusDays(1))) {
            for ((kind, label, defaultTime) in listOf(Triple("weight", "Registrar peso", "20:00"), Triple("activity", "Registrar actividad", "21:00"))) {
                val time = repo.preference("reminder:" + kind) ?: defaultTime
                if (time != "off") runCatching { day.atTime(LocalTime.parse(time)).atZone(now.zone) to label }.getOrNull()?.let { events.add(it) }
            }
            val date = day.toString()
            schedules.filter { it.start <= date && (it.endExclusive == null || date < it.endExclusive) }
                .filter { schedule -> doses.none { it.day == date && it.scheduleId == schedule.id && it.taken } }
                .forEach {
                    events.add(day.atTime(LocalTime.parse(it.time)).atZone(now.zone) to ("Suplemento: " + it.name))
                }
        }
        if (deliver) {
            val scheduled = context.getSharedPreferences("alarm", 0).getLong("time", 0)
            val due = events.filter { it.first.toInstant().toEpochMilli() == scheduled }
            if (scheduled > 0 && due.isNotEmpty() &&
                (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)) {
                val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val notification = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("HealthTracker")
                    .setContentText(due.joinToString(" · ") { it.second }).setStyle(NotificationCompat.BigTextStyle().bigText(due.joinToString("\n") { it.second }))
                    .setContentIntent(open).setAutoCancel(true).build()
                runCatching { notifications.notify(1, notification) }
            }
        }
        val next = events.filter { it.first.isAfter(now) }.minByOrNull { it.first.toInstant() }?.first ?: return
        val pending = PendingIntent.getBroadcast(context, 2, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val millis = next.toInstant().toEpochMilli()
        context.getSharedPreferences("alarm", 0).edit().putLong("time", millis).apply()
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            try { manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending) }
            catch (_: SecurityException) { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending) }
        } else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
    }
}
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch { try { ReminderScheduler.plan(context, true) } finally { result.finish() } }
    }
}
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch { try { ReminderScheduler.plan(context, false) } finally { result.finish() } }
    }
}

