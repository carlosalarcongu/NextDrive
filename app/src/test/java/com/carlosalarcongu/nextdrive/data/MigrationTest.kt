package com.carlosalarcongu.nextdrive.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.testutil.appContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode

/** Las actualizaciones de la base de datos (13 → 14 → 15) conservan los vehículos y gastos existentes. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class MigrationTest {
    @Test fun `de la version 13 a la actual sin perder datos`() = update(from14 = false)
    @Test fun `de la version 14 a la actual sin perder datos`() = update(from14 = true)

    private fun update(from14: Boolean) {
        val name = "migracion_test.db"
        appContext.deleteDatabase(name)
        // Esquema exacto de la versión 13
        SQLiteDatabase.openOrCreateDatabase(appContext.getDatabasePath(name).apply { parentFile?.mkdirs() }, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `vehicles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `brand` TEXT, `model` TEXT NOT NULL, `year` INTEGER, `currentKm` INTEGER, `fuelType` TEXT, `acquisitionCost` REAL, `isDailyUse` INTEGER NOT NULL, `isSecondHand` INTEGER NOT NULL, `type` TEXT NOT NULL, `isFavorite` INTEGER NOT NULL, `licensePlate` TEXT, `vin` TEXT, `imageUri` TEXT, `nickname` TEXT, `engineName` TEXT, `horsepower` INTEGER, `colorHex` TEXT, `isDeleted` INTEGER NOT NULL, `parkingLat` REAL, `parkingLon` REAL, `parkingTimeMillis` INTEGER)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `title` TEXT NOT NULL, `dateMillis` INTEGER NOT NULL, `totalCost` REAL NOT NULL, `category` TEXT NOT NULL, `groupName` TEXT, `comment` TEXT, `sharedWithXPersons` INTEGER NOT NULL, `hasReminder` INTEGER NOT NULL, `reminderType` TEXT, `reminderKm` INTEGER, `reminderDateMillis` INTEGER, `reminderTimePeriod` INTEGER, `reminderTimeUnit` TEXT, `iconName` TEXT NOT NULL, `pricePerLiter` REAL, `liters` REAL, `laborCost` REAL, `partsCost` REAL, `isItemized` INTEGER NOT NULL, `workshop` TEXT, `attachedDocumentsUris` TEXT, `registeredKm` INTEGER, `isDeleted` INTEGER NOT NULL, `isAttended` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE TABLE IF NOT EXISTS `documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `folderId` INTEGER, `name` TEXT NOT NULL, `uriString` TEXT NOT NULL, `mimeType` TEXT NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE TABLE IF NOT EXISTS `document_folders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `name` TEXT NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE TABLE IF NOT EXISTS `service_intervals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `serviceName` TEXT NOT NULL, `defaultKm` INTEGER NOT NULL, `defaultMonths` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("INSERT INTO vehicles (id, brand, model, year, currentKm, isDailyUse, isSecondHand, type, isFavorite, isDeleted) VALUES (1, 'SEAT', 'León', 2018, 85000, 1, 0, 'Turismo', 0, 0)")
            db.execSQL("INSERT INTO expenses (id, vehicleId, title, dateMillis, totalCost, category, sharedWithXPersons, hasReminder, iconName, isItemized, isDeleted, isAttended) VALUES (1, 1, 'Aceite', 1700000000000, 89.9, 'Mantenimiento', 1, 0, 'Herramientas', 0, 0, 0)")
            db.version = 13
            if (from14) {
                db.execSQL("ALTER TABLE vehicles ADD COLUMN specsJson TEXT"); db.execSQL("ALTER TABLE expenses ADD COLUMN details TEXT")
                db.execSQL("UPDATE vehicles SET specsJson = '{}'"); db.version = 14
            }
        }
        val room = Room.databaseBuilder(appContext, AppDatabase::class.java, name).addMigrations(MIGRATION_13_14, MIGRATION_14_15).allowMainThreadQueries().build()
        val dao = room.nextDriveDao()
        val v = dao.getAllVehiclesSync().single()
        assertEquals("León", v.model); assertEquals(85000, v.currentKm); assertEquals(if (from14) "{}" else null, v.specsJson)
        assertEquals(2018, v.year); assertNull(v.purchaseYear); assertNull(v.cornerPhotos)
        val e = dao.getAllExpensesSync().single()
        assertEquals("Aceite", e.title); assertEquals(89.9, e.totalCost, 1e-9); assertNull(e.details)
        room.close()
        appContext.deleteDatabase(name)
    }
}
