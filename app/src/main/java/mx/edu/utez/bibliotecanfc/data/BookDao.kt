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

    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(books: List<BookEntity>)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteById(bookId: Long)
}

@Dao
interface CopyDao {
    @Query("SELECT * FROM copies WHERE bookId = :bookId ORDER BY id")
    suspend fun findByBookId(bookId: Long): List<CopyEntity>

    @Query("SELECT * FROM copies WHERE id = :copyId LIMIT 1")
    suspend fun findById(copyId: Long): CopyEntity?

    @Query("SELECT * FROM copies WHERE tagPayload = :payload LIMIT 1")
    suspend fun findByTag(payload: String): CopyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(copy: CopyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(copies: List<CopyEntity>)
}
