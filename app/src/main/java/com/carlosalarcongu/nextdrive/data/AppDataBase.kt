package com.carlosalarcongu.nextdrive.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

// Subimos la versión a 13 y añadimos ServiceInterval::class
/** 13 → 14: ficha técnica del vehículo y detalles de cada intervención. Conserva todos los datos. */
val MIGRATION_13_14 = object : androidx.room.migration.Migration(13, 14) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE vehicles ADD COLUMN specsJson TEXT")
        db.execSQL("ALTER TABLE expenses ADD COLUMN details TEXT")
    }
}

/** 14 → 15: año de compra y fotos de las cuatro esquinas. Conserva todos los datos. */
val MIGRATION_14_15 = object : androidx.room.migration.Migration(14, 15) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE vehicles ADD COLUMN purchaseYear INTEGER")
        db.execSQL("ALTER TABLE vehicles ADD COLUMN cornerPhotos TEXT")
    }
}

@Database(entities = [Vehicle::class, Expense::class, Document::class, DocumentFolder::class, ServiceInterval::class], version = 15, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun nextDriveDao(): NextDriveDao
    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "nextdrive_local_database")
                    .addMigrations(MIGRATION_13_14, MIGRATION_14_15)
                    .fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}