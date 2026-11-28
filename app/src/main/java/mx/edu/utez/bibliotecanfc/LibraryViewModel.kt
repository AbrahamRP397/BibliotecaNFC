package mx.edu.utez.bibliotecanfc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import mx.edu.utez.bibliotecanfc.data.BookDao
import mx.edu.utez.bibliotecanfc.data.BookEntity
import mx.edu.utez.bibliotecanfc.data.BookInputDto
import mx.edu.utez.bibliotecanfc.data.BorrowRequestDto
import mx.edu.utez.bibliotecanfc.data.ApiAuthState
import mx.edu.utez.bibliotecanfc.data.LibraryApi
import mx.edu.utez.bibliotecanfc.data.LibraryApiService
import mx.edu.utez.bibliotecanfc.data.LoanDto
import mx.edu.utez.bibliotecanfc.data.LoanSummary
import mx.edu.utez.bibliotecanfc.data.LoginRequestDto
import mx.edu.utez.bibliotecanfc.data.ReturnRequestDto
import mx.edu.utez.bibliotecanfc.data.TagInputDto
import retrofit2.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class UserRole { STUDENT, ADMIN }
enum class LibraryTab { HOME, CATALOG, SCAN, LOANS, PROFILE }
enum class TransactionMode { BORROW, RETURN }

sealed interface NfcAction {
    data object Idle : NfcAction
    data object ReadCredential : NfcAction
    data object ReadBook : NfcAction
    data class WriteBook(val bookId: Long) : NfcAction
}

sealed interface NfcResult {
    data class Read(val payload: String) : NfcResult
    data class Written(val bookId: Long, val payload: String) : NfcResult
    data class Failed(val message: String) : NfcResult
}

