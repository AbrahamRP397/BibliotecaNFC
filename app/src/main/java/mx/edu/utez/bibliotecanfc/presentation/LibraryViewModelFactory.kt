package mx.edu.utez.bibliotecanfc.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import mx.edu.utez.bibliotecanfc.data.AppSettingsStore
import mx.edu.utez.bibliotecanfc.data.BookDao
import mx.edu.utez.bibliotecanfc.data.CopyDao
import mx.edu.utez.bibliotecanfc.data.LibraryApiService
import mx.edu.utez.bibliotecanfc.data.LoanReminderScheduler
import mx.edu.utez.bibliotecanfc.data.RememberedSessionStore

class LibraryViewModelFactory(
    private val bookDao: BookDao,
    private val copyDao: CopyDao,
    private val api: LibraryApiService,
    private val sessionStore: RememberedSessionStore,
    private val appSettingsStore: AppSettingsStore,
    private val loanReminderScheduler: LoanReminderScheduler
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LibraryViewModel::class.java)) {
            return LibraryViewModel(bookDao, copyDao, sessionStore, api, appSettingsStore, loanReminderScheduler) as T
        }
        throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
    }
}
