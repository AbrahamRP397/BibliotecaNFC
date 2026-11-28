package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.data.BookEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CatalogScreen(
    books: List<BookEntity>,
    isAdmin: Boolean,
    onAddBook: (String, String, String) -> Unit,
    onBindTag: (Long) -> Unit,
    onDeleteBook: (Long) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf("Todas") }
    var availabilityFilter by rememberSaveable { mutableStateOf("Todas") }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedBook by remember { mutableStateOf<BookEntity?>(null) }
    val categories = listOf("Todas") + books.map { it.category }.distinct().sorted()
    val filtered = books.filter { book ->
        val matchesText = query.isBlank() || listOf(book.title, book.author, book.category).any { it.contains(query, ignoreCase = true) }
        val matchesCategory = categoryFilter == "Todas" || book.category == categoryFilter
        val matchesAvailability = when (availabilityFilter) {
            "Disponibles" -> book.available
            "Prestados" -> !book.available
            else -> true
        }
        matchesText && matchesCategory && matchesAvailability
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Catálogo completo", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(if (isAdmin) "Administración local de libros" else "Encuentra tu próxima lectura", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (isAdmin) {
                IconButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Registrar libro", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Buscar título, autor o categoría") },
            singleLine = true,
            shape = RoundedCornerShape(18.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { category ->
                FilterChip(selected = categoryFilter == category, onClick = { categoryFilter = category }, label = { Text(category) })
            }
        }
        Row(modifier = Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Todas", "Disponibles", "Prestados").forEach { status ->
                FilterChip(selected = availabilityFilter == status, onClick = { availabilityFilter = status }, label = { Text(status) })
            }
        }

        if (isAdmin) {
            Button(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Registrar nuevo libro")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filtered.isEmpty()) {
                item { Text("No hay libros que coincidan con la búsqueda.", modifier = Modifier.padding(14.dp)) }
            }
            items(filtered, key = { it.id }) { book ->
                CatalogBookCard(book, isAdmin, onBindTag, onDeleteBook) { selectedBook = book }
            }
        }
    }

    if (showAddDialog) {
        AddBookDialog(onDismiss = { showAddDialog = false }) { title, author, category ->
            onAddBook(title, author, category)
            showAddDialog = false
        }
    }
    selectedBook?.let { book ->
        BookDetailsDialog(book = book, isAdmin = isAdmin, onDismiss = { selectedBook = null })
    }
}

@Composable
private fun CatalogBookCard(book: BookEntity, isAdmin: Boolean, onBindTag: (Long) -> Unit, onDelete: (Long) -> Unit, onOpenDetails: () -> Unit) {
    Card(onClick = onOpenDetails, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BookCover(book.title, book.id.toInt(), Modifier.width(78.dp).height(100.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(book.author, style = MaterialTheme.typography.bodyMedium)
                Text(book.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    color = if (book.available) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (book.available) "Disponible" else "Prestado", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall)
                }
                if (isAdmin && book.tagPayload == null) {
                    Text("Sin etiqueta NFC vinculada", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
            if (isAdmin) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { onBindTag(book.id) }) {
                        Icon(Icons.Default.Nfc, contentDescription = "Vincular o escribir etiqueta NFC", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { onDelete(book.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar libro", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookDetailsDialog(book: BookEntity, isAdmin: Boolean, onDismiss: () -> Unit) {
    val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Detalle del libro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Autor: ${book.author}")
                Text("Categoría: ${book.category}")
                Text(if (book.available) "Estado: Disponible" else "Estado: Prestado")
                if (isAdmin && !book.available) {
                    Text("Matrícula: ${book.borrowerId ?: "—"}")
                    Text("Fecha límite: ${book.dueAtMillis?.let { dateFormat.format(Date(it)) } ?: "—"}")
                }
                Text("Etiqueta NFC: ${book.tagPayload ?: "Sin vincular"}", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

@Composable
private fun AddBookDialog(onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar libro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Título") }, singleLine = true)
                OutlinedTextField(author, { author = it }, label = { Text("Autor") }, singleLine = true)
                OutlinedTextField(category, { category = it }, label = { Text("Categoría") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, author, category) }, enabled = title.isNotBlank() && author.isNotBlank() && category.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
