package com.carlosalarcongu.nextdrive.ui

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.carlosalarcongu.nextdrive.MainActivity
import com.carlosalarcongu.nextdrive.R

/** Muestra el recordatorio de mantenimiento cuando salta la alarma programada. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ensureNotificationChannels(context)
        val ctx = LocaleHelper.wrap(context, PrefsStore.load(context).language)
        val title = intent.getStringExtra("TITLE")?.let { ctx.trText(it) } ?: ctx.trString(R.string.reminder_default_title)
        val message = intent.getStringExtra("MESSAGE")?.let { ctx.trText(it) } ?: ctx.trString(R.string.reminder_default_message)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val tapIntent = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        val pendingIntent = PendingIntent.getActivity(context, 0, tapIntent, PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_nextdrive)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        try { notificationManager.notify(System.currentTimeMillis().toInt(), builder.build()) } catch (e: SecurityException) { }
    }
}

/** Programa un recordatorio. El código de la alarma depende del título para poder reprogramarlo. */
fun scheduleNotification(context: Context, timeInMillis: Long, title: String, message: String, requestCode: Int = timeInMillis.toInt()) {
    val intent = Intent(context, ReminderReceiver::class.java).apply {
        putExtra("TITLE", title)
        putExtra("MESSAGE", message)
    }
    val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    scheduleAlarmSafely(context, timeInMillis, pendingIntent)
}

/**
 * Mantiene las alarmas del sistema al día con los recordatorios guardados: programa los que tienen
 * fecha futura y anula los borrados, atendidos o cambiados.
 */
object ReminderAlarms {
    private const val STORE = "ReminderAlarms"
    private const val CODE_BASE = 500_000

    /** El aviso salta a las 10:00 del día marcado. */
    fun triggerAt(dateMillis: Long): Long = java.util.Calendar.getInstance().apply {
        timeInMillis = dateMillis
        set(java.util.Calendar.HOUR_OF_DAY, 10); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun sync(context: Context, expenses: List<com.carlosalarcongu.nextdrive.data.Expense>, vehicles: List<com.carlosalarcongu.nextdrive.data.Vehicle>, now: Long = System.currentTimeMillis()) {
        val names = vehicles.filter { !it.isDeleted }.associate { it.id to holoDisplayName(it) }
        val wanted = UpcomingEngine.reminders(expenses).filter { e -> e.vehicleId in names && e.dateMillis != null && triggerAt(e.dateMillis) > now }
        val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val ids = wanted.map { it.source.id.toString() }.toSet()
        val manager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        (store.getStringSet("ids", emptySet()).orEmpty() - ids).forEach { id ->
            PendingIntent.getBroadcast(context, CODE_BASE + id.toInt(), Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let { manager.cancel(it); it.cancel() }
        }
        wanted.forEach { e -> scheduleNotification(context, triggerAt(e.dateMillis!!), e.title, "Toca hoy en ${names[e.vehicleId]}", CODE_BASE + e.source.id.toInt()) }
        store.edit().putStringSet("ids", ids).apply()
    }
}
