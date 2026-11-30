package mx.edu.utez.bibliotecanfc.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey

/** Caché de títulos; los ejemplares físicos viven en CopyEntity. Los campos legacy se conservan para no perder datos existentes. */
@Entity(tableName = "books", indices = [Index(value = ["tagPayload"], unique = true)])
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val title: String,
    val author: String,
    val category: String,
    val tagPayload: String? = null,
    val available: Boolean = true,
    val borrowerId: String? = null,
    val dueAtMillis: Long? = null,
    @ColumnInfo(defaultValue = "0") val totalCopies: Int = 0,
    @ColumnInfo(defaultValue = "0") val availableCopies: Int = 0
)
