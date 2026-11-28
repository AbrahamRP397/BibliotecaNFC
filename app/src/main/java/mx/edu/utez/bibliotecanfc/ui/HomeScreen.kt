package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.UserRole
import mx.edu.utez.bibliotecanfc.data.BookEntity
import mx.edu.utez.bibliotecanfc.data.LoanSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    userId: String,
    role: UserRole,
    books: List<BookEntity>,
    loans: List<LoanSummary>,
    onOpenCatalog: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenLoans: () -> Unit
) {
    val myLoans = books.filter { !it.available && it.borrowerId == userId }
    LazyColumn(
        modifier = Modifier.padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(if (role == UserRole.ADMIN) "Panel de administración" else "Hola, $userId", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(if (role == UserRole.ADMIN) "Resumen de la biblioteca" else "Mis libros prestados", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (role == UserRole.STUDENT) {
            if (myLoans.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("Aún no tienes préstamos activos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Explora el catálogo para encontrar tu próxima lectura.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(myLoans) { book -> LoanBookCard(book) }
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SummaryTile("Disponibles", books.count { it.available }.toString(), Modifier.weight(1f))
                    SummaryTile("Préstamos activos", loans.count { it.isActive }.toString(), Modifier.weight(1f))
                }
            }
        }

        item {
            Text("Accesos rápidos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Card(
                    onClick = onOpenCatalog,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Icon(Icons.Default.LibraryBooks, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Catálogo completo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Busca por título o autor", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (role == UserRole.STUDENT) {
                    Card(
                        onClick = onOpenScan,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.Icon(Icons.Default.Contactless, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Escanear libro", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Solicitar o devolver por NFC", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    Card(
                        onClick = onOpenScan,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.Icon(Icons.Default.Contactless, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Registrar devolución", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Escanea el libro devuelto", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(onClick = onOpenLoans, modifier = Modifier.fillMaxWidth()) {
                Text(if (role == UserRole.ADMIN) "Abrir gestión de préstamos" else "Ver historial completo")
            }
        }

        item {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp)) {
            Text("Si tu teléfono tiene acelerómetro, agítalo para actualizar desde Spring Boot o conservar la caché Room sin conexión.", modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun LoanBookCard(book: BookEntity) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BookCover(book.title, book.id.toInt(), Modifier.width(64.dp).height(82.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(book.author, style = MaterialTheme.typography.bodyMedium)
                val due = book.dueAtMillis?.let { SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(it)) } ?: "—"
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(10.dp)) {
                    Text("Devolver antes del $due", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
