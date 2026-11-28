package mx.edu.utez.bibliotecanfc.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mx.edu.utez.bibliotecanfc.data.ApiAuthState
import mx.edu.utez.bibliotecanfc.data.AppSettingsStore
import mx.edu.utez.bibliotecanfc.data.BookDao
import mx.edu.utez.bibliotecanfc.data.BookDto
import mx.edu.utez.bibliotecanfc.data.BookEntity
import mx.edu.utez.bibliotecanfc.data.BookInputDto
import mx.edu.utez.bibliotecanfc.data.BorrowRequestDto
import mx.edu.utez.bibliotecanfc.data.LibraryApi
import mx.edu.utez.bibliotecanfc.data.LibraryApiService
import mx.edu.utez.bibliotecanfc.data.LoanReminderScheduler
import mx.edu.utez.bibliotecanfc.data.LoanDto
import mx.edu.utez.bibliotecanfc.data.LoanSummary
import mx.edu.utez.bibliotecanfc.data.LoginRequestDto
import mx.edu.utez.bibliotecanfc.data.ReturnRequestDto
import mx.edu.utez.bibliotecanfc.data.RememberedSessionStore
import mx.edu.utez.bibliotecanfc.data.StudentDto
import mx.edu.utez.bibliotecanfc.data.StudentInputDto
import mx.edu.utez.bibliotecanfc.data.StudentUpdateDto
import mx.edu.utez.bibliotecanfc.data.TagInputDto
import mx.edu.utez.bibliotecanfc.ui.BookCoverCache
import okhttp3.MediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import org.json.JSONObject
import retrofit2.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class UserRole { STUDENT, ADMIN }
enum class LibraryTab { HOME, CATALOG, SCAN, STUDENTS, LOANS, PROFILE }
enum class TransactionMode { BORROW, RETURN }

