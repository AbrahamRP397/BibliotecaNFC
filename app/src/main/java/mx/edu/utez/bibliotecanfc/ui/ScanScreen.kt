package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.presentation.NfcAction
import mx.edu.utez.bibliotecanfc.presentation.TransactionMode
import mx.edu.utez.bibliotecanfc.data.BookEntity

@Composable
fun ScanScreen(
    mode: TransactionMode,
    nfcAction: NfcAction,
    scannedBook: BookEntity?,
    message: String?,
    onModeSelected: (TransactionMode) -> Unit,
    onStartScan: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Préstamo y devolución", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Usa la etiqueta del libro para registrar un movimiento.", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == TransactionMode.BORROW, onClick = { onModeSelected(TransactionMode.BORROW) }, label = { Text("Solicitar libro") })
            FilterChip(selected = mode == TransactionMode.RETURN, onClick = { onModeSelected(TransactionMode.RETURN) }, label = { Text("Devolver libro") })
        }

        Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Surface(color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f), shape = RoundedCornerShape(24.dp)) {
                    Icon(Icons.Default.Contactless, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(20.dp).height(46.dp))
                }
                Text(if (nfcAction == NfcAction.ReadBook) "Acerca el teléfono al libro" else "Listo para escanear", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
                Text(
                    if (nfcAction == NfcAction.ReadBook) "Mantén el teléfono cerca de la etiqueta por un momento." else "La etiqueta se encuentra en la portada o contraportada.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.84f),
                    maxLines = 3,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
                Button(onClick = onStartScan, enabled = nfcAction != NfcAction.ReadBook, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Default.Nfc, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (nfcAction == NfcAction.ReadBook) "Buscando etiqueta…" else "Iniciar escaneo")
                }
                if (nfcAction == NfcAction.ReadBook) OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp)) { Text("Cancelar") }
            }
        }

        if (scannedBook != null) {
            val book = scannedBook
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        BookCover(book.title, book.id.toInt(), Modifier.width(70.dp).height(92.dp), bookId = book.id)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Libro encontrado", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(book.author, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (book.available) "Disponible" else "Actualmente prestado", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                    val canConfirm = if (mode == TransactionMode.BORROW) book.available else !book.available
                    if (!canConfirm) {
                        Text(if (mode == TransactionMode.BORROW) "Este libro ya está prestado." else "Este libro no tiene un préstamo activo.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = onConfirm, enabled = canConfirm, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(15.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (mode == TransactionMode.BORROW) "Confirmar préstamo" else "Confirmar devolución")
                    }
                }
            }
        } else if (!message.isNullOrBlank()) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(15.dp)) {
                Text(message, modifier = Modifier.fillMaxWidth().padding(13.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
