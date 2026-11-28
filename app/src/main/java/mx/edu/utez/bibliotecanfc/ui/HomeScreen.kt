package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import mx.edu.utez.bibliotecanfc.presentation.UserRole
import mx.edu.utez.bibliotecanfc.data.BookEntity
import mx.edu.utez.bibliotecanfc.data.LoanSummary
import mx.edu.utez.bibliotecanfc.data.StudentDto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    userId: String,
    role: UserRole,
    books: List<BookEntity>,
    loans: List<LoanSummary>,
    students: List<StudentDto>,
    discoveredBook: BookEntity?,
    onOpenCatalog: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenLoans: () -> Unit,
    onOpenStudents: () -> Unit,
    onDiscoverBook: () -> Unit,
    onRefresh: () -> Unit
) {
    val activeLoans = loans.filter { it.isActive }
    val myActiveLoans = activeLoans.filter { it.borrowerId.equals(userId, ignoreCase = true) }

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
                Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (role == UserRole.ADMIN) "PANEL DE BIBLIOTECA" else "TU ESPACIO DE LECTURA", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.76f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                        if (role == UserRole.ADMIN) "Hola, administrador" else "Hola, $userId",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        if (role == UserRole.ADMIN) "Todo lo que necesitas para organizar la biblioteca." else "Encuentra un libro y disfruta tu próxima lectura.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                    )
                }
            }
        }

        if (role == UserRole.ADMIN) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SummaryTile("Libros", books.size.toString(), Modifier.weight(1f), "en catálogo")
                    SummaryTile("Préstamos activos", activeLoans.size.toString(), Modifier.weight(1f), "por devolver")
                    SummaryTile("Alumnos", students.size.toString(), Modifier.weight(1f), "registrados")
                }
            }
            item {
                SectionHeading("Accesos rápidos", "Administra las tareas del día")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickActionCard("Libros", "Altas y etiquetas", Icons.Default.LibraryBooks, MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f), onOpenCatalog)
                    QuickActionCard("Alumnos", "Cuentas y datos", Icons.Default.PeopleAlt, MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f), onOpenStudents)
                }
                OutlinedButton(onClick = onOpenLoans, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Default.History, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Consultar historial de préstamos")
                }
            }
            item {
                SectionHeading("Préstamos activos", "Libros que están fuera de la biblioteca")
            }
            if (activeLoans.isEmpty()) {
                item { EmptyState("Todo al día", "No hay préstamos activos en este momento.") }
            } else {
                items(activeLoans.take(4), key = { "admin-${it.id}" }) { loan -> AdminLoanPreview(loan) }
                if (activeLoans.size > 4) {
                    item {
                        OutlinedButton(onClick = onOpenLoans, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp)) {
                            Text("Ver todos los préstamos")
                        }
                    }
                }
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SummaryTile("En catálogo", books.size.toString(), Modifier.weight(1f), "libros")
                    SummaryTile("Mis préstamos", myActiveLoans.size.toString(), Modifier.weight(1f), "activos")
                }
            }
            item {
                SectionHeading("¿Qué te gustaría hacer?", "")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickActionCard("Ver catálogo", "Busca por título o autor", Icons.Default.Search, MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f), onOpenCatalog)
                    QuickActionCard("Escanear libro", "Solicitar o devolver", Icons.Default.Contactless, MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f), onOpenScan)
                }
            }
            item { SurpriseReadingCard(discoveredBook = discoveredBook, onDiscoverBook = onDiscoverBook) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SectionHeading("Mis libros prestados", "Recuerda devolverlos a tiempo")
                    }
                    OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualizar")
                    }
                }
            }
            if (myActiveLoans.isEmpty()) {
                item { EmptyState("Aún no tienes préstamos", "Explora el catálogo para encontrar tu próxima lectura.") }
            } else {
                items(myActiveLoans.take(5), key = { "student-${it.id}" }) { loan -> StudentLoanPreview(loan) }
                if (myActiveLoans.size > 5) {
                    item {
                        OutlinedButton(onClick = onOpenLoans, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp)) {
                            Text("Ver mis préstamos")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurpriseReadingCard(discoveredBook: BookEntity?, onDiscoverBook: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("LECTURA SORPRESA", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Sal de tu rutina", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Descubre un libro disponible, priorizando temas que aún no has explorado.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (discoveredBook != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    BookCover(discoveredBook.title, discoveredBook.id.toInt(), Modifier.width(68.dp).height(88.dp), bookId = discoveredBook.id)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(discoveredBook.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(discoveredBook.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(discoveredBook.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Button(onClick = onDiscoverBook, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text(if (discoveredBook == null) "Sorpréndeme" else "Dame otra sugerencia")
            }
            Text("También puedes agitar tu teléfono para descubrir otra lectura.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier, caption: String) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuickActionCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = color)) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StudentLoanPreview(loan: LoanSummary) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BookCover(loan.bookTitle, loan.bookId.toInt(), Modifier.width(58.dp).height(74.dp), bookId = loan.bookId)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(loan.bookTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(loan.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (loan.dueAtMillis <= System.currentTimeMillis()) {
                    Text("Vencido · devuélvelo para pedir otro libro", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                } else {
                    StatusPill("Devolver antes del ${formatDate(loan.dueAtMillis)}")
                }
            }
        }
    }
}

@Composable
private fun AdminLoanPreview(loan: LoanSummary) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BookCover(loan.bookTitle, loan.bookId.toInt(), Modifier.width(48.dp).height(62.dp), bookId = loan.bookId)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(loan.bookTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Alumno · ${loan.borrowerId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Entrega: ${formatDate(loan.dueAtMillis)}", style = MaterialTheme.typography.labelSmall)
            }
                StatusPill(if (loan.dueAtMillis <= System.currentTimeMillis()) "Vencido" else "Activo", overdue = loan.dueAtMillis <= System.currentTimeMillis())
        }
    }
}

@Composable
private fun StatusPill(label: String, overdue: Boolean = false) {
    Surface(color = if (overdue) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(10.dp)) {
        Text(label, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun EmptyState(title: String, description: String) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(Icons.Default.LibraryBooks, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatDate(millis: Long): String = SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(millis))
