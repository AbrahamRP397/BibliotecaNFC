package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.edu.utez.bibliotecanfc.LibraryTab
import mx.edu.utez.bibliotecanfc.LibraryViewModel
import mx.edu.utez.bibliotecanfc.TransactionMode
import mx.edu.utez.bibliotecanfc.UserRole
import mx.edu.utez.bibliotecanfc.ui.ShakeDetector

private val LibraryColors = lightColorScheme(
    primary = Color(0xFF123B5D),
    onPrimary = Color.White,
    secondary = Color(0xFF1B527A),
    onSecondary = Color.White,
    tertiary = Color(0xFF168D83),
    background = Color(0xFFF3F6F9),
    surface = Color.White,
    secondaryContainer = Color(0xFFDCEAF3),
    tertiaryContainer = Color(0xFFD8F0E7),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryApp(viewModel: LibraryViewModel) {
    MaterialTheme(colorScheme = LibraryColors) {
        val books by viewModel.books.collectAsState()
        val loans by viewModel.loans.collectAsState()
        val userId by viewModel.userId.collectAsState()
        val nfcIdentifier by viewModel.nfcIdentifier.collectAsState()
        val role by viewModel.role.collectAsState()
        val tab by viewModel.tab.collectAsState()
        val transactionMode by viewModel.transactionMode.collectAsState()
        val nfcAction by viewModel.nfcAction.collectAsState()
        val scannedBook by viewModel.scannedBook.collectAsState()
        val message by viewModel.message.collectAsState()
        val connectionStatus by viewModel.connectionStatus.collectAsState()
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(message, userId) {
            if (message != null && userId != null) {
                snackbarHostState.showSnackbar(message!!)
                viewModel.clearMessage()
            }
        }

        if (userId == null) {
            LoginScreen(
                selectedRole = role,
                message = message,
                nfcIdentifier = nfcIdentifier,
                onRoleSelected = viewModel::selectRole,
                onLogin = viewModel::login,
                onNfcLogin = viewModel::loginWithNfc
            )
        } else {
            ShakeDetector(onShake = viewModel::refreshLocalCatalog)
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            androidx.compose.foundation.layout.Column {
                                Text("LibroNFC", fontWeight = FontWeight.Bold)
                                Text(
                                    if (role == UserRole.ADMIN) "Administrador • $connectionStatus" else "Alumno • ${userId.orEmpty()} • $connectionStatus",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    NavigationBar {
                        val items = listOf(LibraryTab.HOME, LibraryTab.CATALOG, LibraryTab.SCAN, LibraryTab.LOANS, LibraryTab.PROFILE)
                        items.forEach { item ->
                            val selected = tab == item
                            val (label, icon) = when (item) {
                                LibraryTab.HOME -> "Inicio" to Icons.Default.Home
                                LibraryTab.CATALOG -> "Catálogo" to Icons.Default.LibraryBooks
                                LibraryTab.SCAN -> "Escanear" to Icons.Default.Contactless
                                LibraryTab.LOANS -> (if (role == UserRole.ADMIN) "Gestión" else "Historial") to Icons.Default.History
                                LibraryTab.PROFILE -> "Perfil" to Icons.Default.Person
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item) },
                                icon = { androidx.compose.material3.Icon(icon, contentDescription = label) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        LibraryTab.HOME -> HomeScreen(
                            userId = userId.orEmpty(),
                            role = role,
                            books = books,
                            loans = loans,
                            onOpenCatalog = { viewModel.selectTab(LibraryTab.CATALOG) },
                            onOpenScan = { viewModel.selectTab(LibraryTab.SCAN) },
                            onOpenLoans = { viewModel.selectTab(LibraryTab.LOANS) }
                        )
                        LibraryTab.CATALOG -> CatalogScreen(
                            books = books,
                            isAdmin = role == UserRole.ADMIN,
                            onAddBook = viewModel::addBook,
                            onBindTag = viewModel::startTagBinding,
                            onDeleteBook = viewModel::deleteBook
                        )
                        LibraryTab.SCAN -> ScanScreen(
                            mode = transactionMode,
                            nfcAction = nfcAction,
                            scannedBook = scannedBook,
                            message = message,
                            onModeSelected = viewModel::setTransactionMode,
                            onStartScan = viewModel::startBookScan,
                            onConfirm = viewModel::confirmTransaction,
                            onCancel = { viewModel.cancelScan() }
                        )
                        LibraryTab.LOANS -> LoansScreen(
                            loans = loans,
                            isAdmin = role == UserRole.ADMIN,
                            onReturnWithNfc = {
                                viewModel.setTransactionMode(TransactionMode.RETURN)
                                viewModel.selectTab(LibraryTab.SCAN)
                            }
                        )
                        LibraryTab.PROFILE -> ProfileScreen(
                            userId = userId.orEmpty(),
                            role = role,
                            connectionStatus = connectionStatus,
                            onLogout = viewModel::logout
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(userId: String, role: UserRole, connectionStatus: String, onLogout: () -> Unit) {
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
    ) {
        Text("Mi perfil", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(if (role == UserRole.ADMIN) "Administrador" else "Alumno")
        Text(if (role == UserRole.STUDENT) "Matrícula: $userId" else "Usuario: $userId")
        Text("Conexión: $connectionStatus", color = MaterialTheme.colorScheme.primary)
        Text(
            "La sesión se valida con el servidor. Si la conexión se pierde después de iniciar sesión, Room conserva datos locales; las operaciones protegidas requieren conexión.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        androidx.compose.material3.Button(onClick = onLogout) { Text("Cerrar sesión") }
    }
}
