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
import mx.edu.utez.bibliotecanfc.data.CopyDao
import mx.edu.utez.bibliotecanfc.data.CopyDto
import mx.edu.utez.bibliotecanfc.data.CopyEntity
import mx.edu.utez.bibliotecanfc.data.LibraryApiService
import mx.edu.utez.bibliotecanfc.data.LoanReminderScheduler
import mx.edu.utez.bibliotecanfc.data.LoanDto
import mx.edu.utez.bibliotecanfc.data.LoanSummary
import mx.edu.utez.bibliotecanfc.data.LoginRequestDto
import mx.edu.utez.bibliotecanfc.data.ReturnRequestDto
import mx.edu.utez.bibliotecanfc.data.RememberedSessionStore
import mx.edu.utez.bibliotecanfc.data.StaffDto
import mx.edu.utez.bibliotecanfc.data.StaffInputDto
import mx.edu.utez.bibliotecanfc.data.StaffUpdateDto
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

// El servidor determina el rol tras autenticar las credenciales Basic.
enum class UserRole { STUDENT, LIBRARIAN, ADMIN }
enum class LibraryTab { HOME, CATALOG, SCAN, STUDENTS, LOANS, PROFILE }
enum class TransactionMode { BORROW, RETURN }
enum class ReturnCondition(val wireValue: String) { GOOD("GOOD"), DAMAGED("DAMAGED") }

sealed interface NfcAction {
    data object Idle : NfcAction
    data object ReadCopy : NfcAction
    data class WriteCopy(val copyId: Long) : NfcAction
}

sealed interface NfcResult {
    data class Read(val payload: String) : NfcResult
    data class Written(val copyId: Long, val payload: String) : NfcResult
    data class Failed(val message: String) : NfcResult
}

