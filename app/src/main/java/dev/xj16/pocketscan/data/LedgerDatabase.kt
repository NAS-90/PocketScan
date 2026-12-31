package dev.xj16.pocketscan.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The local SQLite ledger. Versioned so schema changes ship real migrations
 * rather than destructive rebuilds (Version 2: Bereich, Bezahlart, Plus, Art).
 */
@Database(
    entities = [ReceiptEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class LedgerDatabase : RoomDatabase() {

    abstract fun receiptDao(): ReceiptDao

    companion object {
        private const val DB_NAME = "pocketscan.db"

        /** Bestehende Belege landen im Bereich "Privat"; alte englische Kategorien werden deutsch. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE receipts ADD COLUMN area TEXT NOT NULL DEFAULT 'Privat'")
                db.execSQL("ALTER TABLE receipts ADD COLUMN payment TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE receipts ADD COLUMN plus TEXT NOT NULL DEFAULT 'Ausgabe'")
                db.execSQL("ALTER TABLE receipts ADD COLUMN art TEXT NOT NULL DEFAULT 'Variabel'")
                listOf(
                    "Groceries", "Dining", "Hotel", "Outlay", "Shopping",
                    "Utilities", "Health", "Other",
                ).forEach { old ->
                    db.execSQL(
                        "UPDATE receipts SET category = ? WHERE category = ?",
                        arrayOf<Any>(AreaDefaults.legacyToGerman(old), old),
                    )
                }
            }
        }

        fun build(context: Context): LedgerDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                LedgerDatabase::class.java,
                DB_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
