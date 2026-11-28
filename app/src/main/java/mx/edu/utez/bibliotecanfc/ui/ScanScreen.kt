package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.NfcAction
import mx.edu.utez.bibliotecanfc.TransactionMode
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
    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Escanear libro", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Acerca el teléfono a la etiqueta NFC y confirma la operación antes de guardar.", color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == TransactionMode.BORROW, onClick = { onModeSelected(TransactionMode.BORROW) }, label = { Text("Solicitar") })
            FilterChip(selected = mode == TransactionMode.RETURN, onClick = { onModeSelected(TransactionMode.RETURN) }, label = { Text("Devolver") })
        }

        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Contactless, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.height(70.dp))
                Text(if (mode == TransactionMode.BORROW) "Solicitar préstamo" else "Registrar devolución", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Acerca el celular al Tag NFC del libro", style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onStartScan, enabled = nfcAction == NfcAction.Idle, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Contactless, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (nfcAction == NfcAction.ReadBook) "Buscando etiqueta…" else "Iniciar escaneo NFC")
                }
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Si tu teléfono tiene acelerómetro, sacúdelo para actualizar la información local.", style = MaterialTheme.typography.bodySmall)
            }
        }

        message?.let {
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(14.dp)) {
                Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        scannedBook?.let { book ->
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCover(book.title, book.id.toInt(), Modifier.width(72.dp).height(92.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(book.author)
                        Text(if (book.available) "Disponible" else "Actualmente prestado", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button(onClick = onConfirm, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(if (mode == TransactionMode.BORROW) "Confirmar préstamo" else "Confirmar devolución")
                }
            }
        }
    }
}