class LibraryViewModel(
    private val bookDao: BookDao,
    private val copyDao: CopyDao,
    private val sessionStore: RememberedSessionStore,
    private val api: LibraryApiService,
    private val appSettingsStore: AppSettingsStore,
    private val loanReminderScheduler: LoanReminderScheduler
) : ViewModel() {
    private val _books = MutableStateFlow<List<BookDto>>(emptyList())
    val books: StateFlow<List<BookDto>> = _books.asStateFlow()
    private val _loans = MutableStateFlow<List<LoanSummary>>(emptyList())
    val loans: StateFlow<List<LoanSummary>> = _loans.asStateFlow()
    private val _students = MutableStateFlow<List<StudentDto>>(emptyList())
    val students: StateFlow<List<StudentDto>> = _students.asStateFlow()
    private val _staff = MutableStateFlow<List<StaffDto>>(emptyList())
    val staff: StateFlow<List<StaffDto>> = _staff.asStateFlow()
    private val _copiesByBook = MutableStateFlow<Map<Long, List<CopyDto>>>(emptyMap())
    val copiesByBook: StateFlow<Map<Long, List<CopyDto>>> = _copiesByBook.asStateFlow()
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
    private val _scannedCopy = MutableStateFlow<CopyDto?>(null)
    val scannedCopy: StateFlow<CopyDto?> = _scannedCopy.asStateFlow()
    private val _scannedBook = MutableStateFlow<BookDto?>(null)
    val scannedBook: StateFlow<BookDto?> = _scannedBook.asStateFlow()
    private val _discoveredBook = MutableStateFlow<BookDto?>(null)
    val discoveredBook: StateFlow<BookDto?> = _discoveredBook.asStateFlow()
    private val _returnReceipt = MutableStateFlow<String?>(null)
    val returnReceipt: StateFlow<String?> = _returnReceipt.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _connectionStatus = MutableStateFlow("Sin conexión")
    val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()
    private val _loanNotificationsEnabled = MutableStateFlow(appSettingsStore.areLoanNotificationsEnabled())
    val loanNotificationsEnabled: StateFlow<Boolean> = _loanNotificationsEnabled.asStateFlow()
    private val _isRestoringSession = MutableStateFlow(true)
    val isRestoringSession: StateFlow<Boolean> = _isRestoringSession.asStateFlow()

    init {
        viewModelScope.launch {
            bookDao.observeAll().collectLatest { cached ->
                _books.value = cached.map { it.toDto() }
            }
        }
        viewModelScope.launch {
            try { restoreRememberedSession() } finally { _isRestoringSession.value = false }
        }
    }

    fun login(identifier: String, password: String) {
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
                val session = requireBody(api.login(LoginRequestDto(cleaned)))
                if (!session.authenticated) throw IllegalStateException("No fue posible validar el acceso. Revisa tus datos e inténtalo otra vez.")
                val serverRole = parseRole(session.role)
                val saved = runCatching { withContext(Dispatchers.IO) { sessionStore.save(cleaned, password, serverRole.name) } }.isSuccess
                applySession(session.userId, serverRole)
                try {
                    syncFromBackend()
                    _message.value = if (saved) "¡Bienvenido! Tu información está actualizada." else "Iniciaste sesión, pero no pudimos recordar la sesión en este dispositivo."
                } catch (_: Exception) {
                    _connectionStatus.value = "Actualización pendiente"
                    _message.value = "Iniciaste sesión, pero no pudimos actualizar todos tus datos. Intenta actualizar más tarde."
                }
            } catch (error: IOException) {
                ApiAuthState.clear()
                _connectionStatus.value = "Sin conexión"
                _message.value = "No pudimos conectarnos. Revisa tu conexión e inténtalo de nuevo."
            } catch (_: Exception) {
                ApiAuthState.clear()
                _userId.value = null
                _connectionStatus.value = "Revisa tus datos"
                _message.value = "No se pudo iniciar sesión. Revisa tu usuario y contraseña e inténtalo de nuevo."
            }
        }
    }

    private suspend fun restoreRememberedSession() {
        val remembered = runCatching { withContext(Dispatchers.IO) { sessionStore.load() } }.getOrNull() ?: return
        ApiAuthState.setCredentials(remembered.identifier, remembered.password)
        try {
            val response = api.login(LoginRequestDto(remembered.identifier))
            if (response.code() == 401 || response.code() == 403) {
                withContext(Dispatchers.IO) { sessionStore.clear() }
                ApiAuthState.clear()
                _message.value = "La sesión guardada ya no es válida. Inicia sesión de nuevo."
                return
            }
            val session = requireBody(response)
            if (!session.authenticated) throw IllegalStateException("Sesión no válida")
            applySession(session.userId, parseRole(session.role))
            syncFromBackend()
        } catch (_: IOException) {
            _connectionStatus.value = "Sin conexión"
        } catch (_: Exception) {
            withContext(Dispatchers.IO) { sessionStore.clear() }
            ApiAuthState.clear()
            _userId.value = null
        }
    }

    private fun parseRole(raw: String): UserRole = when (raw.trim().uppercase()) {
        "ADMIN" -> UserRole.ADMIN
        "LIBRARIAN" -> UserRole.LIBRARIAN
        "STUDENT" -> UserRole.STUDENT
        else -> throw IllegalStateException("El servidor devolvió un rol no reconocido.")
    }

    private fun applySession(id: String, role: UserRole) {
        _userId.value = id
        _role.value = role
        _tab.value = LibraryTab.HOME
        _scannedBook.value = null
        _scannedCopy.value = null
        _loanFilterStudent.value = null
    }

    fun logout() {
        sessionStore.clear()
        ApiAuthState.clear()
        _userId.value = null
        _scannedBook.value = null
        _scannedCopy.value = null
        _discoveredBook.value = null
        _nfcAction.value = NfcAction.Idle
        _message.value = null
        _returnReceipt.value = null
        _loans.value = emptyList()
        _students.value = emptyList()
        _staff.value = emptyList()
        _loanFilterStudent.value = null
        _transactionMode.value = TransactionMode.BORROW
        _tab.value = LibraryTab.HOME
        _connectionStatus.value = "Sin conexión"
        loanReminderScheduler.cancelAll()
    }

    fun setLoanNotificationsEnabled(enabled: Boolean) {
        if (_role.value != UserRole.STUDENT) return
        _loanNotificationsEnabled.value = enabled
        appSettingsStore.setLoanNotificationsEnabled(enabled)
        if (enabled) updateLoanReminderSchedule(_loans.value) else loanReminderScheduler.cancelAll()
    }

    fun selectTab(tab: LibraryTab) {
        val allowed = when (_role.value) {
            UserRole.STUDENT -> tab != LibraryTab.STUDENTS
            UserRole.ADMIN -> tab != LibraryTab.SCAN
            UserRole.LIBRARIAN -> true
        }
        if (!allowed) return
        _tab.value = tab
        if (tab != LibraryTab.SCAN) _nfcAction.value = NfcAction.Idle
        if (tab == LibraryTab.LOANS) showAllLoans()
    }

    fun setTransactionMode(mode: TransactionMode) {
        if (_role.value != UserRole.STUDENT || mode != TransactionMode.BORROW) return
        _transactionMode.value = mode
        _scannedBook.value = null
        _scannedCopy.value = null
        _message.value = null
    }

    fun startBookScan() {
        if (_role.value != UserRole.STUDENT && _role.value != UserRole.LIBRARIAN) return
        _transactionMode.value = if (_role.value == UserRole.LIBRARIAN) TransactionMode.RETURN else TransactionMode.BORROW
        _scannedBook.value = null
        _scannedCopy.value = null
        _returnReceipt.value = null
        _nfcAction.value = NfcAction.ReadCopy
        _tab.value = LibraryTab.SCAN
        _message.value = if (_role.value == UserRole.LIBRARIAN) "Escanea la etiqueta única del ejemplar para registrar su devolución." else "Acerca el teléfono a la etiqueta NFC del ejemplar que deseas solicitar."
    }

    fun cancelScan() {
        _nfcAction.value = NfcAction.Idle
        _scannedBook.value = null
        _scannedCopy.value = null
        _message.value = null
    }

    fun addBook(title: String, author: String, category: String, coverBytes: ByteArray? = null) {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        if (title.isBlank() || author.isBlank() || category.isBlank()) {
            _message.value = "Completa título, autor y categoría."
            return
        }
        viewModelScope.launch {
            try {
                val created = requireBody(api.addBook(BookInputDto(title.trim(), author.trim(), category.trim())))
                bookDao.upsert(created.toEntity())
                val initialCopies = requireBody(api.listCopies(created.id))
                val initialCopy = initialCopies.minByOrNull { it.id }
                    ?: throw IllegalStateException("El título quedó registrado, pero no encontramos su primer ejemplar.")
                copyDao.upsertAll(initialCopies.map { it.toEntity() })
                _books.value = _books.value.filterNot { it.id == created.id } + created
                _nfcAction.value = NfcAction.WriteCopy(initialCopy.id)
                if (coverBytes != null) {
                    try {
                        val part = MultipartBody.Part.createFormData("file", "portada.jpg", RequestBody.create(MediaType.parse("image/jpeg"), coverBytes))
                        requireSuccess(api.uploadBookImage(created.id, part))
                        BookCoverCache.invalidate(created.id)
                    } catch (_: Exception) {
                        _message.value = "El título y su ejemplar se registraron, pero no pudimos guardar la portada. Acerca una etiqueta NFC vacía para enlazarlo; después podrás corregir la imagen."
                        return@launch
                    }
                }
                _connectionStatus.value = "Conectado"
                _message.value = if (coverBytes == null) "El título se agregó. Acerca una etiqueta NFC vacía para enlazar su primer ejemplar." else "El título se agregó con su portada. Acerca una etiqueta NFC vacía para enlazar su primer ejemplar."
            } catch (error: Exception) {
                showError(error, "No se pudo agregar el título.")
            }
        }
    }

    /** El personal autorizado registra nuevos ejemplares y sus etiquetas NFC. */
    fun addCopy(bookId: Long) {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        viewModelScope.launch {
            try {
                val copy = requireBody(api.addCopy(bookId))
                copyDao.upsert(copy.toEntity())
                refreshOneBook(bookId)
                _nfcAction.value = NfcAction.WriteCopy(copy.id)
                _message.value = "Ejemplar creado. Acerca una etiqueta NFC vacía para enlazarlo."
            } catch (error: Exception) {
                showError(error, "No se pudo agregar el ejemplar.")
            }
        }
    }

    fun loadCopies(bookId: Long) {
        if (_role.value == UserRole.STUDENT) return
        viewModelScope.launch {
            try {
                val copies = requireBody(api.listCopies(bookId))
                _copiesByBook.value = _copiesByBook.value + (bookId to copies)
            } catch (error: Exception) {
                showError(error, "No se pudieron cargar los ejemplares.")
            }
        }
    }

    /** Regraba la etiqueta esperada para una copia ya existente. */
    fun rewriteCopyTag(copyId: Long) {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        _nfcAction.value = NfcAction.WriteCopy(copyId)
        _message.value = "Acerca una etiqueta NFC escribible para el ejemplar $copyId."
    }

    fun updateBook(bookId: Long, title: String, author: String, category: String, coverBytes: ByteArray?, removeCover: Boolean) {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        if (title.isBlank() || author.isBlank() || category.isBlank()) {
            _message.value = "Completa título, autor y categoría."
            return
        }
        if (coverBytes != null && coverBytes.isEmpty()) {
            _message.value = "La imagen seleccionada no es válida. Elige otra o quítala con la X."
            return
        }
        viewModelScope.launch {
            try {
                val updated = requireBody(api.updateBook(bookId, BookInputDto(title.trim(), author.trim(), category.trim())))
                bookDao.upsert(updated.toEntity())
                if (coverBytes != null) {
                    val part = MultipartBody.Part.createFormData("file", "portada.jpg", RequestBody.create(MediaType.parse("image/jpeg"), coverBytes))
                    requireSuccess(api.uploadBookImage(bookId, part))
                } else if (removeCover) requireSuccess(api.deleteBookImage(bookId))
                if (coverBytes != null || removeCover) BookCoverCache.invalidate(bookId)
                _message.value = "Se actualizaron los datos del título y su portada."
            } catch (error: Exception) {
                showError(error, "No se pudieron guardar los cambios del título.")
            }
        }
    }

    fun deleteBook(bookId: Long) {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        viewModelScope.launch {
            try {
                requireSuccess(api.deleteBook(bookId))
                bookDao.deleteById(bookId)
                BookCoverCache.invalidate(bookId)
                _message.value = "El título se quitó del catálogo."
            } catch (error: Exception) { showError(error, "No se pudo quitar el título.") }
        }
    }

    fun addStudent(matricula: String, fullName: String, password: String) {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        if (matricula.isBlank() || fullName.isBlank() || password.length < 12) {
            _message.value = "Escribe matrícula, nombre y una contraseña de al menos 12 caracteres."
            return
        }
        viewModelScope.launch {
            try {
                requireBody(api.addStudent(StudentInputDto(matricula.trim(), fullName.trim(), password)))
                refreshStudents()
                _message.value = "El alumno se agregó correctamente."
            } catch (error: Exception) { showError(error, "No se pudo agregar al alumno.") }
        }
    }

    fun updateStudent(student: StudentDto, fullName: String, active: Boolean, newPassword: String = "") {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        if (fullName.isBlank() || (newPassword.isNotBlank() && newPassword.length < 12)) {
            _message.value = if (fullName.isBlank()) "Escribe el nombre completo del alumno." else "La nueva contraseña debe tener al menos 12 caracteres."
            return
        }
        viewModelScope.launch {
            try {
                val changed = requireBody(api.updateStudent(student.matricula, StudentUpdateDto(fullName.trim(), active, newPassword.takeIf { it.isNotBlank() })))
                _students.value = _students.value.map { if (it.matricula == changed.matricula) changed else it }
                _message.value = "Los datos del alumno se actualizaron."
            } catch (error: Exception) { showError(error, "No se pudieron guardar los cambios.") }
        }
    }

    fun deactivateStudent(student: StudentDto) {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        viewModelScope.launch {
            try {
                requireSuccess(api.deactivateStudent(student.matricula))
                _students.value = _students.value.map { if (it.matricula == student.matricula) it.copy(active = false) else it }
                _message.value = "La cuenta del alumno quedó desactivada."
            } catch (error: Exception) { showError(error, "No se pudo actualizar la cuenta.") }
        }
    }

    fun addStaff(username: String, fullName: String, role: String, password: String) {
        if (_role.value != UserRole.ADMIN) return
        val cleanedUsername = username.trim()
        val cleanedName = fullName.trim()
        if (cleanedUsername.isBlank() || cleanedName.isBlank()) {
            _message.value = "Escribe el usuario y el nombre completo del integrante del personal."
            return
        }
        if (role !in setOf("ADMIN", "LIBRARIAN")) {
            _message.value = "Elige un perfil de administración o bibliotecario."
            return
        }
        if (password.length < 12) {
            _message.value = "La contraseña debe tener al menos 12 caracteres."
            return
        }
        viewModelScope.launch {
            try {
                requireBody(api.addStaff(StaffInputDto(cleanedUsername, cleanedName, role, password)))
                refreshStaff()
                _message.value = "La cuenta de personal se agregó correctamente."
            } catch (error: Exception) { showError(error, "No se pudo agregar la cuenta de personal.") }
        }
    }

    fun updateStaff(staff: StaffDto, fullName: String, active: Boolean, newPassword: String = "") {
        if (_role.value != UserRole.ADMIN) return
        if (fullName.isBlank()) {
            _message.value = "Escribe el nombre completo del integrante del personal."
            return
        }
        if (newPassword.isNotBlank() && newPassword.length < 12) {
            _message.value = "La nueva contraseña debe tener al menos 12 caracteres."
            return
        }
        viewModelScope.launch {
            try {
                val updated = requireBody(api.updateStaff(staff.username, StaffUpdateDto(fullName.trim(), active, newPassword.takeIf { it.isNotBlank() })))
                _staff.value = _staff.value.map { if (it.username == updated.username) updated else it }
                _message.value = "Los datos de la cuenta de personal se actualizaron."
            } catch (error: Exception) { showError(error, "No se pudieron guardar los cambios de personal.") }
        }
    }

    fun refreshStaffList() {
        if (_role.value != UserRole.ADMIN) return
        viewModelScope.launch {
            try { refreshStaff(); _connectionStatus.value = "Conectado" }
            catch (error: Exception) { showError(error, "No se pudo actualizar la lista de personal.") }
        }
    }

    fun showStudentHistory(matricula: String) {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        _loanFilterStudent.value = matricula
        _tab.value = LibraryTab.LOANS
        viewModelScope.launch {
            try { _loans.value = requireBody(api.listLoans(matricula)).map(LoanDto::toSummary) }
            catch (error: Exception) { showError(error, "No se pudo cargar el historial del alumno.") }
        }
    }

    fun showAllLoans() {
        _loanFilterStudent.value = null
        if (_userId.value == null) return
        viewModelScope.launch {
            try {
                val borrower = if (_role.value == UserRole.STUDENT) _userId.value else null
                _loans.value = requireBody(api.listLoans(borrower)).map(LoanDto::toSummary)
                updateLoanReminderSchedule(_loans.value)
            } catch (error: Exception) { showError(error, "No se pudo cargar el historial.") }
        }
    }

    fun startBorrowScan() {
        if (_role.value == UserRole.STUDENT) startBookScan()
    }

    fun discoverBook() {
        if (_role.value != UserRole.STUDENT) return
        val available = _books.value.filter { it.availableCopies > 0 }
        if (available.isEmpty()) {
            _discoveredBook.value = null
            _message.value = "Por ahora no hay ejemplares disponibles. Vuelve a intentarlo más tarde."
            return
        }
        val exploredCategories = _loans.value.mapNotNull { loan -> _books.value.firstOrNull { it.id == loan.bookId }?.category }.toSet()
        val unexplored = available.filter { it.category !in exploredCategories }
        _discoveredBook.value = (unexplored.ifEmpty { available }).random()
        _message.value = "¡Una lectura sorpresa para ti: ${_discoveredBook.value?.title}!"
    }

    fun onNfcResult(result: NfcResult) {
        when (result) {
            is NfcResult.Failed -> { _nfcAction.value = NfcAction.Idle; _message.value = result.message }
            is NfcResult.Written -> viewModelScope.launch {
                _nfcAction.value = NfcAction.Idle
                try {
                    val copy = requireBody(api.bindCopyTag(result.copyId, TagInputDto(result.payload)))
                    copyDao.upsert(copy.toEntity())
                    _message.value = "La etiqueta NFC quedó vinculada al ejemplar ${copy.id}."
                } catch (_: Exception) {
                    _message.value = "La etiqueta se escribió, pero no pudimos registrarla. Revisa la conexión antes de usarla."
                }
            }
            is NfcResult.Read -> resolveScannedTag(result.payload)
        }
    }

    private fun resolveScannedTag(rawPayload: String) {
        if (_nfcAction.value != NfcAction.ReadCopy) return
        val payload = rawPayload.trim()
        if (_role.value != UserRole.STUDENT && _role.value != UserRole.LIBRARIAN) return
        viewModelScope.launch {
            try {
                // El servidor valida que esta etiqueta siga vinculada a esa copia; la caché sola podría estar desactualizada.
                val copy = requireBody(api.getCopyByTag(payload))
                copyDao.upsert(copy.toEntity())
                _nfcAction.value = NfcAction.Idle
                if (copy.tagPayload != null && copy.tagPayload != payload) {
                    _message.value = "Esta etiqueta no pertenece a este libro. Pide ayuda en biblioteca."
                    return@launch
                }
                val currentCopyTag = payload == "EJEMPLAR:${copy.id}"
                val migratedLegacyTag = payload.startsWith("LIBRO:") && copy.tagPayload == payload
                if (!currentCopyTag && !migratedLegacyTag) {
                    _message.value = "No reconocimos esta etiqueta. Pide que la vinculen de nuevo en biblioteca."
                    return@launch
                }
                if (_role.value == UserRole.LIBRARIAN) {
                    val book = _books.value.firstOrNull { it.id == copy.bookId } ?: fetchBook(copy.bookId)
                    _scannedCopy.value = copy
                    _scannedBook.value = book
                    _returnReceipt.value = null
                    _message.value = "Registra la condición del ejemplar y sus observaciones antes de confirmar la devolución."
                    return@launch
                }
                val book = _books.value.firstOrNull { it.id == copy.bookId } ?: fetchBook(copy.bookId)
                _scannedCopy.value = copy
                _scannedBook.value = book
                _message.value = if (copy.available) "Ejemplar disponible. Revisa los datos y confirma la solicitud." else "Este ejemplar ya está prestado."
            } catch (error: Exception) {
                _nfcAction.value = NfcAction.Idle
                showError(error, "No encontramos ese ejemplar. Pide ayuda en biblioteca.")
            }
        }
    }

    fun confirmTransaction() {
        if (_role.value != UserRole.STUDENT) return
        val copy = _scannedCopy.value ?: run { _message.value = "Primero escanea una etiqueta de ejemplar."; return }
        if (!copy.available) { _message.value = "Ese ejemplar ya está prestado."; return }
        val currentUser = _userId.value ?: return
        viewModelScope.launch {
            try {
                val loan = requireBody(api.borrow(BorrowRequestDto(copyId = copy.id, borrowerId = currentUser)))
                copyDao.upsert(copy.copy(available = false, borrowerId = currentUser, dueAtMillis = loan.dueAtMillis).toEntity())
                refreshOneBook(copy.bookId)
                refreshLoansAfterWrite()
                _message.value = "Préstamo registrado para el ejemplar ${copy.id}. Tienes 14 días para devolverlo en biblioteca."
                _scannedCopy.value = null
                _scannedBook.value = null
                _connectionStatus.value = "Conectado"
            } catch (error: Exception) { showError(error, "No se registró el préstamo. Revisa tu conexión e inténtalo de nuevo.") }
        }
    }

    fun confirmReturnCondition(conditionStatus: String, observations: String) {
        if (_role.value != UserRole.LIBRARIAN) return
        val condition = ReturnCondition.entries.firstOrNull { it.wireValue == conditionStatus } ?: return
        val note = observations.trim()
        if (condition == ReturnCondition.DAMAGED && note.isBlank()) {
            _message.value = "Describe el daño o detalle observado antes de confirmar."
            return
        }
        val copy = _scannedCopy.value ?: run { _message.value = "Primero escanea una etiqueta de ejemplar."; return }
        returnCopyForLibrarian(copy, condition.wireValue, note)
    }

    private fun returnCopyForLibrarian(copy: CopyDto, conditionStatus: String, observations: String) {
        try {
            // La devolución se identifica por copyId; la identidad del prestatario nunca la elige el cliente.
            viewModelScope.launch {
                try {
                    val returned = requireBody(api.returnCopy(ReturnRequestDto(copyId = copy.id, conditionStatus = conditionStatus, observations = observations)))
                    if (returned.copyId != copy.id) throw IllegalStateException("El servidor devolvió un identificador de ejemplar inesperado.")
                    copyDao.upsert(copy.copy(available = true, borrowerId = null, dueAtMillis = null).toEntity())
                    refreshOneBook(copy.bookId)
                    refreshLoansAfterWrite()
                    val name = returned.borrowerName?.takeIf { it.isNotBlank() }
                    val borrower = if (name == null) returned.borrowerId else "$name (${returned.borrowerId})"
                    val conditionLabel = if (conditionStatus == ReturnCondition.GOOD.wireValue) "Buen estado" else "Con daño o detalles"
                    val noteText = returned.observations?.takeIf { it.isNotBlank() } ?: observations.takeIf { it.isNotBlank() }
                    val receipt = buildString {
                        append("Devolución registrada. Prestatario: $borrower. Ejemplar ${returned.copyId} disponible. Condición: $conditionLabel.")
                        if (noteText != null) append(" Observaciones: $noteText")
                    }
                    _returnReceipt.value = receipt
                    _message.value = receipt
                    _scannedCopy.value = null
                    _scannedBook.value = null
                    _connectionStatus.value = "Conectado"
                } catch (error: Exception) {
                    showError(error, "No se registró la devolución. Verifica el ejemplar e inténtalo de nuevo.")
                }
            }
        } catch (error: Exception) {
            showError(error, "No se registró la devolución. Verifica el ejemplar e inténtalo de nuevo.")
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
                _books.value = bookDao.observeAll().first().map { it.toDto() }
                _message.value = "No pudimos actualizar la información. Se conserva la caché disponible."
            }
        }
    }

    private suspend fun syncFromBackend() {
        val remoteBooks = requireBody(api.listBooks())
        bookDao.upsertAll(remoteBooks.map { it.toEntity() })
        _books.value = remoteBooks
        // Copias cacheadas por separado; un fallo de una lista no borra la caché previa.
        remoteBooks.forEach { book ->
            runCatching { requireBody(api.listCopies(book.id)) }.getOrNull()?.let { copies ->
                if (copies.isNotEmpty()) copyDao.upsertAll(copies.map { it.toEntity() })
            }
        }
        val borrower = if (_role.value == UserRole.STUDENT) _userId.value else null
        _loans.value = requireBody(api.listLoans(if (_role.value == UserRole.ADMIN) _loanFilterStudent.value else borrower)).map(LoanDto::toSummary)
        updateLoanReminderSchedule(_loans.value)
        if (_role.value == UserRole.ADMIN || _role.value == UserRole.LIBRARIAN) {
            refreshStudents()
        }
        if (_role.value == UserRole.ADMIN) {
            refreshStaff()
        }
        _connectionStatus.value = "Conectado"
    }

    private suspend fun refreshOneBook(bookId: Long) {
        val book = fetchBook(bookId)
        bookDao.upsert(book.toEntity())
        _books.value = _books.value.filterNot { it.id == book.id } + book
    }

    private suspend fun fetchBook(bookId: Long): BookDto = requireBody(api.listBooks()).firstOrNull { it.id == bookId }
        ?: throw IllegalStateException("El título asociado al ejemplar ya no aparece en el catálogo.")

    private suspend fun refreshStudents() {
        if (_role.value != UserRole.ADMIN && _role.value != UserRole.LIBRARIAN) return
        _students.value = requireBody(api.listStudents()).sortedBy { it.fullName.lowercase() }
    }

    private suspend fun refreshStaff() {
        if (_role.value != UserRole.ADMIN) return
        _staff.value = requireBody(api.listStaff()).sortedWith(compareBy<StaffDto> { it.role }.thenBy { it.fullName.lowercase() })
    }

    private suspend fun refreshLoansAfterWrite() {
        runCatching {
            val borrower = if (_role.value == UserRole.STUDENT) _userId.value else null
            _loans.value = requireBody(api.listLoans(borrower)).map(LoanDto::toSummary)
            updateLoanReminderSchedule(_loans.value)
        }
    }

    private fun updateLoanReminderSchedule(loans: List<LoanSummary>) {
        if (_userId.value != null && _role.value == UserRole.STUDENT && _loanNotificationsEnabled.value) loanReminderScheduler.syncActiveLoans(loans)
        else loanReminderScheduler.cancelAll()
    }

    private fun BookEntity.toDto() = BookDto(id, title, author, category, totalCopies, availableCopies)
    private fun CopyEntity.toDto() = CopyDto(id, bookId, tagPayload, available, borrowerId, dueAtMillis)

    private fun <T> requireBody(response: Response<T>): T {
        requireSuccess(response)
        return response.body() ?: throw IllegalStateException("No recibimos información. Inténtalo de nuevo.")
    }

    private fun requireSuccess(response: Response<*>) {
        if (response.isSuccessful) return
        if (response.code() == 401) throw IllegalStateException("Usuario o contraseña incorrectos.")
        if (response.code() == 403) throw IllegalStateException("No tienes permiso para realizar esta acción.")
        val raw = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
        val detail = raw?.let { body -> runCatching {
            val json = JSONObject(body)
            json.optString("detail").takeIf { it.isNotBlank() } ?: json.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull() }
        throw IllegalStateException(detail ?: "No se pudo completar la solicitud. Inténtalo más tarde.")
    }

    private fun showError(error: Exception, fallback: String) {
        if (error is IOException) _connectionStatus.value = "Sin conexión"
        val message = error.message.orEmpty()
        val technicalDetail = listOf("HTTP", "server", "servidor", "connection", "timeout", "exception", "JSON", "SQL", "retrofit")
            .any { message.contains(it, ignoreCase = true) }
        _message.value = if (technicalDetail) fallback else message.ifBlank { fallback }
    }

    fun clearMessage() { _message.value = null }
    fun clearReturnReceipt() { _returnReceipt.value = null }
}
