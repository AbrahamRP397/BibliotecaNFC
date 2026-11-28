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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.data.StudentDto

@Composable
fun StudentsScreen(
    students: List<StudentDto>,
    onAddStudent: (String, String, String) -> Unit,
    onUpdateStudent: (StudentDto, String, Boolean, String) -> Unit,
    onDeactivateStudent: (StudentDto) -> Unit,
    onOpenHistory: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf("Todos") }
    var showAddDialog by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<StudentDto?>(null) }
    var editing by remember { mutableStateOf<StudentDto?>(null) }
    var deactivating by remember { mutableStateOf<StudentDto?>(null) }
    val filtered = students.filter { student ->
        val textMatch = query.isBlank() || student.matricula.contains(query, true) || student.fullName.contains(query, true)
        val statusMatch = when (activeFilter) {
            "Activos" -> student.active
            "Inactivos" -> !student.active
            else -> true
        }
        textMatch && statusMatch
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Alumnos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Administra cuentas y consulta su historial.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Agregar alumno", tint = MaterialTheme.colorScheme.primary)
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Buscar por nombre o matrícula") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Todos", "Activos", "Inactivos").forEach { option ->
                    androidx.compose.material3.FilterChip(selected = activeFilter == option, onClick = { activeFilter = option }, label = { Text(option) })
                }
            }
            Text("${filtered.size} ${if (filtered.size == 1) "alumno" else "alumnos"}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(if (query.isBlank()) "Aún no hay alumnos registrados" else "No encontramos alumnos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(if (query.isBlank()) "Agrega una cuenta para que pueda ingresar a la app." else "Prueba con otro nombre o matrícula.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (query.isBlank()) Button(onClick = { showAddDialog = true }) { Text("Agregar alumno") }
                        }
                    }
                }
            }
            items(filtered, key = { it.id }) { student ->
                StudentCard(
                    student = student,
                    onOpen = { selected = student },
                    onHistory = { onOpenHistory(student.matricula) },
                    onEdit = { editing = student },
                    onDeactivate = { deactivating = student }
                )
            }
        }
    }

    if (showAddDialog) {
        AddStudentDialog(onDismiss = { showAddDialog = false }) { matricula, name, password ->
            onAddStudent(matricula, name, password)
            showAddDialog = false
        }
    }
    selected?.let { student ->
        StudentDetailDialog(
            student = student,
            onDismiss = { selected = null },
            onHistory = { selected = null; onOpenHistory(student.matricula) },
            onEdit = { selected = null; editing = student }
        )
    }
    editing?.let { student ->
        EditStudentDialog(student, onDismiss = { editing = null }) { name, active, newPassword ->
            onUpdateStudent(student, name, active, newPassword)
            editing = null
        }
    }
    deactivating?.let { student ->
        AlertDialog(
            onDismissRequest = { deactivating = null },
            title = { Text("Desactivar cuenta") },
            text = { Text("${student.fullName} ya no podrá iniciar sesión. Su historial de préstamos se conservará.") },
            confirmButton = {
                TextButton(onClick = { onDeactivateStudent(student); deactivating = null }) { Text("Desactivar") }
            },
            dismissButton = { TextButton(onClick = { deactivating = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun StudentCard(student: StudentDto, onOpen: () -> Unit, onHistory: () -> Unit, onEdit: () -> Unit, onDeactivate: () -> Unit) {
    Card(onClick = onOpen, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(student.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Matrícula · ${student.matricula}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(color = if (student.active) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                    Text(if (student.active) "Activo" else "Inactivo", modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
                }
            }
            Text("${student.activeLoanCount} préstamos activos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onHistory, modifier = Modifier.weight(1f), shape = RoundedCornerShape(13.dp)) {
                    Icon(Icons.Default.History, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Historial")
                }
                TextButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Editar") }
                if (student.active) TextButton(onClick = onDeactivate, modifier = Modifier.weight(1f)) { Text("Desactivar") }
            }
        }
    }
}

@Composable
private fun StudentDetailDialog(student: StudentDto, onDismiss: () -> Unit, onHistory: () -> Unit, onEdit: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Datos del alumno") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(student.fullName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Matrícula: ${student.matricula}")
                Text("Cuenta: ${if (student.active) "Activa" else "Inactiva"}")
                Text("Préstamos activos: ${student.activeLoanCount}")
            }
        },
        confirmButton = { TextButton(onClick = onHistory) { Text("Ver historial") } },
        dismissButton = { TextButton(onClick = onEdit) { Text("Editar") } }
    )
}

@Composable
private fun AddStudentDialog(onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var matricula by rememberSaveable { mutableStateOf("") }
    var fullName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    val valid = matricula.isNotBlank() && fullName.isNotBlank() && password.length >= 12 && password == confirmPassword
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar alumno") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(matricula, { matricula = it }, label = { Text("Matrícula") }, singleLine = true)
                OutlinedTextField(fullName, { fullName = it }, label = { Text("Nombre completo") }, singleLine = true)
                OutlinedTextField(password, { password = it }, label = { Text("Contraseña inicial") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(confirmPassword, { confirmPassword = it }, label = { Text("Confirmar contraseña") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                Text("La contraseña debe tener al menos 12 caracteres. Compártela directamente con el alumno.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (confirmPassword.isNotEmpty() && password != confirmPassword) Text("Las contraseñas no coinciden.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(matricula, fullName, password) }, enabled = valid) { Text("Guardar alumno") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun EditStudentDialog(student: StudentDto, onDismiss: () -> Unit, onSave: (String, Boolean, String) -> Unit) {
    var fullName by rememberSaveable(student.matricula) { mutableStateOf(student.fullName) }
    var active by rememberSaveable(student.matricula) { mutableStateOf(student.active) }
    var newPassword by rememberSaveable(student.matricula) { mutableStateOf("") }
    val valid = fullName.isNotBlank() && (newPassword.isBlank() || newPassword.length >= 12)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar alumno") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Matrícula · ${student.matricula}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(fullName, { fullName = it }, label = { Text("Nombre completo") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = active, onCheckedChange = { active = it })
                    Text("Cuenta activa")
                }
                OutlinedTextField(newPassword, { newPassword = it }, label = { Text("Nueva contraseña (opcional)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                Text("Si cambias la contraseña, debe tener al menos 12 caracteres.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(fullName, active, newPassword) }, enabled = valid) { Text("Guardar cambios") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
