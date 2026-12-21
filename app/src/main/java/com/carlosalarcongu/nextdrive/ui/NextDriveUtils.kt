package com.carlosalarcongu.nextdrive.ui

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
import androidx.core.content.ContextCompat
import com.carlosalarcongu.nextdrive.MainActivity
import com.carlosalarcongu.nextdrive.R

const val CHANNEL_PARKING = "nextdrive_parking"
const val CHANNEL_REMINDERS = "nextdrive_reminders"

/** Crea (si no existen) los canales de notificación con nombres traducidos. */
fun ensureNotificationChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val ctx = LocaleHelper.wrap(context, PrefsStore.load(context).language)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(
        NotificationChannel(CHANNEL_PARKING, ctx.getString(R.string.channel_parking), NotificationManager.IMPORTANCE_HIGH).apply {
            description = ctx.getString(R.string.channel_parking_desc)
            enableVibration(true)
        }
    )
    nm.createNotificationChannel(
        NotificationChannel(CHANNEL_REMINDERS, ctx.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
            description = ctx.getString(R.string.channel_reminders_desc)
        }
    )
}

fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/**
 * Programa una alarma intentando que sea exacta. Si el sistema no concede alarmas
 * exactas (Android 12+), cae a una alarma "permitida en reposo" que puede retrasarse
 * unos minutos, en lugar de lanzar una SecurityException como ocurría antes.
 * Devuelve true si la alarma ha quedado programada como exacta.
 */
fun scheduleAlarmSafely(context: Context, triggerAtMillis: Long, pendingIntent: PendingIntent): Boolean {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return try {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            true
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            false
        }
    } catch (e: SecurityException) {
        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        false
    }
}

fun parkingPendingIntent(context: Context, vehicleId: Long, vehicleName: String? = null): PendingIntent {
    val intent = Intent(context, ParkingReceiver::class.java).apply {
        putExtra(ParkingReceiver.EXTRA_VEHICLE_NAME, vehicleName)
    }
    return PendingIntent.getBroadcast(context, vehicleId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

fun cancelParkingAlarm(context: Context, vehicleId: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarmManager.cancel(parkingPendingIntent(context, vehicleId))
}

/** Receptor de la alarma del parquímetro (ORA): avisa 15 minutos antes de que caduque el ticket. */
class ParkingReceiver : BroadcastReceiver() {
    companion object { const val EXTRA_VEHICLE_NAME = "VEHICLE_NAME" }

    override fun onReceive(context: Context, intent: Intent) {
        ensureNotificationChannels(context)
        val ctx = LocaleHelper.wrap(context, PrefsStore.load(context).language)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val vehicleName = intent.getStringExtra(EXTRA_VEHICLE_NAME)

        val tapIntent = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        val pendingIntent = PendingIntent.getActivity(context, 0, tapIntent, PendingIntent.FLAG_IMMUTABLE)

        val text = if (vehicleName.isNullOrBlank()) ctx.getString(R.string.parking_notif_text)
        else ctx.getString(R.string.parking_notif_text_vehicle, vehicleName)

        val builder = NotificationCompat.Builder(context, CHANNEL_PARKING)
            .setSmallIcon(R.drawable.ic_stat_nextdrive)
            .setContentTitle(ctx.getString(R.string.parking_notif_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        // Sin permiso de notificaciones (Android 13+) el sistema descarta el aviso sin fallar
        try { notificationManager.notify(System.currentTimeMillis().toInt(), builder.build()) } catch (e: SecurityException) { }
    }
}
