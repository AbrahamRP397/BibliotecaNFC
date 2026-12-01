package mx.edu.utez.bibliotecanfc.ui

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.data.BookDto
import mx.edu.utez.bibliotecanfc.data.CopyDto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CatalogScreen(
    books: List<BookDto>,
    canManageCatalog: Boolean,
    canAddCopy: Boolean,
    onAddBook: (String, String, String, ByteArray?) -> Unit,
    onAddCopy: (Long) -> Unit,
    copiesByBook: Map<Long, List<CopyDto>>,
    onLoadCopies: (Long) -> Unit,
    onRewriteCopyTag: (Long) -> Unit,
    onUpdateBook: (Long, String, String, String, ByteArray?, Boolean) -> Unit,
    onDeleteBook: (Long) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var availabilityFilter by rememberSaveable { mutableStateOf("Todas") }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedBook by remember { mutableStateOf<BookDto?>(null) }
    var editingBook by remember { mutableStateOf<BookDto?>(null) }
    var deletingBook by remember { mutableStateOf<BookDto?>(null) }
    val categories = books.map { it.category }.distinct().sorted()
    val filtered = books.filter { book ->
        val textMatches = query.isBlank() || listOf(book.title, book.author, book.category).any { it.contains(query, ignoreCase = true) }
        val categoryMatches = categoryFilter == null || book.category == categoryFilter
        val availabilityMatches = when (availabilityFilter) {
            "Disponibles" -> book.availableCopies > 0
            "Prestados" -> book.totalCopies > book.availableCopies
            else -> true
        }
        textMatches && categoryMatches && availabilityMatches
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Catálogo", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(if (canManageCatalog) "Gestiona títulos, ejemplares, portadas y etiquetas NFC." else "Encuentra un título para tu próxima lectura.", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (canManageCatalog) {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Agregar título", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Buscar título, autor o categoría") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
            LibraryFilterMenuButton(
                groups = listOf(
                    LibraryFilterGroup(
                        title = "Categoría",
                        selectedValue = categoryFilter,
                        options = listOf(LibraryFilterOption("Todas las categorías", null)) + categories.map { LibraryFilterOption(it, it) }
                    ),
                    LibraryFilterGroup(
                        title = "Disponibilidad",
                        selectedValue = availabilityFilter,
                        options = listOf(
                            LibraryFilterOption("Todos los ejemplares", "Todas"),
                            LibraryFilterOption("Disponibles", "Disponibles"),
                            LibraryFilterOption("Prestados", "Prestados")
                        )
                    )
                ),
                activeFilterCount = (if (categoryFilter != null) 1 else 0) + (if (availabilityFilter != "Todas") 1 else 0),
                onOptionSelected = { group, value ->
                    when (group) {
                        "Categoría" -> categoryFilter = value
                        "Disponibilidad" -> availabilityFilter = value ?: "Todas"
                    }
                },
                onClearFilters = { categoryFilter = null; availabilityFilter = "Todas" },
                modifier = Modifier.fillMaxWidth()
            )
            if (canManageCatalog) {
                Button(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Registrar título")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    if (books.isEmpty()) {
                        CatalogEmptyState("El catálogo está vacío", if (canManageCatalog) "Registra un título para comenzar." else "Todavía no hay títulos disponibles.")
                    } else {
                        CatalogEmptyState(
                            "No hay resultados con estos filtros",
                            "Cambia la búsqueda o elimina los filtros para volver a ver el catálogo.",
                            actionLabel = "Limpiar filtros",
                            onAction = { query = ""; categoryFilter = null; availabilityFilter = "Todas" }
                        )
                    }
                }
            }
            items(filtered, key = { it.id }) { book ->
                CatalogBookCard(
                    book = book,
                    canManageCatalog = canManageCatalog,
                    canAddCopy = canAddCopy,
                    onAddCopy = { onAddCopy(book.id) },
                    onDelete = { deletingBook = book },
                    onOpenDetails = { selectedBook = book; onLoadCopies(book.id) }
                )
            }
        }
    }

    if (showAddDialog) {
        AddBookDialog(onDismiss = { showAddDialog = false }) { title, author, category, coverBytes ->
            onAddBook(title, author, category, coverBytes)
            showAddDialog = false
        }
    }
    selectedBook?.let { book ->
        BookDetailsDialog(
            book = book,
            canManageCatalog = canManageCatalog,
            copies = copiesByBook[book.id].orEmpty(),
            onRewriteCopyTag = onRewriteCopyTag,
            onEditBook = { selectedBook = null; editingBook = book },
            onDismiss = { selectedBook = null }
        )
    }
    editingBook?.let { book ->
        BookImageEditorDialog(
            book = book,
            onDismiss = { editingBook = null },
            onSave = { title, author, category, bytes, removeCover ->
                onUpdateBook(book.id, title, author, category, bytes, removeCover)
                editingBook = null
            }
        )
    }
    deletingBook?.let { book ->
        AlertDialog(
            onDismissRequest = { deletingBook = null },
            title = { Text("Quitar título") },
            text = { Text("El título no se podrá quitar mientras tenga ejemplares prestados.") },
            confirmButton = {
                TextButton(onClick = { onDeleteBook(book.id); deletingBook = null }) { Text("Quitar") }
            },
            dismissButton = { TextButton(onClick = { deletingBook = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun CatalogBookCard(book: BookDto, canManageCatalog: Boolean, canAddCopy: Boolean, onAddCopy: () -> Unit, onDelete: () -> Unit, onOpenDetails: () -> Unit) {
    Card(onClick = onOpenDetails, shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                BookCover(book.title, book.id.toInt(), Modifier.width(76.dp).height(98.dp), bookId = book.id)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(book.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Surface(color = if (book.availableCopies > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp)) {
                        Text("${book.availableCopies} disponibles de ${book.totalCopies}", modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                if (canManageCatalog) {
                    IconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, contentDescription = "Quitar libro", tint = MaterialTheme.colorScheme.error) }
                }
            }
            if (canAddCopy) {
                OutlinedButton(onClick = onAddCopy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Default.Nfc, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Agregar ejemplar y enlazar NFC")
                }
            }
        }
    }
}

@Composable
private fun BookDetailsDialog(
    book: BookDto,
    canManageCatalog: Boolean,
    copies: List<CopyDto>,
    onRewriteCopyTag: (Long) -> Unit,
    onEditBook: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Información del título") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Autor: ${book.author}")
                Text("Categoría: ${book.category}")
                Text("Disponibilidad: ${book.availableCopies} ejemplares disponibles de ${book.totalCopies}")
                Text("Ejemplares físicos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (copies.isEmpty()) {
                    Text("Cargando ejemplares…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    copies.forEach { copy ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("Ejemplar ${copy.id}", fontWeight = FontWeight.Bold)
                                Text(if (copy.available) "Disponible" else "Prestado", color = if (copy.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                                Text("NFC: ${copy.tagPayload ?: "Sin vincular"}", style = MaterialTheme.typography.bodySmall)
                                if (canManageCatalog) {
                                    OutlinedButton(onClick = { onRewriteCopyTag(copy.id) }, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Default.Nfc, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Regrabar etiqueta NFC")
                                    }
                                }
                            }
                        }
                    }
                }
                if (canManageCatalog) {
                    OutlinedButton(onClick = onEditBook, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Editar título y portada")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

@Composable
private fun AddBookDialog(onDismiss: () -> Unit, onSave: (String, String, String, ByteArray?) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var selectedCover by remember { mutableStateOf<EncodedCover?>(null) }
    var coverError by remember { mutableStateOf<String?>(null) }
    var processingCover by remember { mutableStateOf(false) }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun processImage(uri: Uri, temporaryFile: File? = null) {
        processingCover = true
        coverError = null
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { CoverImageUtils.readAndCompress(context, uri) }
            }
            selectedCover = result.getOrNull()
            coverError = result.exceptionOrNull()?.let { error ->
                val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                Log.e("LibroNFC", "Falló el procesamiento de portada (${error.javaClass.simpleName}); tipo=$mimeType", error)
                when ((error as? CoverImageException)?.issue) {
                    CoverImageIssue.ACCESS_DENIED -> "No pudimos acceder a esa imagen. Vuelve a elegirla e inténtalo otra vez."
                    CoverImageIssue.FILE_UNAVAILABLE -> "El archivo ya no está disponible. Selecciónalo de nuevo o toma otra foto."
                    CoverImageIssue.INVALID_IMAGE -> "El archivo no contiene una imagen válida o el formato no es compatible."
                    CoverImageIssue.SOURCE_TOO_LARGE -> "La imagen ocupa demasiado espacio. Elige una más pequeña o toma otra foto."
                    CoverImageIssue.ENCODING_FAILED -> "No pudimos preparar esa imagen. Prueba con otro archivo o toma otra foto."
                    null -> if (error is SecurityException) {
                        "No pudimos acceder a esa imagen. Vuelve a elegirla e inténtalo otra vez."
                    } else {
                        "No pudimos preparar esa imagen. Prueba con otro archivo o toma otra foto."
                    }
                }
            }
            processingCover = false
            temporaryFile?.delete()
            if (cameraFile == temporaryFile) cameraFile = null
            cameraUri = null
        }
    }

    val chooseImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            coverError = "No se seleccionó ninguna imagen. Puedes intentarlo otra vez."
        } else {
            processImage(uri)
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        val file = cameraFile
        if (saved && uri != null) {
            processImage(uri, file)
        } else {
            file?.delete()
            cameraFile = null
            cameraUri = null
            coverError = "No se tomó ninguna foto. Puedes intentarlo otra vez o elegir un archivo."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
            title = { Text("Agregar título") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Título") }, singleLine = true)
                OutlinedTextField(author, { author = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Autor") }, singleLine = true)
                OutlinedTextField(category, { category = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Categoría") }, singleLine = true)
                Text("Portada (opcional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                selectedCover?.let { cover ->
                    RemovableCoverPreview(
                        modifier = Modifier.size(width = 84.dp, height = 112.dp),
                        onRemove = { selectedCover = null; coverError = null }
                    ) {
                        Image(
                            bitmap = cover.preview,
                            contentDescription = "Vista previa de portada",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        runCatching { chooseImage.launch(arrayOf("image/*")) }
                            .onFailure { coverError = "No pudimos abrir el selector de imágenes. Inténtalo otra vez." }
                    },
                    enabled = !processingCover,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedCover == null) "Elegir archivo o foto" else "Cambiar portada")
                }
                OutlinedButton(
                    onClick = {
                        val fileResult = runCatching { CoverImageUtils.createTempImageFile(context) }
                        if (fileResult.isFailure) {
                            coverError = "No pudimos preparar la cámara. Inténtalo otra vez."
                            return@OutlinedButton
                        }
                        val file = fileResult.getOrThrow()
                        val uriResult = runCatching {
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        }
                        if (uriResult.isFailure) {
                            file.delete()
                            coverError = "No pudimos abrir la cámara. Puedes elegir una imagen del dispositivo."
                            return@OutlinedButton
                        }
                        val uri = uriResult.getOrThrow()
                        cameraFile = file
                        cameraUri = uri
                        coverError = null
                        if (runCatching { takePicture.launch(uri) }.isFailure) {
                            file.delete()
                            cameraFile = null
                            cameraUri = null
                            coverError = "No pudimos iniciar la cámara. Puedes elegir una imagen del dispositivo."
                        }
                    },
                    enabled = !processingCover,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Tomar foto")
                }
                if (processingCover) Text("Preparando la imagen…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                coverError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, author, category, selectedCover?.bytes) },
                enabled = title.isNotBlank() && author.isNotBlank() && category.isNotBlank() && !processingCover
            ) { Text("Guardar título") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun CatalogEmptyState(title: String, message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (actionLabel != null && onAction != null) OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