sealed interface NfcAction {
    data object Idle : NfcAction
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
    private val sessionStore: RememberedSessionStore,
    private val api: LibraryApiService,
    private val appSettingsStore: AppSettingsStore,
    private val loanReminderScheduler: LoanReminderScheduler
) : ViewModel() {
    private val _books = MutableStateFlow<List<BookEntity>>(emptyList())
    val books: StateFlow<List<BookEntity>> = _books.asStateFlow()

    private val _loans = MutableStateFlow<List<LoanSummary>>(emptyList())
    val loans: StateFlow<List<LoanSummary>> = _loans.asStateFlow()

    private val _students = MutableStateFlow<List<StudentDto>>(emptyList())
    val students: StateFlow<List<StudentDto>> = _students.asStateFlow()

    private val _loanFilterStudent = MutableStateFlow<String?>(null)
    val loanFilterStudent: StateFlow<String?> = _loanFilterStudent.asStateFlow()

    private val _userId = MutableStateFlow<String?>(null)
    val userId: StateFlow<String?> = _userId.asStateFlow()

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

    private val _discoveredBook = MutableStateFlow<BookEntity?>(null)
    val discoveredBook: StateFlow<BookEntity?> = _discoveredBook.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _connectionStatus = MutableStateFlow("Sin conexión")
    val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

    private val _loanNotificationsEnabled = MutableStateFlow(appSettingsStore.areLoanNotificationsEnabled())
    val loanNotificationsEnabled: StateFlow<Boolean> = _loanNotificationsEnabled.asStateFlow()

    private val _isRestoringSession = MutableStateFlow(true)
    val isRestoringSession: StateFlow<Boolean> = _isRestoringSession.asStateFlow()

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
        viewModelScope.launch {
            try {
                restoreRememberedSession()
            } finally {
                _isRestoringSession.value = false
            }
        }
    }

    fun login(identifier: String, password: String, selectedRole: UserRole) {
        val cleaned = identifier.trim()
        if (cleaned.isEmpty() || password.isBlank()) {
            _message.value = "Escribe tu usuario y contraseña para continuar."
            return
        }
        ApiAuthState.clear()
        ApiAuthState.setCredentials(cleaned, password)
        _message.value = "Comprobando tus datos…"
        viewModelScope.launch {
            try {
                val response = api.login(LoginRequestDto(cleaned, selectedRole.name))
                if (response.code() == 401) throw IllegalStateException("Usuario o contraseña incorrectos.")
                if (response.code() == 403) throw IllegalStateException("La cuenta no corresponde al perfil seleccionado.")
                val session = requireBody(response)
                if (!session.authenticated || !session.role.equals(selectedRole.name, ignoreCase = true)) {
                    throw IllegalStateException("No fue posible validar el acceso. Revisa los datos e inténtalo otra vez.")
                }
                val sessionRemembered = try {
                    withContext(Dispatchers.IO) { sessionStore.save(cleaned, password, selectedRole.name) }
                    true
                } catch (_: Exception) {
                    false
                }
                _userId.value = session.userId
                _role.value = if (session.role.equals("ADMIN", ignoreCase = true)) UserRole.ADMIN else UserRole.STUDENT
                _tab.value = LibraryTab.HOME
                _scannedBook.value = null
                _loanFilterStudent.value = null
                try {
                    syncFromBackend()
                    _message.value = if (sessionRemembered) {
                        "¡Bienvenido! Tu información está actualizada."
                    } else {
                        "Iniciaste sesión, pero no pudimos recordar la sesión en este dispositivo."
                    }
                } catch (_: Exception) {
                    _connectionStatus.value = "Conectado parcialmente"
                    loadLoansFromCache()
                    _message.value = "Iniciaste sesión, pero no pudimos actualizar todos tus datos. Intenta actualizar más tarde."
                }
            } catch (error: IOException) {
                ApiAuthState.clear()
                _connectionStatus.value = "Sin conexión"
                _message.value = "No pudimos conectarnos. Revisa tu conexión e inténtalo de nuevo."
            } catch (error: Exception) {
                ApiAuthState.clear()
                _userId.value = null
                _connectionStatus.value = "Revisa tus datos"
                _message.value = error.message ?: "No se pudo iniciar sesión. Revisa tus datos e inténtalo de nuevo."
            }
        }
    }

    private suspend fun restoreRememberedSession() {
        val remembered = try {
            withContext(Dispatchers.IO) { sessionStore.load() }
        } catch (_: Exception) {
            null
        } ?: return

        val rememberedRole = when (remembered.role.uppercase()) {
            "ADMIN" -> UserRole.ADMIN
            "STUDENT" -> UserRole.STUDENT
            else -> {
                withContext(Dispatchers.IO) { sessionStore.clear() }
                return
            }
        }

        ApiAuthState.setCredentials(remembered.identifier, remembered.password)
        _userId.value = remembered.identifier
        _role.value = rememberedRole
        _tab.value = LibraryTab.HOME
        try {
            val response = api.login(LoginRequestDto(remembered.identifier, rememberedRole.name))
            if (response.code() == 401 || response.code() == 403) {
                withContext(Dispatchers.IO) { sessionStore.clear() }
                ApiAuthState.clear()
                _userId.value = null
                _connectionStatus.value = "Sin conexión"
                _message.value = "La sesión guardada ya no es válida. Inicia sesión de nuevo."
                return
            }
            val session = requireBody(response)
            if (!session.authenticated || !session.role.equals(rememberedRole.name, ignoreCase = true)) {
                withContext(Dispatchers.IO) { sessionStore.clear() }
                ApiAuthState.clear()
                _userId.value = null
                _message.value = "La sesión guardada ya no es válida. Inicia sesión de nuevo."
                return
            }
            _userId.value = session.userId
            _role.value = if (session.role.equals("ADMIN", ignoreCase = true)) UserRole.ADMIN else UserRole.STUDENT
            syncFromBackend()
        } catch (_: IOException) {
            _connectionStatus.value = "Sin conexión"
            loadLoansFromCache()
        } catch (_: Exception) {
            _connectionStatus.value = "Sin conexión"
            loadLoansFromCache()
        }
    }

    fun selectRole(selectedRole: UserRole) {
        _role.value = selectedRole
    }

    fun logout() {
        sessionStore.clear()
        ApiAuthState.clear()
        _userId.value = null
        _scannedBook.value = null
        _discoveredBook.value = null
        _nfcAction.value = NfcAction.Idle
        _message.value = null
        _loans.value = emptyList()
        _students.value = emptyList()
        _loanFilterStudent.value = null
        _transactionMode.value = TransactionMode.BORROW
        _tab.value = LibraryTab.HOME
        _connectionStatus.value = "Sin conexión"
    }

    fun setLoanNotificationsEnabled(enabled: Boolean) {
        _loanNotificationsEnabled.value = enabled
        appSettingsStore.setLoanNotificationsEnabled(enabled)
        if (enabled) updateLoanReminderSchedule(_loans.value) else loanReminderScheduler.cancelAll()
    }

    fun selectTab(tab: LibraryTab) {
        if (_role.value == UserRole.ADMIN && tab == LibraryTab.SCAN) return
        if (_role.value == UserRole.STUDENT && tab == LibraryTab.STUDENTS) return
        _tab.value = tab
        if (tab != LibraryTab.SCAN) _nfcAction.value = NfcAction.Idle
        if (tab == LibraryTab.LOANS) showAllLoans()
    }

    fun setTransactionMode(mode: TransactionMode) {
        if (_role.value != UserRole.STUDENT) return
        _transactionMode.value = mode
        _scannedBook.value = null
        _message.value = null
    }

    fun startBookScan() {
        if (_role.value != UserRole.STUDENT) return
        _scannedBook.value = null
        _nfcAction.value = NfcAction.ReadBook
        _message.value = "Acerca la parte trasera del teléfono a la etiqueta del libro."
    }

    fun cancelScan() {
        _nfcAction.value = NfcAction.Idle
        _scannedBook.value = null
        _message.value = null
    }

    fun addBook(title: String, author: String, category: String, coverBytes: ByteArray? = null) {
        if (_role.value != UserRole.ADMIN) return
        if (title.isBlank() || author.isBlank() || category.isBlank()) {
            _message.value = "Completa título, autor y categoría."
            return
        }
        viewModelScope.launch {
            try {
                val created = requireBody(api.addBook(BookInputDto(title.trim(), author.trim(), category.trim())))
                bookDao.upsert(created.toEntity())
                _connectionStatus.value = "Conectado"
                if (coverBytes == null) {
                    _message.value = "El libro se agregó al catálogo."
                } else {
                    try {
                        val imagePart = MultipartBody.Part.createFormData(
                            "file",
                            "portada.jpg",
                            RequestBody.create(MediaType.parse("image/jpeg"), coverBytes)
                        )
                        requireSuccess(api.uploadBookImage(created.id, imagePart))
                        BookCoverCache.invalidate(created.id)
                        _message.value = "El libro se agregó al catálogo con su portada."
                    } catch (_: Exception) {
                        _message.value = "El libro sí se registró, pero no pudimos guardar la portada. Puedes intentarlo de nuevo más tarde."
                    }
                }
            } catch (error: IOException) {
                showConnectionError("No se pudo guardar el libro. Revisa tu conexión e inténtalo de nuevo.")
            } catch (error: Exception) {
                _message.value = readableError(error, "No se pudo agregar el libro.")
            }
        }
    }

    fun startTagBinding(bookId: Long) {
        if (_role.value != UserRole.ADMIN) return
        _nfcAction.value = NfcAction.WriteBook(bookId)
        _message.value = "Acerca una etiqueta vacía al teléfono para asignarla a este libro."
    }

    fun updateBook(
        bookId: Long,
        title: String,
        author: String,
        category: String,
        coverBytes: ByteArray?,
        removeCover: Boolean
    ) {
        if (_role.value != UserRole.ADMIN) return
        if (title.isBlank() || author.isBlank() || category.isBlank()) {
            _message.value = "Completa título, autor y categoría."
            return
        }
        if (coverBytes != null && coverBytes.isEmpty()) {
            _message.value = "La imagen seleccionada no es válida. Elige otra o quítala con la X."
            return
        }
        viewModelScope.launch {
            val updated = try {
                requireBody(api.updateBook(bookId, BookInputDto(title.trim(), author.trim(), category.trim())))
            } catch (error: IOException) {
                showConnectionError("No se pudieron guardar los datos del libro. Revisa tu conexión e inténtalo de nuevo.")
                return@launch
            } catch (error: Exception) {
                _message.value = readableError(error, "No se pudieron guardar los datos del libro.")
                return@launch
            }
            bookDao.upsert(updated.toEntity())

            if (coverBytes != null || removeCover) {
                try {
                    if (coverBytes != null) {
                        val imagePart = MultipartBody.Part.createFormData(
                            "file",
                            "portada.jpg",
                            RequestBody.create(MediaType.parse("image/jpeg"), coverBytes)
                        )
                        requireSuccess(api.uploadBookImage(bookId, imagePart))
                    } else {
                        requireSuccess(api.deleteBookImage(bookId))
                    }
                    BookCoverCache.invalidate(bookId)
                } catch (error: IOException) {
                    _connectionStatus.value = "Sin conexión"
                    _message.value = "Los datos del libro se guardaron, pero no se pudo actualizar la portada. Revisa tu conexión e inténtalo otra vez."
                    return@launch
                } catch (error: Exception) {
                    _message.value = readableError(error, "Los datos del libro se guardaron, pero no se pudo actualizar la portada.")
                    return@launch
                }
            }

            _connectionStatus.value = "Conectado"
            _message.value = when {
                coverBytes != null -> "Se actualizaron los datos y la portada del libro."
                removeCover -> "Se actualizaron los datos y se quitó la portada del libro."
                else -> "Los datos del libro se actualizaron."
            }
        }
    }

    fun deleteBook(bookId: Long) {
        if (_role.value != UserRole.ADMIN) return
        viewModelScope.launch {
            try {
                requireSuccess(api.deleteBook(bookId))
                bookDao.deleteById(bookId)
                _message.value = "El libro se quitó del catálogo."
            } catch (error: IOException) {
                showConnectionError("No se pudo quitar el libro. Revisa tu conexión e inténtalo de nuevo.")
            } catch (error: Exception) {
                _message.value = readableError(error, "No se pudo quitar el libro.")
            }
        }
    }

    fun addStudent(matricula: String, fullName: String, password: String) {
        if (_role.value != UserRole.ADMIN) return
        if (matricula.isBlank() || fullName.isBlank() || password.length < 12) {
            _message.value = "Escribe matrícula, nombre y una contraseña de al menos 12 caracteres."
            return
        }
        viewModelScope.launch {
            try {
                requireBody(api.addStudent(StudentInputDto(matricula.trim(), fullName.trim(), password)))
                refreshStudents()
                _message.value = "El alumno se agregó correctamente."
            } catch (error: IOException) {
                showConnectionError("No se pudo guardar al alumno. Revisa tu conexión e inténtalo de nuevo.")
            } catch (error: Exception) {
                _message.value = readableError(error, "No se pudo agregar al alumno.")
            }
        }
    }

    fun updateStudent(student: StudentDto, fullName: String, active: Boolean, newPassword: String = "") {
        if (_role.value != UserRole.ADMIN) return
        if (fullName.isBlank()) {
            _message.value = "Escribe el nombre completo del alumno."
            return
        }
        if (newPassword.isNotBlank() && newPassword.length < 12) {
            _message.value = "La nueva contraseña debe tener al menos 12 caracteres."
            return
        }
        viewModelScope.launch {
            try {
                val changed = requireBody(api.updateStudent(
                    student.matricula,
                    StudentUpdateDto(fullName.trim(), active, newPassword.takeIf { it.isNotBlank() })
                ))
                _students.value = _students.value.map { if (it.matricula == changed.matricula) changed else it }
                _message.value = "Los datos del alumno se actualizaron."
            } catch (error: IOException) {
                showConnectionError("No se pudieron guardar los cambios. Revisa tu conexión e inténtalo de nuevo.")
            } catch (error: Exception) {
                _message.value = readableError(error, "No se pudieron guardar los cambios.")
            }
        }
    }

    fun deactivateStudent(student: StudentDto) {
        if (_role.value != UserRole.ADMIN) return
        viewModelScope.launch {
            try {
                requireSuccess(api.deactivateStudent(student.matricula))
                _students.value = _students.value.map {
                    if (it.matricula == student.matricula) it.copy(active = false) else it
                }
                _message.value = "La cuenta del alumno quedó desactivada."
            } catch (error: IOException) {
                showConnectionError("No se pudo actualizar la cuenta. Revisa tu conexión e inténtalo de nuevo.")
            } catch (error: Exception) {
                _message.value = readableError(error, "No se pudo actualizar la cuenta.")
            }
        }
    }

    fun showStudentHistory(matricula: String) {
        if (_role.value != UserRole.ADMIN) return
        _loanFilterStudent.value = matricula
        _tab.value = LibraryTab.LOANS
        viewModelScope.launch {
            try {
                _loans.value = requireBody(api.listLoans(matricula)).map(LoanDto::toSummary)
            } catch (error: Exception) {
                _message.value = readableError(error, "No se pudo cargar el historial del alumno.")
            }
        }
    }

    fun showAllLoans() {
        _loanFilterStudent.value = null
        if (_userId.value == null) return
        viewModelScope.launch {
            try {
                val borrowerId = if (_role.value == UserRole.STUDENT) _userId.value else null
                _loans.value = requireBody(api.listLoans(borrowerId)).map(LoanDto::toSummary)
                updateLoanReminderSchedule(_loans.value)
            } catch (error: Exception) {
                if (error is IOException) _connectionStatus.value = "Sin conexión"
                _message.value = readableError(error, "No se pudo cargar el historial.")
            }
        }
    }

    fun startBorrowScan() {
        if (_role.value != UserRole.STUDENT) return
        _transactionMode.value = TransactionMode.BORROW
        _scannedBook.value = null
        _tab.value = LibraryTab.SCAN
    }

    fun discoverBook() {
        if (_role.value != UserRole.STUDENT) return
        val availableBooks = _books.value.filter { it.available }
        if (availableBooks.isEmpty()) {
            _discoveredBook.value = null
            _message.value = "Por ahora no hay libros disponibles. Vuelve a intentarlo más tarde."
            return
        }

        val previouslyReadIds = _loans.value.map { it.bookId }.toSet()
        val previouslyReadCategories = _loans.value.mapNotNull { loan ->
            _books.value.firstOrNull { it.id == loan.bookId }?.category
        }.toSet()
        val unexploredCategories = availableBooks.filter { it.category !in previouslyReadCategories }
        val unseenBooks = availableBooks.filter { it.id !in previouslyReadIds }
        val candidates = unexploredCategories.ifEmpty { unseenBooks.ifEmpty { availableBooks } }
        val suggestion = candidates.random()
        _discoveredBook.value = suggestion
        _message.value = "¡Una lectura sorpresa para ti: ${suggestion.title}!"
    }

    fun onNfcResult(result: NfcResult) {
        when (result) {
            is NfcResult.Failed -> {
                _nfcAction.value = NfcAction.Idle
                _message.value = result.message
            }
            is NfcResult.Written -> viewModelScope.launch {
                _nfcAction.value = NfcAction.Idle
                try {
                    val updated = requireBody(api.bindTag(result.bookId, TagInputDto(result.payload)))
                    bookDao.upsert(updated.toEntity())
                    _connectionStatus.value = "Conectado"
                    _message.value = "La etiqueta quedó vinculada al libro."
                } catch (error: IOException) {
                    _connectionStatus.value = "Sin conexión"
                    _message.value = "La etiqueta se escribió, pero no se pudo guardar el cambio. Intenta de nuevo con conexión."
                } catch (error: Exception) {
                    _message.value = readableError(error, "No se pudo vincular la etiqueta.")
                }
            }
            is NfcResult.Read -> handleNfcRead(result.payload)
        }
    }

    private fun handleNfcRead(payload: String) {
        if (_nfcAction.value != NfcAction.ReadBook || _role.value != UserRole.STUDENT) return
        viewModelScope.launch {
            val value = payload.trim()
            val numericId = value.removePrefix("LIBRO:").toLongOrNull()
            val book = bookDao.findByTag(value) ?: numericId?.let { bookDao.findById(it) }
            if (book == null) {
                _message.value = "No encontramos ese libro. Pide ayuda en el mostrador de biblioteca."
                _nfcAction.value = NfcAction.Idle
            } else {
                _scannedBook.value = book
                _nfcAction.value = NfcAction.Idle
                _message.value = "Revisa los datos del libro y confirma la operación."
            }
        }
    }

    fun confirmTransaction() {
        if (_role.value != UserRole.STUDENT) {
            _message.value = "Esta opción está disponible para alumnos."
            return
        }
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
                        _message.value = "Listo. Tienes 14 días para devolver este libro."
                    }
                    TransactionMode.RETURN -> {
                        requireBody(api.returnBook(ReturnRequestDto(book.id)))
                        bookDao.upsert(book.copy(available = true, borrowerId = null, dueAtMillis = null))
                        refreshLoansAfterWrite()
                        _message.value = "La devolución quedó registrada."
                    }
                }
                _scannedBook.value = null
                _connectionStatus.value = "Conectado"
            } catch (error: IOException) {
                showConnectionError("No se registró la operación. Revisa tu conexión e inténtalo de nuevo.")
            } catch (error: Exception) {
                _message.value = readableError(error, "No se pudo completar la operación.")
            }
        }
    }

    fun refreshLocalCatalog() {
        if (_userId.value == null) return
        viewModelScope.launch {
            try {
                syncFromBackend()
                _message.value = "Catálogo e historial actualizados."
            } catch (error: Exception) {
                _connectionStatus.value = "Sin conexión"
                _books.value = bookDao.observeAll().first()
                if (_loans.value.isEmpty()) loadLoansFromCache()
                _message.value = "No pudimos actualizar la información. Revisa tu conexión."
            }
        }
    }

    private suspend fun syncFromBackend() {
        val remoteBooks = requireBody(api.listBooks())
        val borrowerId = if (_role.value == UserRole.STUDENT) _userId.value else null
        val selectedBorrower = if (_role.value == UserRole.ADMIN) _loanFilterStudent.value else borrowerId
        val remoteLoans = requireBody(api.listLoans(selectedBorrower))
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
        updateLoanReminderSchedule(_loans.value)
        if (_role.value == UserRole.ADMIN) refreshStudents()
        _connectionStatus.value = "Conectado"
    }

    private suspend fun refreshStudents() {
        if (_role.value != UserRole.ADMIN) return
        _students.value = requireBody(api.listStudents()).sortedBy { it.fullName.lowercase() }
    }

    private suspend fun refreshLoansAfterWrite() {
        try {
            _loans.value = requireBody(api.listLoans(_userId.value)).map(LoanDto::toSummary)
            updateLoanReminderSchedule(_loans.value)
        } catch (_: Exception) {
            if (_loans.value.isEmpty()) loadLoansFromCache()
        }
    }

    private suspend fun loadLoansFromCache() {
        val currentUser = _userId.value.orEmpty()
        _loans.value = _books.value.asSequence()
            .filter { !it.available && it.dueAtMillis != null && (_role.value == UserRole.ADMIN || it.borrowerId == currentUser) }
            .map { book ->
                LoanSummary(
                    id = -book.id,
                    bookId = book.id,
                    bookTitle = book.title,
                    author = book.author,
                    borrowerId = book.borrowerId.orEmpty(),
                    borrowedAtMillis = null,
                    dueAtMillis = book.dueAtMillis!!,
                    returnedAtMillis = null
                )
            }.toList()
    }

    private fun updateLoanReminderSchedule(loans: List<LoanSummary>) {
        if (_userId.value != null && _role.value == UserRole.STUDENT && _loanNotificationsEnabled.value) {
            loanReminderScheduler.syncActiveLoans(loans)
        } else {
            loanReminderScheduler.cancelAll()
        }
    }

    private fun <T> requireBody(response: Response<T>): T {
        requireSuccess(response)
        return response.body() ?: throw IllegalStateException("No recibimos información. Inténtalo de nuevo.")
    }

    private fun requireSuccess(response: Response<*>) {
        if (response.isSuccessful) return
        if (response.code() == 401) throw IllegalStateException("Usuario o contraseña incorrectos.")
        if (response.code() == 403) throw IllegalStateException("No tienes permiso para realizar esta acción.")
        val raw = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
        val detail = raw?.let { body ->
            runCatching {
                val json = JSONObject(body)
                json.optString("detail").takeIf { it.isNotBlank() }
                    ?: json.optString("message").takeIf { it.isNotBlank() }
            }.getOrNull()
        }
        throw IllegalStateException(detail ?: "No se pudo completar la solicitud. Inténtalo más tarde.")
    }

    private fun showConnectionError(message: String) {
        _connectionStatus.value = "Sin conexión"
        _message.value = message
    }

    private fun readableError(error: Exception, fallback: String): String {
        val message = error.message.orEmpty()
        return if (message.contains("HTTP", ignoreCase = true) || message.contains("server", ignoreCase = true)
            || message.contains("connection", ignoreCase = true) || message.contains("timeout", ignoreCase = true)) {
            fallback
        } else message.ifBlank { fallback }
    }

    fun clearMessage() {
        _message.value = null
    }
}
