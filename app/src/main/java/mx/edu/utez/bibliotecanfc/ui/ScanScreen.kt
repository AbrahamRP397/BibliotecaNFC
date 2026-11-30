package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.data.BookDto
import mx.edu.utez.bibliotecanfc.data.CopyDto
import mx.edu.utez.bibliotecanfc.presentation.NfcAction
import mx.edu.utez.bibliotecanfc.presentation.ReturnCondition
import mx.edu.utez.bibliotecanfc.presentation.TransactionMode

@Composable
fun ScanScreen(
    mode: TransactionMode,
    isLibrarian: Boolean,
    nfcAction: NfcAction,
    scannedCopy: CopyDto?,
    scannedBook: BookDto?,
    returnReceipt: String?,
    onStartScan: () -> Unit,
    onConfirm: () -> Unit,
    onConfirmReturn: (String, String) -> Unit,
    onCancel: () -> Unit
) {
    var condition by rememberSaveable(scannedCopy?.id) { mutableStateOf(ReturnCondition.GOOD.wireValue) }
    var observations by rememberSaveable(scannedCopy?.id) { mutableStateOf("") }
    val isReading = nfcAction == NfcAction.ReadCopy
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(if (isLibrarian) "Registrar devolución" else "Solicitar ejemplar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(if (isLibrarian) "Escanea una etiqueta única y registra la condición física antes de completar la devolución." else "Escanea el ejemplar físico que deseas solicitar.", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Surface(color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .12f), shape = RoundedCornerShape(24.dp)) {
                    Icon(Icons.Default.Contactless, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(20.dp).height(46.dp))
                }
                Text(if (isReading) "Acerca el teléfono a la etiqueta" else "Listo para escanear", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                Text(if (isLibrarian) "Cada etiqueta está vinculada a un ejemplar físico único." else "Cada etiqueta identifica un ejemplar; las existencias del título no sustituyen su estado individual.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimary, maxLines = 3)
                Button(
                    onClick = onStartScan,
                    enabled = !isReading,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onPrimary,
                        contentColor = MaterialTheme.colorScheme.primary,
                        disabledContainerColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.Nfc, contentDescription = null); Spacer(Modifier.width(8.dp)); Text(if (isReading) "Buscando etiqueta…" else "Iniciar escaneo")
                }
                if (isReading) OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)
                ) { Text("Cancelar") }
            }
        }
        if (scannedCopy != null && scannedBook != null) {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        BookCover(scannedBook.title, scannedBook.id.toInt(), Modifier.width(70.dp).height(92.dp), bookId = scannedBook.id)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Ejemplar ${scannedCopy.id}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(scannedBook.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(scannedBook.author, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (scannedCopy.available) "Disponible" else "Actualmente prestado", style = MaterialTheme.typography.labelMedium)
                            if (isLibrarian && !scannedCopy.available && !scannedCopy.borrowerId.isNullOrBlank()) {
                                Text("Matrícula del prestatario: ${scannedCopy.borrowerId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (isLibrarian) {
                        Text("Condición al recibir", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().selectable(selected = condition == ReturnCondition.GOOD.wireValue, role = Role.RadioButton, onClick = { condition = ReturnCondition.GOOD.wireValue }),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = condition == ReturnCondition.GOOD.wireValue, onClick = null)
                            Text("Buen estado", modifier = Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().selectable(selected = condition == ReturnCondition.DAMAGED.wireValue, role = Role.RadioButton, onClick = { condition = ReturnCondition.DAMAGED.wireValue }),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = condition == ReturnCondition.DAMAGED.wireValue, onClick = null)
                            Text("Con daño o detalles", modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(value = observations, onValueChange = { observations = it }, modifier = Modifier.fillMaxWidth(),
                            label = { Text(if (condition == ReturnCondition.DAMAGED.wireValue) "Observaciones (obligatorio)" else "Observaciones (opcional)") },
                            placeholder = { Text("Ej.: manchado, pintado, maltratado") }, minLines = 2, maxLines = 4)
                        Text("La devolución solo se confirma al enviar esta condición y observaciones.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { onConfirmReturn(condition, observations) }, enabled = scannedCopy.available.not() && (condition != ReturnCondition.DAMAGED.wireValue || observations.isNotBlank()), modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(15.dp)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Confirmar devolución")
                        }
                        if (scannedCopy.available) Text("Este ejemplar ya figura disponible; no se enviará una devolución duplicada.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    } else {
                        if (!scannedCopy.available) Text("Este ejemplar ya está prestado.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = onConfirm, enabled = scannedCopy.available, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(15.dp)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Confirmar solicitud")
                        }
                    }
                }
            }
        } else if (!returnReceipt.isNullOrBlank()) {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Devolución completada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(returnReceipt, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (scannedCopy != null) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(15.dp)) {
                Text("No se pudieron cargar los datos completos del ejemplar. Escanea de nuevo o revisa la conexión.", modifier = Modifier.fillMaxWidth().padding(13.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
