package mx.edu.utez.bibliotecanfc.ui

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import mx.edu.utez.bibliotecanfc.data.BookEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun BookImageEditorDialog(
    book: BookEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, String, ByteArray?, Boolean) -> Unit
) {
    var title by rememberSaveable(book.id) { mutableStateOf(book.title) }
    var author by rememberSaveable(book.id) { mutableStateOf(book.author) }
    var category by rememberSaveable(book.id) { mutableStateOf(book.category) }
    var selectedCover by remember { mutableStateOf<EncodedCover?>(null) }
    var removeCurrentCover by rememberSaveable(book.id) { mutableStateOf(false) }
    var coverError by remember { mutableStateOf<String?>(null) }
    var processingCover by remember { mutableStateOf(false) }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coverCacheRevision by BookCoverCache.revision.collectAsState()
    val hasCurrentCover = remember(book.id, coverCacheRevision) {
        BookCoverCache.contains(book.id) && BookCoverCache.get(book.id) != null
    }

    fun processImage(uri: Uri, temporaryFile: File? = null) {
        processingCover = true
        coverError = null
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { CoverImageUtils.readAndCompress(context, uri) }
            }
            selectedCover = result.getOrNull()
            coverError = result.exceptionOrNull()?.let { error ->
                Log.e("LibroNFC", "Falló el procesamiento de portada (${error.javaClass.simpleName})", error)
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
        title = { Text("Editar libro") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Título") }, singleLine = true)
                OutlinedTextField(author, { author = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Autor") }, singleLine = true)
                OutlinedTextField(category, { category = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Categoría") }, singleLine = true)
                Text("Portada (opcional)", style = MaterialTheme.typography.titleSmall)
                when {
                    selectedCover != null -> RemovableCoverPreview(
                        modifier = Modifier.size(width = 96.dp, height = 128.dp),
                        onRemove = { selectedCover = null; coverError = null }
                    ) {
                        Image(
                            bitmap = selectedCover!!.preview,
                            contentDescription = "Vista previa de la nueva portada",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().size(width = 96.dp, height = 128.dp).clip(RoundedCornerShape(10.dp))
                        )
                    }
                    removeCurrentCover -> BookCover(book.title, book.id.toInt(), Modifier.size(width = 96.dp, height = 128.dp), bookId = null)
                    hasCurrentCover -> RemovableCoverPreview(
                        modifier = Modifier.size(width = 96.dp, height = 128.dp),
                        onRemove = { removeCurrentCover = true }
                    ) {
                        BookCover(book.title, book.id.toInt(), Modifier.size(width = 96.dp, height = 128.dp), bookId = book.id)
                    }
                    else -> BookCover(book.title, book.id.toInt(), Modifier.size(width = 96.dp, height = 128.dp), bookId = book.id)
                }
                Text(
                    when {
                        removeCurrentCover && selectedCover == null -> "Sin portada. Elige una imagen para agregarla."
                        selectedCover != null || hasCurrentCover -> "Toca la X sobre la imagen para quitarla; los cambios se aplican al guardar."
                        else -> "Este libro no tiene portada. Puedes agregar una imagen o tomar una foto."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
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
                    Text(if (selectedCover == null) "Elegir imagen" else "Cambiar imagen")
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
                onClick = { onSave(title, author, category, selectedCover?.bytes, removeCurrentCover) },
                enabled = title.isNotBlank() && author.isNotBlank() && category.isNotBlank() && !processingCover
            ) { Text("Guardar cambios") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
