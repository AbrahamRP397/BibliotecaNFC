package mx.edu.utez.bibliotecanfc.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "copies", indices = [Index(value = ["tagPayload"], unique = true), Index(value = ["bookId"])])
data class CopyEntity(
    @PrimaryKey val id: Long,
    val bookId: Long,
    val tagPayload: String?,
    val available: Boolean,
    val borrowerId: String?,
    val dueAtMillis: Long?
)
