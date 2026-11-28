package mx.edu.utez.bibliotecanfc.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import mx.edu.utez.bibliotecanfc.data.BookDao
import mx.edu.utez.bibliotecanfc.data.LibraryApi
import mx.edu.utez.bibliotecanfc.data.LibraryApiService
import mx.edu.utez.bibliotecanfc.data.RememberedSessionStore

class LibraryViewModelFactory(
    private val bookDao: BookDao,
    private val api: LibraryApiService = LibraryApi.service,
    private val sessionStore: RememberedSessionStore
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LibraryViewModel::class.java)) {
            return LibraryViewModel(bookDao, sessionStore, api) as T
        }
        throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
    }
}
