package mx.edu.utez.bibliotecanfc.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.presentation.LibraryTab
import mx.edu.utez.bibliotecanfc.presentation.LibraryViewModel
import mx.edu.utez.bibliotecanfc.presentation.UserRole
import mx.edu.utez.bibliotecanfc.R
import kotlinx.coroutines.launch

@Composable
private fun libraryColorScheme(dark: Boolean): ColorScheme {
    val green = colorResource(R.color.library_green_accessible)
    val navy = colorResource(R.color.library_navy)
    val background = colorResource(R.color.library_background)
    return if (dark) darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF64D9BF), onPrimary = androidx.compose.ui.graphics.Color(0xFF00382F),
        secondary = androidx.compose.ui.graphics.Color(0xFFB9C9E5), onSecondary = navy,
        tertiary = androidx.compose.ui.graphics.Color(0xFF64D9BF), background = androidx.compose.ui.graphics.Color(0xFF101820),
        surface = androidx.compose.ui.graphics.Color(0xFF18232D), surfaceVariant = androidx.compose.ui.graphics.Color(0xFF293640),
        secondaryContainer = androidx.compose.ui.graphics.Color(0xFF29394D), tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF19483F),
        error = androidx.compose.ui.graphics.Color(0xFFFFB4AB), errorContainer = androidx.compose.ui.graphics.Color(0xFF5C1712)
    ) else lightColorScheme(
        primary = green, onPrimary = androidx.compose.ui.graphics.Color.White,
        secondary = navy, onSecondary = androidx.compose.ui.graphics.Color.White,
        tertiary = green, background = background, surface = androidx.compose.ui.graphics.Color.White,
        surfaceVariant = androidx.compose.ui.graphics.Color(0xFFE8EEF3), secondaryContainer = androidx.compose.ui.graphics.Color(0xFFE2EAF2),
        tertiaryContainer = androidx.compose.ui.graphics.Color(0xFFD8F0E7), error = androidx.compose.ui.graphics.Color(0xFFB3261E),
        errorContainer = androidx.compose.ui.graphics.Color(0xFFF9DEDC)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryApp(viewModel: LibraryViewModel, darkTheme: Boolean, onDarkThemeChange: (Boolean) -> Unit) {
    MaterialTheme(colorScheme = libraryColorScheme(darkTheme)) {
        val books by viewModel.books.collectAsState()
        val copiesByBook by viewModel.copiesByBook.collectAsState()
        val loans by viewModel.loans.collectAsState()
        val students by viewModel.students.collectAsState()
        val staff by viewModel.staff.collectAsState()
        val userId by viewModel.userId.collectAsState()
        val restoring by viewModel.isRestoringSession.collectAsState()
        val role by viewModel.role.collectAsState()
        val tab by viewModel.tab.collectAsState()
        val mode by viewModel.transactionMode.collectAsState()
        val nfcAction by viewModel.nfcAction.collectAsState()
        val scannedCopy by viewModel.scannedCopy.collectAsState()
        val scannedBook by viewModel.scannedBook.collectAsState()
        val discoveredBook by viewModel.discoveredBook.collectAsState()
        val returnReceipt by viewModel.returnReceipt.collectAsState()
        val message by viewModel.message.collectAsState()
        val connectionStatus by viewModel.connectionStatus.collectAsState()
        val notificationsEnabled by viewModel.loanNotificationsEnabled.collectAsState()
        val loanFilter by viewModel.loanFilterStudent.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.setLoanNotificationsEnabled(true) else scope.launch { snackbar.showSnackbar("No activamos los avisos. Puedes permitirlos en los ajustes del teléfono.") }
        }
        LaunchedEffect(userId, notificationsEnabled) {
            val runtimeGranted = Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (userId != null && notificationsEnabled && (!runtimeGranted || !NotificationManagerCompat.from(context).areNotificationsEnabled())) viewModel.setLoanNotificationsEnabled(false)
        }
        LaunchedEffect(message, userId) {
            if (message != null && userId != null) { snackbar.showSnackbar(message!!); viewModel.clearMessage() }
        }
        if (userId == null && restoring) {
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(); Text("Revisando tu sesión…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (userId == null) LoginScreen(
            message = message,
            onLogin = viewModel::login,
            isError = message != null && connectionStatus in setOf("Revisa tus datos", "Sin conexión")
        )
        else {
            ShakeDetector(onShake = { if (role == UserRole.STUDENT) viewModel.discoverBook() else viewModel.refreshLocalCatalog() })
            val tabs = when (role) {
                UserRole.ADMIN -> listOf(LibraryTab.HOME, LibraryTab.CATALOG, LibraryTab.STUDENTS, LibraryTab.LOANS, LibraryTab.PROFILE)
                UserRole.LIBRARIAN -> listOf(LibraryTab.HOME, LibraryTab.CATALOG, LibraryTab.STUDENTS, LibraryTab.SCAN, LibraryTab.LOANS, LibraryTab.PROFILE)
                UserRole.STUDENT -> listOf(LibraryTab.HOME, LibraryTab.CATALOG, LibraryTab.SCAN, LibraryTab.LOANS, LibraryTab.PROFILE)
            }
            Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) }, topBar = {
                TopAppBar(title = { androidx.compose.foundation.layout.Column {
                    Text("LibroNFC", fontWeight = FontWeight.Bold)
                    Text("${roleLabel(role)} · $connectionStatus", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } }, actions = { IconButton(onClick = viewModel::refreshLocalCatalog) { Icon(Icons.Default.Refresh, contentDescription = "Actualizar información") } })
            }, bottomBar = {
                NavigationBar { tabs.forEach { item ->
                    val selected = tab == item
                    val (label, icon) = when (item) {
                        LibraryTab.HOME -> "Inicio" to Icons.Default.Home
                        LibraryTab.CATALOG -> "Catálogo" to Icons.Default.LibraryBooks
                        LibraryTab.SCAN -> (if (role == UserRole.LIBRARIAN) "Devolver" else "NFC") to Icons.Default.Contactless
                        LibraryTab.STUDENTS -> "Personas" to Icons.Default.PeopleAlt
                        LibraryTab.LOANS -> (if (role == UserRole.STUDENT) "Mis préstamos" else "Historial") to Icons.Default.History
                        LibraryTab.PROFILE -> "Ajustes" to Icons.Default.Settings
                    }
                    NavigationBarItem(selected, { if (item == LibraryTab.SCAN) viewModel.startBookScan() else viewModel.selectTab(item) }, { Icon(icon, contentDescription = label) }, label = { Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) })
                } }
            }) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        LibraryTab.HOME -> HomeScreen(userId.orEmpty(), role, books, loans, students, discoveredBook,
                            onOpenCatalog = { viewModel.selectTab(LibraryTab.CATALOG) }, onOpenScan = viewModel::startBookScan,
                            onOpenLoans = { viewModel.selectTab(LibraryTab.LOANS) }, onOpenStudents = { viewModel.selectTab(LibraryTab.STUDENTS) },
                            onDiscoverBook = viewModel::discoverBook, onRefresh = viewModel::refreshLocalCatalog)
                        LibraryTab.CATALOG -> CatalogScreen(books = books, canManageCatalog = role != UserRole.STUDENT,
                            canAddCopy = role != UserRole.STUDENT, onAddBook = viewModel::addBook,
                            onAddCopy = viewModel::addCopy, copiesByBook = copiesByBook,
                            onLoadCopies = viewModel::loadCopies, onRewriteCopyTag = viewModel::rewriteCopyTag,
                            onUpdateBook = viewModel::updateBook, onDeleteBook = viewModel::deleteBook)
                        LibraryTab.SCAN -> if (role == UserRole.STUDENT || role == UserRole.LIBRARIAN) ScanScreen(
                            mode = mode, isLibrarian = role == UserRole.LIBRARIAN, nfcAction = nfcAction,
                            scannedCopy = scannedCopy, scannedBook = scannedBook, returnReceipt = returnReceipt,
                            onStartScan = viewModel::startBookScan, onConfirm = viewModel::confirmTransaction,
                            onConfirmReturn = viewModel::confirmReturnCondition, onCancel = viewModel::cancelScan
                        )
                        LibraryTab.STUDENTS -> if (role == UserRole.ADMIN || role == UserRole.LIBRARIAN) PeopleScreen(
                            role = role, students = students, staff = staff,
                            onAddStudent = viewModel::addStudent, onUpdateStudent = viewModel::updateStudent,
                            onDeactivateStudent = viewModel::deactivateStudent, onOpenHistory = viewModel::showStudentHistory,
                            onAddStaff = viewModel::addStaff, onUpdateStaff = viewModel::updateStaff,
                            onRefreshStaff = viewModel::refreshStaffList
                        )
                        LibraryTab.LOANS -> LoansScreen(loans, role != UserRole.STUDENT, loanFilter, viewModel::showAllLoans)
                        LibraryTab.PROFILE -> ProfileScreen(userId.orEmpty(), role, connectionStatus, darkTheme, onDarkThemeChange, notificationsEnabled,
                            onLoanNotificationsChange = { enabled ->
                                if (!enabled) viewModel.setLoanNotificationsEnabled(false)
                                else if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else viewModel.setLoanNotificationsEnabled(true)
                            }, onLogout = viewModel::logout)
                    }
                }
            }
        }
    }
}

