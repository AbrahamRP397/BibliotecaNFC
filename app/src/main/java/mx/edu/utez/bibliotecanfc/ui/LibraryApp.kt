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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.presentation.LibraryTab
import mx.edu.utez.bibliotecanfc.presentation.LibraryViewModel
import mx.edu.utez.bibliotecanfc.presentation.UserRole
import kotlinx.coroutines.launch

private val LibraryColors = lightColorScheme(
    primary = Color(0xFF123B5D),
    onPrimary = Color.White,
    secondary = Color(0xFF1B527A),
    onSecondary = Color.White,
    tertiary = Color(0xFF168D83),
    background = Color(0xFFF3F6F9),
    surface = Color.White,
    surfaceVariant = Color(0xFFE8EEF3),
    secondaryContainer = Color(0xFFDCEAF3),
    tertiaryContainer = Color(0xFFD8F0E7),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC)
)

private val LibraryDarkColors = darkColorScheme(
    primary = Color(0xFF9CCAFF),
    onPrimary = Color(0xFF003258),
    secondary = Color(0xFFB5D7F2),
    tertiary = Color(0xFF78D5C2),
    background = Color(0xFF101820),
    surface = Color(0xFF18232D),
    surfaceVariant = Color(0xFF293640),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF5C1712)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryApp(viewModel: LibraryViewModel, darkTheme: Boolean, onDarkThemeChange: (Boolean) -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) LibraryDarkColors else LibraryColors) {
        val books by viewModel.books.collectAsState()
        val loans by viewModel.loans.collectAsState()
        val students by viewModel.students.collectAsState()
        val userId by viewModel.userId.collectAsState()
        val isRestoringSession by viewModel.isRestoringSession.collectAsState()
        val role by viewModel.role.collectAsState()
        val tab by viewModel.tab.collectAsState()
        val transactionMode by viewModel.transactionMode.collectAsState()
        val nfcAction by viewModel.nfcAction.collectAsState()
        val scannedBook by viewModel.scannedBook.collectAsState()
        val discoveredBook by viewModel.discoveredBook.collectAsState()
        val message by viewModel.message.collectAsState()
        val connectionStatus by viewModel.connectionStatus.collectAsState()
        val loanNotificationsEnabled by viewModel.loanNotificationsEnabled.collectAsState()
        val loanFilterStudent by viewModel.loanFilterStudent.collectAsState()
        val snackbarHostState = remember { SnackbarHostState() }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                viewModel.setLoanNotificationsEnabled(true)
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar("No activamos los avisos. Puedes permitirlos en los ajustes del teléfono.")
                }
            }
        }

        LaunchedEffect(userId, loanNotificationsEnabled) {
            val runtimePermissionGranted = Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (userId != null && loanNotificationsEnabled &&
                (!runtimePermissionGranted || !NotificationManagerCompat.from(context).areNotificationsEnabled())
            ) {
                viewModel.setLoanNotificationsEnabled(false)
            }
        }

        LaunchedEffect(message, userId) {
            if (message != null && userId != null) {
                snackbarHostState.showSnackbar(message!!)
                viewModel.clearMessage()
            }
        }

        if (userId == null && isRestoringSession) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                androidx.compose.foundation.layout.Column(
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Revisando tu sesión…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (userId == null) {
            LoginScreen(
                selectedRole = role,
                message = message,
                onRoleSelected = viewModel::selectRole,
                onLogin = viewModel::login
            )
        } else {
            ShakeDetector(onShake = {
                if (role == UserRole.STUDENT) viewModel.discoverBook() else viewModel.refreshLocalCatalog()
            })
            val tabs = if (role == UserRole.ADMIN) {
                listOf(LibraryTab.HOME, LibraryTab.CATALOG, LibraryTab.STUDENTS, LibraryTab.LOANS, LibraryTab.PROFILE)
            } else {
                listOf(LibraryTab.HOME, LibraryTab.CATALOG, LibraryTab.SCAN, LibraryTab.LOANS, LibraryTab.PROFILE)
            }
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            androidx.compose.foundation.layout.Column {
                                Text("LibroNFC", fontWeight = FontWeight.Bold)
                                Text(
                                    if (role == UserRole.ADMIN) "Administración · $connectionStatus" else "Alumno · $connectionStatus",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = viewModel::refreshLocalCatalog) {
                                Icon(Icons.Default.Refresh, contentDescription = "Actualizar información")
                            }
                        }
                    )
                },
                bottomBar = {
                    NavigationBar {
                        tabs.forEach { item ->
                            val selected = tab == item
                            val (label, icon) = when (item) {
                                LibraryTab.HOME -> "Inicio" to Icons.Default.Home
                                LibraryTab.CATALOG -> "Libros" to Icons.Default.LibraryBooks
                                LibraryTab.SCAN -> "NFC" to Icons.Default.Contactless
                                LibraryTab.STUDENTS -> "Alumnos" to Icons.Default.PeopleAlt
                                LibraryTab.LOANS -> (if (role == UserRole.ADMIN) "Historial" else "Préstamos") to Icons.Default.History
                                LibraryTab.PROFILE -> "Ajustes" to Icons.Default.Settings
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        LibraryTab.HOME -> HomeScreen(
                            userId = userId.orEmpty(), role = role, books = books, loans = loans, students = students,
                            discoveredBook = discoveredBook,
                            onOpenCatalog = { viewModel.selectTab(LibraryTab.CATALOG) },
                            onOpenScan = viewModel::startBorrowScan,
                            onOpenLoans = { viewModel.showAllLoans(); viewModel.selectTab(LibraryTab.LOANS) },
                            onOpenStudents = { viewModel.selectTab(LibraryTab.STUDENTS) },
                            onDiscoverBook = viewModel::discoverBook,
                            onRefresh = viewModel::refreshLocalCatalog
                        )
                        LibraryTab.CATALOG -> CatalogScreen(
                            books = books,
                            isAdmin = role == UserRole.ADMIN,
                            onAddBook = viewModel::addBook,
                            onUpdateBook = viewModel::updateBook,
                            onBindTag = viewModel::startTagBinding,
                            onDeleteBook = viewModel::deleteBook
                        )
                        LibraryTab.SCAN -> if (role == UserRole.STUDENT) {
                            ScanScreen(
                                mode = transactionMode,
                                nfcAction = nfcAction,
                                scannedBook = scannedBook,
                                message = message,
                                onModeSelected = viewModel::setTransactionMode,
                                onStartScan = viewModel::startBookScan,
                                onConfirm = viewModel::confirmTransaction,
                                onCancel = viewModel::cancelScan
                            )
                        }
                        LibraryTab.STUDENTS -> if (role == UserRole.ADMIN) {
                            StudentsScreen(
                                students = students,
                                onAddStudent = viewModel::addStudent,
                                onUpdateStudent = viewModel::updateStudent,
                                onDeactivateStudent = viewModel::deactivateStudent,
                                onOpenHistory = viewModel::showStudentHistory
                            )
                        }
                        LibraryTab.LOANS -> LoansScreen(
                            loans = loans,
                            isAdmin = role == UserRole.ADMIN,
                            filterStudent = loanFilterStudent,
                            onShowAll = viewModel::showAllLoans
                        )
                        LibraryTab.PROFILE -> ProfileScreen(
                            userId = userId.orEmpty(), role = role, connectionStatus = connectionStatus,
                            darkTheme = darkTheme,
                            onDarkThemeChange = onDarkThemeChange,
                            loanNotificationsEnabled = loanNotificationsEnabled,
                            onLoanNotificationsChange = { enabled ->
                                if (!enabled) {
                                    viewModel.setLoanNotificationsEnabled(false)
                                } else if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setLoanNotificationsEnabled(true)
                                }
                            },
                            onLogout = viewModel::logout
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    userId: String,
    role: UserRole,
    connectionStatus: String,
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    loanNotificationsEnabled: Boolean,
    onLoanNotificationsChange: (Boolean) -> Unit,
    onLogout: () -> Unit
) {
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)
    ) {
        Text("Ajustes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        androidx.compose.material3.Card {
            androidx.compose.foundation.layout.Column(Modifier.padding(18.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text(if (role == UserRole.ADMIN) "Administrador" else "Alumno", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(if (role == UserRole.STUDENT) "Matrícula: $userId" else "Usuario: $userId", maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Estado de conexión: $connectionStatus", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        androidx.compose.material3.Card {
            androidx.compose.foundation.layout.Column(Modifier.padding(18.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text("Apariencia", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text("Tema oscuro", fontWeight = FontWeight.Medium)
                        Text("Se guarda solo en este dispositivo.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = darkTheme, onCheckedChange = onDarkThemeChange)
                }
            }
        }
        if (role == UserRole.STUDENT) androidx.compose.material3.Card {
            androidx.compose.foundation.layout.Column(Modifier.padding(18.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text("Avisos de préstamos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Recibe avisos de tus préstamos: uno aproximadamente un día antes y otro al vencimiento.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text("Recordatorios locales", fontWeight = FontWeight.Medium)
                        Text("Puedes desactivarlos cuando quieras.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = loanNotificationsEnabled, onCheckedChange = onLoanNotificationsChange)
                }
            }
        }
        Text("Tu contraseña no se conserva después de cerrar sesión.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.material3.Button(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Cerrar sesión") }
    }
}
