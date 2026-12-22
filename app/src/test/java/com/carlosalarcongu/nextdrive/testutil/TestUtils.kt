package com.carlosalarcongu.nextdrive.testutil

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.config.ConfigurationRegistry

val appContext: Context get() = ApplicationProvider.getApplicationContext()

/**
 * Robolectric busca las clases de java.nio desde el primer hilo que mueve píxeles: si es uno de
 * corrutinas (los hologramas se preparan en segundo plano), no las encuentra y cae la JVM entera.
 * Solo pasa con gráficos nativos; los simulados no copian píxeles y no necesitan nada.
 */
fun warmUpBitmaps() {
    if (ConfigurationRegistry.get(GraphicsMode.Mode::class.java) != GraphicsMode.Mode.NATIVE) return
    Bitmap.createBitmap(2, 2, Bitmap.Config.ALPHA_8).let { it.copyPixelsFromBuffer(java.nio.ByteBuffer.allocate(it.byteCount)) }
}

/** Base de datos en memoria: cada test empieza vacío y no toca la real. */
fun inMemoryDb(): AppDatabase = warmUpBitmaps().let {
    Room.inMemoryDatabaseBuilder(appContext, AppDatabase::class.java).allowMainThreadQueries().build()
}

/**
 * Espera a que se cumpla [condition] procesando el hilo principal (Robolectric lo tiene
 * en pausa) para que lleguen los callbacks que el ViewModel entrega con Dispatchers.Main.
 */
fun awaitUntil(timeoutMs: Long = 5000, condition: () -> Boolean) {
    val end = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < end) {
        shadowOf(Looper.getMainLooper()).idle()
        if (condition()) return
        Thread.sleep(10)
    }
    throw AssertionError("La condición no se cumplió en $timeoutMs ms")
}

fun vehicle(id: Long, model: String = "Ibiza", brand: String = "SEAT", deleted: Boolean = false, colorHex: String? = null) =
    Vehicle(id = id, brand = brand, model = model, currentKm = 1000, fuelType = "Gasolina", isDeleted = deleted, colorHex = colorHex)

fun expense(id: Long, vehicleId: Long, cost: Double = 50.0, category: String = "Mantenimiento", dateMillis: Long = 1_700_000_000_000, deleted: Boolean = false) =
    Expense(id = id, vehicleId = vehicleId, title = "Gasto $id", dateMillis = dateMillis, totalCost = cost, category = category, isDeleted = deleted)
