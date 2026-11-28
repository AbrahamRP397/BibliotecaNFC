package mx.edu.utez.bibliotecanfc.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.data.LoanSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LoansScreen(
    loans: List<LoanSummary>,
    isAdmin: Boolean,
    onReturnWithNfc: () -> Unit
) {
    var filter by rememberSaveable { mutableStateOf("Activos") }
    val now = System.currentTimeMillis()
    val filtered = loans.filter { loan ->
        when (filter) {
            "Activos" -> loan.isActive
            "Devueltos" -> !loan.isActive
            else -> true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(if (isAdmin) "Gestión de préstamos" else "Mi historial", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                if (isAdmin) "Consulta los préstamos y registra las devoluciones con NFC." else "Consulta el estado y las fechas de tus libros.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                listOf("Activos", "Devueltos", "Todos").forEach { option ->
                    FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option) })
                }
            }
            if (isAdmin && loans.any { it.isActive }) {
                Button(onClick = onReturnWithNfc, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    androidx.compose.material3.Icon(Icons.Default.Contactless, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Registrar devolución con NFC")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (filter == "Devueltos") "No hay devoluciones en el historial." else "No hay préstamos para mostrar.", fontWeight = FontWeight.SemiBold)
                            Text("Los movimientos registrados en el servidor aparecerán aquí.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            items(filtered, key = { it.id }) { loan ->
                LoanHistoryCard(loan = loan, isAdmin = isAdmin, now = now)
            }
        }
    }
}

@Composable
private fun LoanHistoryCard(loan: LoanSummary, isAdmin: Boolean, now: Long) {
    val overdue = loan.isActive && loan.dueAtMillis < now
    val status = when {
        !loan.isActive -> "Devuelto"
        overdue -> "Vencido"
        else -> "Activo"
    }
    val statusColor = when {
        !loan.isActive -> MaterialTheme.colorScheme.secondaryContainer
        overdue -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(loan.bookTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(loan.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(color = statusColor, shape = RoundedCornerShape(10.dp)) {
                    Text(status, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (isAdmin) Text("Matrícula: ${loan.borrowerId}", style = MaterialTheme.typography.bodySmall)
            Text(
                loan.borrowedAtMillis?.let { "Préstamo: ${dateFormat.format(Date(it))}" } ?: "Fecha de préstamo no disponible en Room",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                if (loan.returnedAtMillis == null) "Fecha límite: ${dateFormat.format(Date(loan.dueAtMillis))}"
                else "Devuelto: ${dateFormat.format(Date(loan.returnedAtMillis))}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
