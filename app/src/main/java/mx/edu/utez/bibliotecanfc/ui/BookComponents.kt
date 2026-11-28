package mx.edu.utez.bibliotecanfc.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import mx.edu.utez.bibliotecanfc.data.LibraryApi

private val coverPalette = listOf(
    Color(0xFFDAEAD9), Color(0xFFE7D8C3), Color(0xFFD4E4EF), Color(0xFFE6D8EC), Color(0xFFF1E4B9)
)

internal object BookCoverCache {
    private const val MAX_ENTRIES = 128
    private val covers = LinkedHashMap<Long, ImageBitmap?>(16, 0.75f, true)
    private val _revision = MutableStateFlow(0L)
    val revision = _revision.asStateFlow()

    @Synchronized
    fun contains(bookId: Long): Boolean = covers.containsKey(bookId)

    @Synchronized
    fun get(bookId: Long): ImageBitmap? = covers[bookId]

    @Synchronized
    fun put(bookId: Long, image: ImageBitmap?) {
        val wasCached = covers.containsKey(bookId)
        covers[bookId] = image
        while (covers.size > MAX_ENTRIES) covers.remove(covers.keys.first())
        if (!wasCached) _revision.value += 1
    }

    @Synchronized
    fun invalidate(bookId: Long) {
        covers.remove(bookId)
        _revision.value += 1
    }
}

@Composable
fun BookCover(title: String, index: Int = 0, modifier: Modifier = Modifier, bookId: Long? = null) {
    val cacheRevision by BookCoverCache.revision.collectAsState()
    val cachedCover = bookId?.let(BookCoverCache::get)
    val cover = produceState(initialValue = cachedCover, key1 = bookId, key2 = cacheRevision) {
        val id = bookId
        if (id != null && !BookCoverCache.contains(id)) {
            value = withContext(Dispatchers.IO) {
                try {
                    val response = LibraryApi.service.getBookImage(id)
                    when {
                        response.code() == 404 || response.code() == 204 -> {
                            response.errorBody()?.close()
                            BookCoverCache.put(id, null)
                            null
                        }
                        response.isSuccessful -> {
                            val image = response.body()?.use { body ->
                                BitmapFactory.decodeStream(body.byteStream())?.asImageBitmap()
                            }
                            BookCoverCache.put(id, image)
                            image
                        }
                        else -> {
                            response.errorBody()?.close()
                            null
                        }
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }.value

    val color = coverPalette[index.mod(coverPalette.size)]
    Surface(modifier = modifier, color = color, shape = RoundedCornerShape(12.dp)) {
        if (cover != null) {
            Image(
                bitmap = cover,
                contentDescription = "Portada de $title",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.background(color)) {
                Icon(Icons.Default.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f), modifier = Modifier.padding(12.dp))
                Text(
                    text = title.take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
