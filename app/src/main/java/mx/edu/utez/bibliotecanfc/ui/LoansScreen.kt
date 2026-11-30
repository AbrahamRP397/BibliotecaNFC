package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.data.LoanSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LoansScreen(
    loans: List<LoanSummary>,
    canViewAllLoans: Boolean,
    filterStudent: String?,
    onShowAll: () -> Unit
) {
    var filter by rememberSaveable { mutableStateOf("Activos") }
    var selectedLoan by remember { mutableStateOf<LoanSummary?>(null) }
    val now = System.currentTimeMillis()
    val filtered = loans.filter { loan ->
        when (filter) {
            "Activos" -> loan.isActive
            "Devueltos" -> !loan.isActive
            else -> true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (canViewAllLoans) "Historial de préstamos" else "Mis préstamos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                when {
                    filterStudent != null -> "Movimientos de la matrícula $filterStudent"
                    canViewAllLoans -> "Consulta el estado y los detalles de cada préstamo."
                    else -> "Revisa tus libros y sus fechas de devolución."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (canViewAllLoans && filterStudent != null) {
                OutlinedButton(onClick = onShowAll, shape = RoundedCornerShape(14.dp)) { Text("Ver historial completo") }
            }
            LibraryFilterMenuButton(
                groups = listOf(LibraryFilterGroup("Estado del préstamo", filter, listOf(
                    LibraryFilterOption("Activos", "Activos"),
                    LibraryFilterOption("Devueltos", "Devueltos"),
                    LibraryFilterOption("Todos", "Todos")
                ))),
                activeFilterCount = if (filter == "Todos") 0 else 1,
                onOptionSelected = { _, value -> filter = value ?: "Activos" },
                onClearFilters = { filter = "Todos" },
                modifier = Modifier.fillMaxWidth()
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            androidx.compose.material3.Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(if (filter == "Devueltos") "No hay devoluciones en este historial." else "No hay préstamos para mostrar.", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2)
                            Text("Cuando haya movimientos, aparecerán aquí.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2)
                        }
                    }
                }
            }
            items(filtered, key = { "${it.id}-${it.copyId}-${it.borrowedAtMillis}" }) { loan ->
                LoanHistoryCard(loan = loan, canViewAllLoans = canViewAllLoans, now = now) { selectedLoan = loan }
            }
        }
    }

    selectedLoan?.let { loan ->
        LoanDetailDialog(loan = loan, canViewAllLoans = canViewAllLoans, onDismiss = { selectedLoan = null })
    }
}

@Composable
private fun LoanHistoryCard(loan: LoanSummary, canViewAllLoans: Boolean, now: Long, onOpen: () -> Unit) {
    val overdue = loan.isActive && loan.dueAtMillis <= now
    val status = when {
        !loan.isActive -> "Devuelto"
        overdue -> "Vencido"
        else -> "Activo"
    }
    Card(onClick = onOpen, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 106.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BookCover(loan.bookTitle, loan.bookId.toInt(), Modifier.width(58.dp).height(74.dp), bookId = loan.bookId)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(loan.bookTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(loan.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Ejemplar · ${loan.copyId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                if (canViewAllLoans) Text("Matrícula · ${loan.borrowerId}", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (loan.isActive) "Entrega · ${date(loan.dueAtMillis)}" else "Devuelto · ${date(loan.returnedAtMillis ?: loan.dueAtMillis)}", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            StatusChip(status, overdue)
        }
    }
}

@Composable
private fun StatusChip(status: String, overdue: Boolean) {
    Surface(color = when (status) {
        "Vencido" -> MaterialTheme.colorScheme.errorContainer
        "Devuelto" -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }, shape = RoundedCornerShape(10.dp)) {
        Text(status, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun LoanDetailDialog(loan: LoanSummary, canViewAllLoans: Boolean, onDismiss: () -> Unit) {
    val overdue = loan.isActive && loan.dueAtMillis <= System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Detalle del préstamo") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(loan.bookTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Autor: ${loan.author}")
                Text("Ejemplar: ${loan.copyId}")
                if (canViewAllLoans) Text("Matrícula del alumno: ${loan.borrowerId}")
                Text("Estado: ${if (!loan.isActive) "Devuelto" else if (overdue) "Vencido" else "Activo"}")
                loan.borrowedAtMillis?.let { Text("Fecha de préstamo: ${date(it)}") }
                    ?: Text("Fecha de préstamo: no disponible")
                Text("Fecha límite: ${date(loan.dueAtMillis)}")
                loan.returnedAtMillis?.let { Text("Fecha de devolución: ${date(it)}") }
                loan.conditionStatus?.let { status ->
                    Text("Condición al devolver: ${if (status.equals("GOOD", true)) "Buen estado" else "Con daño o detalles"}")
                }
                loan.observations?.takeIf { it.isNotBlank() }?.let { Text("Observaciones: $it") }
                loan.returnedBy?.let { Text("Registró devolución: $it") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

private fun date(millis: Long): String = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis))
