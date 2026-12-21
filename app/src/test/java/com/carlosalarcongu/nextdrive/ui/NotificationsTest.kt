package com.carlosalarcongu.nextdrive.ui

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.R
import com.carlosalarcongu.nextdrive.testutil.appContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowAlarmManager

/** Canales, permisos, alarmas exactas/inexactas y aviso de parking. */
// Móvil en español: con el idioma "Según el sistema" la app sale en el del teléfono
@Config(qualifiers = "es")
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class NotificationsTest {
    private val alarmManager get() = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val notificationManager get() = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before fun reset() { ShadowAlarmManager.setCanScheduleExactAlarms(true) }

    @Test fun `se crean los dos canales de aviso`() {
        ensureNotificationChannels(appContext)
        val ids = notificationManager.notificationChannels.map { it.id }.toSet()
        assertEquals(setOf(CHANNEL_PARKING, CHANNEL_REMINDERS), ids)
    }

    @Test fun `con permiso de alarmas exactas la alarma es exacta`() {
        val at = System.currentTimeMillis() + 3_600_000
        assertTrue(scheduleAlarmSafely(appContext, at, parkingPendingIntent(appContext, 1L, "Ibiza")))
        assertEquals(at, shadowOf(alarmManager).nextScheduledAlarm!!.triggerAtTime)
    }

    @Test fun `sin permiso de alarmas exactas se programa igualmente sin fallar`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val at = System.currentTimeMillis() + 3_600_000
        assertFalse(scheduleAlarmSafely(appContext, at, parkingPendingIntent(appContext, 2L)))
        assertNotNull("La alarma debe quedar programada aunque no sea exacta", shadowOf(alarmManager).nextScheduledAlarm)
    }

    @Test fun `liberar el aparcamiento cancela su alarma`() {
        scheduleAlarmSafely(appContext, System.currentTimeMillis() + 60_000, parkingPendingIntent(appContext, 7L, "Leon"))
        assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)
        cancelParkingAlarm(appContext, 7L)
        assertTrue(shadowOf(alarmManager).scheduledAlarms.isEmpty())
    }

    @Test fun `el aviso de parking incluye el nombre del coche`() {
        val intent = Intent(appContext, ParkingReceiver::class.java).putExtra(ParkingReceiver.EXTRA_VEHICLE_NAME, "Mi Ibiza")
        ParkingReceiver().onReceive(appContext, intent)
        val n = shadowOf(notificationManager).allNotifications.single()
        assertEquals(appContext.getString(R.string.parking_notif_title), n.extras.getString("android.title"))
        assertTrue(n.extras.getCharSequence("android.text").toString().contains("Mi Ibiza"))
        assertEquals(CHANNEL_PARKING, n.channelId)
    }

    @Test fun `el recordatorio usa textos por defecto si faltan`() {
        ReminderReceiver().onReceive(appContext, Intent(appContext, ReminderReceiver::class.java))
        val n = shadowOf(notificationManager).allNotifications.single()
        assertEquals(appContext.getString(R.string.reminder_default_title), n.extras.getString("android.title"))
        assertEquals(CHANNEL_REMINDERS, n.channelId)
    }

    @Test @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `permiso de notificaciones en Android 13`() {
        val app = appContext as Application
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(hasNotificationPermission(appContext))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(hasNotificationPermission(appContext))
    }

    @Test @Config(sdk = [Build.VERSION_CODES.R])
    fun `antes de Android 13 no hace falta permiso`() {
        assertTrue(hasNotificationPermission(appContext))
    }
}
