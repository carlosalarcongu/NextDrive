package com.carlosalarcongu.nextdrive.widget

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ventana pequeña sobre la pantalla de inicio: guarda el aparcamiento o pide los kilómetros, y se cierra. */
class QuickActivity : ComponentActivity() {
    private var vehicle by mutableStateOf<Vehicle?>(null)
    private var minutes by mutableStateOf<Int?>(null)

    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) park() else finishWith("Permiso GPS denegado") }

    override fun attachBaseContext(newBase: Context) {
        val lang = I18n.resolve(PrefsStore.load(newBase).language, newBase)
        I18n.setLanguage(lang)
        super.attachBaseContext(LocaleHelper.wrap(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        I18n.ensureLoaded(this); ensureNotificationChannels(this)
        val prefs = PrefsStore.load(this)
        start(intent, ask = savedInstanceState == null)
        setContent {
            val lang = I18n.resolve(prefs.language, this)
            CompositionLocalProvider(LocalAppLanguage provides lang, LocalLayoutDirection provides if (I18n.isRtl(lang)) LayoutDirection.Rtl else LayoutDirection.Ltr, LocalUserPrefs provides prefs) {
                NextDriveTheme(themeMode = prefs.themeMode, palette = prefs.palette, fontSizeStr = prefs.fontSize, cardStyle = prefs.cardStyle, highContrast = prefs.highContrast, boldText = prefs.boldText, reduceMotion = prefs.reduceMotion, liquidGlass = false) {
                    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                        val v = vehicle ?: return@Box
                        QuickPanel(true, holoDisplayName(v), ::finish) {
                            if (minutes == null) KmForm(v) { km -> save(v.copy(currentKm = km), "Kilómetros actualizados") }
                            else Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(28.dp)); Spacer(Modifier.width(14.dp)); Text("Buscando tu posición…") }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); start(intent, ask = true) }

    private fun start(intent: Intent, ask: Boolean) {
        minutes = if (intent.hasExtra(Widgets.EXTRA_MINUTES)) intent.getIntExtra(Widgets.EXTRA_MINUTES, 0) else null
        val id = intent.getLongExtra(Widgets.EXTRA_VEHICLE, 0)
        lifecycleScope.launch {
            vehicle = withContext(Dispatchers.IO) { Widgets.vehicles(this@QuickActivity).firstOrNull { it.id == id } }
            if (vehicle == null) finish()
            else if (minutes != null) when {
                Parking.hasLocationPermission(this@QuickActivity) -> park()
                ask -> askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
    }

    private fun park() {
        val v = vehicle ?: return; val m = minutes ?: return
        lifecycleScope.launch {
            val loc = Parking.locate(this@QuickActivity) ?: return@launch finishWith("No se pudo obtener la ubicación GPS")
            val (parked, message) = Parking.park(this@QuickActivity, v, loc.latitude, loc.longitude, m)
            save(parked, message)
        }
    }

    private fun save(v: Vehicle, message: String) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { AppDatabase.getDatabase(this@QuickActivity).nextDriveDao().updateVehicle(v); Widgets.refreshNow(applicationContext) }
            finishWith(message)
        }
    }

    private fun finishWith(message: String) { Toast.makeText(this, I18n.tr(message), Toast.LENGTH_LONG).show(); finish() }
}
