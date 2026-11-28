package mx.edu.utez.bibliotecanfc.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): BookEntity?

    @Query("SELECT * FROM books WHERE tagPayload = :payload LIMIT 1")
    suspend fun findByTag(payload: String): BookEntity?

    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(book: BookEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(books: List<BookEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(books: List<BookEntity>)

    @Query("DELETE FROM books")
    suspend fun clearAll()

    @Query("UPDATE books SET tagPayload = :payload WHERE id = :bookId")
    suspend fun setTag(bookId: Long, payload: String)

    @Query("UPDATE books SET available = 0, borrowerId = :borrowerId, dueAtMillis = :dueAtMillis WHERE id = :bookId AND available = 1")
    suspend fun borrow(bookId: Long, borrowerId: String, dueAtMillis: Long): Int

    @Query("UPDATE books SET available = 1, borrowerId = NULL, dueAtMillis = NULL WHERE id = :bookId AND available = 0")
    suspend fun returnBook(bookId: Long): Int

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteById(bookId: Long)
}
