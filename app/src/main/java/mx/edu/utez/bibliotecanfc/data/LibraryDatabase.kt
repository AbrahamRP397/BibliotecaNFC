package mx.edu.utez.bibliotecanfc.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [BookEntity::class, CopyEntity::class], version = 2, exportSchema = true)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun copyDao(): CopyDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN totalCopies INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE books ADD COLUMN availableCopies INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS copies (id INTEGER NOT NULL, bookId INTEGER NOT NULL, tagPayload TEXT, available INTEGER NOT NULL, borrowerId TEXT, dueAtMillis INTEGER, PRIMARY KEY(id))")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_copies_tagPayload ON copies(tagPayload)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_copies_bookId ON copies(bookId)")
                // La versión anterior cacheaba una unidad física por fila de books; copia los datos, sin eliminar las columnas originales.
                db.execSQL("INSERT OR IGNORE INTO copies (id, bookId, tagPayload, available, borrowerId, dueAtMillis) SELECT id, id, tagPayload, available, borrowerId, dueAtMillis FROM books")
                db.execSQL("UPDATE books SET totalCopies = 1, availableCopies = CASE WHEN available = 1 THEN 1 ELSE 0 END WHERE totalCopies = 0")
            }
        }

        @Volatile private var INSTANCE: LibraryDatabase? = null

        fun getInstance(context: Context): LibraryDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, LibraryDatabase::class.java, "libronfc_database")
                .addMigrations(MIGRATION_1_2)
                .build().also { INSTANCE = it }
        }
    }
}