class LibraryViewModel(
    private val bookDao: BookDao,
    private val api: LibraryApiService = LibraryApi.service
) : ViewModel() {
    private val _books = MutableStateFlow<List<BookEntity>>(emptyList())
    val books: StateFlow<List<BookEntity>> = _books.asStateFlow()

    private val _loans = MutableStateFlow<List<LoanSummary>>(emptyList())
    val loans: StateFlow<List<LoanSummary>> = _loans.asStateFlow()

    private val _userId = MutableStateFlow<String?>(null)
    val userId: StateFlow<String?> = _userId.asStateFlow()

    private val _nfcIdentifier = MutableStateFlow<String?>(null)
    val nfcIdentifier: StateFlow<String?> = _nfcIdentifier.asStateFlow()

    private val _role = MutableStateFlow(UserRole.STUDENT)
    val role: StateFlow<UserRole> = _role.asStateFlow()

    private val _tab = MutableStateFlow(LibraryTab.HOME)
    val tab: StateFlow<LibraryTab> = _tab.asStateFlow()

    private val _transactionMode = MutableStateFlow(TransactionMode.BORROW)
    val transactionMode: StateFlow<TransactionMode> = _transactionMode.asStateFlow()

    private val _nfcAction = MutableStateFlow<NfcAction>(NfcAction.Idle)
    val nfcAction: StateFlow<NfcAction> = _nfcAction.asStateFlow()

    private val _scannedBook = MutableStateFlow<BookEntity?>(null)
    val scannedBook: StateFlow<BookEntity?> = _scannedBook.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _connectionStatus = MutableStateFlow("Servidor sin comprobar")
    val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

    private var demoSeeded = false

    init {
        viewModelScope.launch {
            if (!demoSeeded && bookDao.count() == 0) {
                bookDao.insertAll(
                    listOf(
                        BookEntity(title = "Clean Code", author = "Robert C. Martin", category = "Desarrollo"),
                        BookEntity(title = "Code Complete", author = "Steve McConnell", category = "Desarrollo", available = false, borrowerId = "A2026001", dueAtMillis = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(3)),
                        BookEntity(title = "Introduction to Algorithms", author = "Thomas H. Cormen", category = "Algoritmos"),
                        BookEntity(title = "Kotlin in Action", author = "Dmitry Jemerov", category = "Programación")
                    )
                )
                demoSeeded = true
            }
            bookDao.observeAll().collectLatest { _books.value = it }
        }
    }

    fun login(identifier: String, password: String, selectedRole: UserRole) {
        val cleaned = identifier.trim()
        if (cleaned.isEmpty()) {
            _message.value = "Escribe tu matrícula o usuario para continuar."
            return
        }
        if (password.isBlank()) {
            _message.value = "Escribe tu contraseña para continuar."
            return
        }
        ApiAuthState.clear()
        ApiAuthState.setCredentials(cleaned, password)
        _nfcIdentifier.value = null
        _message.value = "Validando credenciales con el servidor…"
        viewModelScope.launch {
            try {
                val loginResponse = api.login(LoginRequestDto(cleaned, selectedRole.name))
                if (loginResponse.code() == 401) throw IllegalStateException("Usuario o contraseña incorrectos.")
                if (loginResponse.code() == 403) throw IllegalStateException("El rol seleccionado no coincide con esta cuenta.")
                val session = requireBody(loginResponse)
                if (!session.authenticated || !session.role.equals(selectedRole.name, ignoreCase = true)) {
                    throw IllegalStateException("El servidor no confirmó el rol seleccionado.")
                }
                _userId.value = session.userId
                _role.value = if (session.role.equals("ADMIN", ignoreCase = true)) UserRole.ADMIN else UserRole.STUDENT
                _tab.value = LibraryTab.HOME
                _scannedBook.value = null
                try {
                    syncFromBackend()
                    _message.value = "Sesión autenticada. Catálogo sincronizado con Spring Boot."
                } catch (error: Exception) {
                    _connectionStatus.value = "Servidor conectado; caché Room disponible"
                    loadLoansFromCache()
                    _message.value = "Sesión autenticada; no se pudo actualizar el catálogo y se conserva Room."
                }
            } catch (error: IOException) {
                ApiAuthState.clear()
                _connectionStatus.value = "Sin servidor · modo local"
                _message.value = "No se pudo conectar con el servidor; no se inició sesión. Conéctate y vuelve a intentarlo."
            } catch (error: Exception) {
                ApiAuthState.clear()
                _userId.value = null
                _connectionStatus.value = "Servidor conectado · acceso rechazado"
                _message.value = error.message ?: "No se pudieron validar las credenciales."
            }
        }
    }

    fun selectRole(selectedRole: UserRole) {
        _role.value = selectedRole
    }

    fun loginWithNfc() {
        _nfcAction.value = NfcAction.ReadCredential
        _message.value = "Acerca tu credencial NFC. Después tendrás que escribir tu contraseña."
    }

    fun logout() {
        ApiAuthState.clear()
        _userId.value = null
        _scannedBook.value = null
        _nfcAction.value = NfcAction.Idle
        _nfcIdentifier.value = null
        _message.value = null
        _loans.value = emptyList()
    }

    fun selectTab(tab: LibraryTab) {
        _tab.value = tab
        if (tab != LibraryTab.SCAN) _nfcAction.value = NfcAction.Idle
    }

    fun setTransactionMode(mode: TransactionMode) {
        _transactionMode.value = mode
        _scannedBook.value = null
        _message.value = null
    }

    fun startBookScan() {
        _scannedBook.value = null
        _nfcAction.value = NfcAction.ReadBook
        _message.value = "Acerca el teléfono a la etiqueta NFC del libro."
    }

    fun cancelScan() {
        _nfcAction.value = NfcAction.Idle
        _scannedBook.value = null
        _message.value = null
    }

    fun addBook(title: String, author: String, category: String) {
        if (title.isBlank() || author.isBlank() || category.isBlank()) {
            _message.value = "Completa título, autor y categoría."
            return
        }
        viewModelScope.launch {
            try {
                val created = requireBody(api.addBook(BookInputDto(title.trim(), author.trim(), category.trim())))
                bookDao.upsert(created.toEntity())
                _connectionStatus.value = "Servidor REST conectado"
                _message.value = "Libro registrado en el catálogo del servidor."
                _tab.value = LibraryTab.CATALOG
            } catch (error: IOException) {
                _connectionStatus.value = "Sin servidor · caché Room"
                _message.value = "Servidor no disponible; el libro no se registró. Room conserva el catálogo en caché."
            } catch (error: Exception) {
                _message.value = error.message ?: "No se pudo registrar el libro."
            }
        }
    }

    fun startTagBinding(bookId: Long) {
        _nfcAction.value = NfcAction.WriteBook(bookId)
        _message.value = "Acerca una etiqueta NFC compatible para vincularla al libro."
    }

    fun deleteBook(bookId: Long) {
        viewModelScope.launch {
            try {
                val response = api.deleteBook(bookId)
                requireSuccess(response)
                bookDao.deleteById(bookId)
                _message.value = "Libro eliminado del catálogo del servidor."
            } catch (error: IOException) {
                _connectionStatus.value = "Sin servidor · caché Room"
                _message.value = "Servidor no disponible; el libro no se eliminó. Room conserva el catálogo en caché."
            } catch (error: Exception) {
                _message.value = error.message ?: "No se pudo eliminar el libro."
            }
        }
    }

    fun onNfcResult(result: NfcResult) {
        when (result) {
            is NfcResult.Failed -> {
                _nfcAction.value = NfcAction.Idle
                _message.value = result.message
            }
            is NfcResult.Written -> viewModelScope.launch {
                bookDao.setTag(result.bookId, result.payload)
                _nfcAction.value = NfcAction.Idle
                try {
                    val updated = requireBody(api.bindTag(result.bookId, TagInputDto(result.payload)))
                    bookDao.upsert(updated.toEntity())
                    _connectionStatus.value = "Servidor REST conectado"
                    _message.value = "Etiqueta vinculada al libro en el servidor."
                } catch (error: IOException) {
                    _connectionStatus.value = "Sin servidor · cambios locales"
                    _message.value = "Etiqueta vinculada localmente; no se sincronizó con Spring Boot."
                } catch (error: Exception) {
                    _message.value = "Etiqueta guardada en Room, pero el servidor rechazó el vínculo: ${error.message}"
                }
            }
            is NfcResult.Read -> handleNfcRead(result.payload)
        }
    }

    private fun handleNfcRead(payload: String) {
        when (_nfcAction.value) {
            NfcAction.ReadCredential -> {
                val credential = payload.removePrefix("ALUMNO:").trim()
                _nfcAction.value = NfcAction.Idle
                if (credential.isBlank() || credential == payload && !payload.startsWith("ALUMNO:")) {
                    _message.value = "La etiqueta no contiene una credencial de alumno válida."
                } else {
                    _nfcIdentifier.value = credential
                    _role.value = UserRole.STUDENT
                    _message.value = "Matrícula leída. Escribe tu contraseña para autenticarte."
                }
            }
            NfcAction.ReadBook -> viewModelScope.launch {
                val tagValue = payload.trim()
                val numericId = tagValue.removePrefix("LIBRO:").toLongOrNull()
                val book = bookDao.findByTag(tagValue) ?: numericId?.let { bookDao.findById(it) }
                if (book == null) {
                    _message.value = "No se encontró un libro asociado a esta etiqueta en Room. Sin conexión, actualiza el catálogo."
                    _nfcAction.value = NfcAction.Idle
                } else {
                    _scannedBook.value = book
                    _nfcAction.value = NfcAction.Idle
                    _message.value = "Libro leído. Revisa los datos y confirma la operación."
                }
            }
            else -> Unit
        }
    }

    fun confirmTransaction() {
        val book = _scannedBook.value ?: run {
            _message.value = "Primero escanea un libro."
            return
        }
        val currentUser = _userId.value.orEmpty()
        viewModelScope.launch {
            try {
                when (_transactionMode.value) {
                    TransactionMode.BORROW -> {
                        val loan = requireBody(api.borrow(BorrowRequestDto(book.id, currentUser)))
                        bookDao.upsert(book.copy(available = false, borrowerId = currentUser, dueAtMillis = loan.dueAtMillis))
                        refreshLoansAfterWrite()
                        _message.value = "Préstamo registrado en Spring Boot por 14 días."
                    }
                    TransactionMode.RETURN -> {
                        requireBody(api.returnBook(ReturnRequestDto(book.id)))
                        bookDao.upsert(book.copy(available = true, borrowerId = null, dueAtMillis = null))
                        refreshLoansAfterWrite()
                        _message.value = "Devolución registrada en Spring Boot."
                    }
                }
                _scannedBook.value = null
                _connectionStatus.value = "Servidor REST conectado"
            } catch (error: IOException) {
                _connectionStatus.value = "Sin servidor · caché Room"
                _message.value = "Servidor no disponible; no se registró la transacción y Room conserva el estado anterior."
            } catch (error: Exception) {
                _message.value = error.message ?: "No se pudo completar la operación."
            }
        }
    }

    fun refreshLocalCatalog() {
        viewModelScope.launch {
            try {
                syncFromBackend()
                _message.value = "Catálogo e historial actualizados desde Spring Boot."
            } catch (error: Exception) {
                _connectionStatus.value = "Sin servidor · caché Room"
                _books.value = bookDao.observeAll().first()
                if (_loans.value.isEmpty()) loadLoansFromCache()
                _message.value = "No se pudo conectar; se conserva el catálogo local de Room."
            }
        }
    }

    private suspend fun syncFromBackend() {
        val remoteBooks = requireBody(api.listBooks())
        val borrowerId = if (_role.value == UserRole.STUDENT) _userId.value else null
        val remoteLoans = requireBody(api.listLoans(borrowerId))
        val localBooksById = _books.value.associateBy { it.id }
        val activeLoansByBook = remoteLoans.filter { it.returnedAtMillis == null }.associateBy { it.bookId }
        val syncedBooks = remoteBooks.map { remote ->
            val local = localBooksById[remote.id]
            val activeLoan = activeLoansByBook[remote.id]
            remote.toEntity().copy(
                tagPayload = remote.tagPayload ?: local?.tagPayload,
                borrowerId = activeLoan?.borrowerId,
                dueAtMillis = activeLoan?.dueAtMillis
            )
        }
        bookDao.clearAll()
        if (syncedBooks.isNotEmpty()) bookDao.upsertAll(syncedBooks)
        _books.value = bookDao.observeAll().first()
        _loans.value = remoteLoans.map(LoanDto::toSummary)
        _connectionStatus.value = "Servidor REST conectado"
    }

    private suspend fun refreshLoansAfterWrite() {
        try {
            val borrowerId = if (_role.value == UserRole.STUDENT) _userId.value else null
            _loans.value = requireBody(api.listLoans(borrowerId)).map(LoanDto::toSummary)
        } catch (_: Exception) {
            if (_loans.value.isEmpty()) loadLoansFromCache()
        }
    }

    private suspend fun loadLoansFromCache() {
        val currentUser = _userId.value.orEmpty()
        val now = System.currentTimeMillis()
        _loans.value = _books.value.asSequence()
            .filter { !it.available && (_role.value == UserRole.ADMIN || it.borrowerId == currentUser) }
            .map { book ->
                val dueAt = book.dueAtMillis ?: now
                LoanSummary(
                    id = -book.id,
                    bookId = book.id,
                    bookTitle = book.title,
                    author = book.author,
                    borrowerId = book.borrowerId.orEmpty(),
                    borrowedAtMillis = null,
                    dueAtMillis = dueAt,
                    returnedAtMillis = null
                )
            }.toList()
    }

    private fun <T> requireBody(response: Response<T>): T {
        requireSuccess(response)
        return response.body() ?: throw IllegalStateException("El servidor devolvió una respuesta vacía.")
    }

    private fun requireSuccess(response: Response<*>) {
        if (!response.isSuccessful) {
            if (response.code() == 401) throw IllegalStateException("Usuario o contraseña incorrectos.")
            if (response.code() == 403) throw IllegalStateException("Tu cuenta no tiene permiso para esta operación.")
            val raw = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
            val detail = raw?.let { body ->
                runCatching { JSONObject(body).optString("detail").takeIf { it.isNotBlank() } }.getOrNull()
            }
            throw IllegalStateException(detail ?: "El servidor respondió HTTP ${response.code()}.")
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
