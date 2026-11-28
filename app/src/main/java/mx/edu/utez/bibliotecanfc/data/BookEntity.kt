package mx.edu.utez.bibliotecanfc.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "books",
    indices = [Index(value = ["tagPayload"], unique = true)]
)
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String,
    val category: String,
    val tagPayload: String? = null,
    val available: Boolean = true,
    val borrowerId: String? = null,
    val dueAtMillis: Long? = null
)
