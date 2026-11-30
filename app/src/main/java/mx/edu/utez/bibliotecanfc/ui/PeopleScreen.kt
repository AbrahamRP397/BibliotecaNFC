package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.data.StaffDto
import mx.edu.utez.bibliotecanfc.data.StudentDto
import mx.edu.utez.bibliotecanfc.presentation.UserRole
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PeopleScreen(
    role: UserRole,
    students: List<StudentDto>,
    staff: List<StaffDto>,
    onAddStudent: (String, String, String) -> Unit,
    onUpdateStudent: (StudentDto, String, Boolean, String) -> Unit,
    onDeactivateStudent: (StudentDto) -> Unit,
    onOpenHistory: (String) -> Unit,
    onAddStaff: (String, String, String, String) -> Unit,
    onUpdateStaff: (StaffDto, String, Boolean, String) -> Unit,
    onRefreshStaff: () -> Unit
) {
    var selectedSection by rememberSaveable(role) { mutableStateOf("Alumnos") }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (role == UserRole.ADMIN) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Alumnos", "Personal").forEach { section ->
                    FilterChip(selected = selectedSection == section, onClick = { selectedSection = section }, label = { Text(section) }, leadingIcon = {
                        Icon(if (section == "Alumnos") Icons.Default.PeopleAlt else Icons.Default.Badge, contentDescription = null)
                    })
                }
            }
        }
        Text(
            if (role == UserRole.ADMIN) "Registra alumnos en Alumnos y cuentas de administración o bibliotecarios en Personal."
            else "Registra, actualiza y consulta el historial de alumnos.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (selectedSection == "Alumnos" || role != UserRole.ADMIN) {
            StudentsScreen(students, onAddStudent, onUpdateStudent, onDeactivateStudent, onOpenHistory, modifier = Modifier.weight(1f))
        } else {
            StaffScreen(staff, onAddStaff, onUpdateStaff, onRefreshStaff, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StaffScreen(
    staff: List<StaffDto>,
    onAddStaff: (String, String, String, String) -> Unit,
    onUpdateStaff: (StaffDto, String, Boolean, String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf("Todos") }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StaffDto?>(null) }
    val filtered = staff.filter { person ->
        val queryMatches = query.isBlank() || person.username.contains(query, true) || person.fullName.contains(query, true)
        val statusMatches = when (activeFilter) { "Activos" -> person.active; "Inactivos" -> !person.active; else -> true }
        queryMatches && statusMatches
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(Modifier.padding(top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Personal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Administra cuentas de administración y bibliotecarios.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Actualizar personal") }
                IconButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, contentDescription = "Agregar personal", tint = MaterialTheme.colorScheme.primary) }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Buscar personal") }, placeholder = { Text("Nombre o usuario") }, singleLine = true, shape = RoundedCornerShape(16.dp)
            )
            LibraryFilterMenuButton(
                groups = listOf(LibraryFilterGroup("Estado de la cuenta", activeFilter, listOf(
                    LibraryFilterOption("Todos", "Todos"),
                    LibraryFilterOption("Activos", "Activos"),
                    LibraryFilterOption("Inactivos", "Inactivos")
                ))),
                activeFilterCount = if (activeFilter == "Todos") 0 else 1,
                onOptionSelected = { _, value -> activeFilter = value ?: "Todos" },
                onClearFilters = { activeFilter = "Todos" },
                modifier = Modifier.fillMaxWidth()
            )
            Text("${filtered.size} ${if (filtered.size == 1) "cuenta" else "cuentas"}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                when { staff.isEmpty() -> "Aún no hay personal registrado"; query.isNotBlank() -> "No encontramos cuentas"; else -> "No hay cuentas en este filtro" },
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                            )
                            Text(
                                when { staff.isEmpty() -> "Agrega una cuenta para otro administrador o bibliotecario."; query.isNotBlank() -> "Prueba con otro nombre o usuario."; else -> "Cambia el filtro de estado o restablece los filtros." },
                                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
                            )
                            if (staff.isEmpty()) Button(onClick = { showAdd = true }) { Text("Agregar personal") }
                            else OutlinedButton(onClick = { query = ""; activeFilter = "Todos" }) { Text("Restablecer filtros") }
                        }
                    }
                }
            }
            items(filtered, key = { it.username }) { person ->
                StaffCard(person, onEdit = { editing = person })
            }
        }
    }
    if (showAdd) AddStaffDialog(onDismiss = { showAdd = false }) { username, name, role, password ->
        onAddStaff(username, name, role, password)
        showAdd = false
    }
    editing?.let { person ->
        EditStaffDialog(person, onDismiss = { editing = null }) { name, active, newPassword ->
            onUpdateStaff(person, name, active, newPassword)
            editing = null
        }
    }
}

@Composable
private fun StaffCard(person: StaffDto, onEdit: () -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Default.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(11.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(person.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Usuario · ${person.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Surface(color = if (person.active) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                    Text(if (person.active) "Activo" else "Inactivo", modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (person.role == "ADMIN") "Administración" else "Bibliotecario", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                Text("Desde ${formatStaffDate(person.createdAtMillis)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) { Text("Editar cuenta") }
        }
    }
}

@Composable
private fun AddStaffDialog(onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var username by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("LIBRARIAN") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val valid = username.isNotBlank() && fullName.isNotBlank() && password.length >= 12 && password == confirmPassword
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar personal") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Crea una cuenta individual para un administrador o bibliotecario.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(username, { username = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Usuario") }, singleLine = true)
                OutlinedTextField(fullName, { fullName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nombre completo") }, singleLine = true)
                Text("Tipo de cuenta", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ADMIN" to "Administrador", "LIBRARIAN" to "Bibliotecario").forEach { (value, label) ->
                        FilterChip(selected = role == value, onClick = { role = value }, label = { Text(label) })
                    }
                }
                OutlinedTextField(password, { password = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Contraseña inicial") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(confirmPassword, { confirmPassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Confirmar contraseña") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                Text("La contraseña debe tener al menos 12 caracteres. Compártela directamente con la persona.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (confirmPassword.isNotEmpty() && password != confirmPassword) Text("Las contraseñas no coinciden.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(username, fullName, role, password) }, enabled = valid) { Text("Crear cuenta") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun EditStaffDialog(person: StaffDto, onDismiss: () -> Unit, onSave: (String, Boolean, String) -> Unit) {
    var fullName by remember(person.username) { mutableStateOf(person.fullName) }
    var active by remember(person.username) { mutableStateOf(person.active) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val valid = fullName.isNotBlank() && (newPassword.isBlank() || (newPassword.length >= 12 && newPassword == confirmPassword))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar cuenta") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Usuario · ${person.username}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (person.role == "ADMIN") "Administración" else "Bibliotecario", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(fullName, { fullName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nombre completo") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = active, onCheckedChange = { active = it })
                    Text("Cuenta activa")
                }
                Text("Al desactivar la cuenta, esa persona ya no podrá iniciar sesión.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(newPassword, { newPassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nueva contraseña (opcional)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                if (newPassword.isNotBlank()) {
                    OutlinedTextField(confirmPassword, { confirmPassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Confirmar nueva contraseña") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Text("La nueva contraseña debe tener al menos 12 caracteres.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (confirmPassword.isNotEmpty() && newPassword != confirmPassword) Text("Las contraseñas no coinciden.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(fullName, active, newPassword) }, enabled = valid) { Text("Guardar cambios") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

private fun formatStaffDate(millis: Long): String = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis))
