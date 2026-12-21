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
        val title = intent.getStringExtra("TITLE") ?: ctx.getString(R.string.reminder_default_title)
        val message = intent.getStringExtra("MESSAGE") ?: ctx.getString(R.string.reminder_default_message)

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