private fun roleLabel(role: UserRole) = when (role) { UserRole.ADMIN -> "Administración"; UserRole.LIBRARIAN -> "Bibliotecario"; UserRole.STUDENT -> "Alumno" }

@Composable
private fun ProfileScreen(userId: String, role: UserRole, connectionStatus: String, darkTheme: Boolean, onDarkThemeChange: (Boolean) -> Unit, loanNotificationsEnabled: Boolean, onLoanNotificationsChange: (Boolean) -> Unit, onLogout: () -> Unit) {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
        Text("Ajustes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        androidx.compose.material3.Card(Modifier.fillMaxWidth()) { androidx.compose.foundation.layout.Column(Modifier.padding(18.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            Text(roleLabel(role), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(if (role == UserRole.STUDENT) "Matrícula: $userId" else "Usuario: $userId", maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Estado de conexión: $connectionStatus", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }
        androidx.compose.material3.Card(Modifier.fillMaxWidth()) { androidx.compose.foundation.layout.Column(Modifier.padding(18.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            Text("Apariencia", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) { Text("Tema oscuro", fontWeight = FontWeight.Medium); Text("Se guarda solo en este dispositivo.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                Switch(checked = darkTheme, onCheckedChange = onDarkThemeChange)
            }
        } }
        if (role == UserRole.STUDENT) androidx.compose.material3.Card(Modifier.fillMaxWidth()) { androidx.compose.foundation.layout.Column(Modifier.padding(18.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            Text("Avisos de préstamos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Recibe avisos aproximadamente un día antes y al vencimiento.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) { Text("Recordatorios locales", fontWeight = FontWeight.Medium); Text("Puedes desactivarlos cuando quieras.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                Switch(checked = loanNotificationsEnabled, onCheckedChange = onLoanNotificationsChange)
            }
        } }
        Text("Tu contraseña no se conserva después de cerrar sesión.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.material3.Button(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Cerrar sesión") }
    }
}
