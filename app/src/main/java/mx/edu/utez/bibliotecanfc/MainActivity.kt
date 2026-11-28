package mx.edu.utez.bibliotecanfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import mx.edu.utez.bibliotecanfc.presentation.LibraryViewModel
import mx.edu.utez.bibliotecanfc.presentation.LibraryViewModelFactory
import mx.edu.utez.bibliotecanfc.presentation.NfcAction
import mx.edu.utez.bibliotecanfc.presentation.NfcResult
import mx.edu.utez.bibliotecanfc.data.LibraryApi
import mx.edu.utez.bibliotecanfc.data.LibraryDatabase
import mx.edu.utez.bibliotecanfc.data.AppSettingsStore
import mx.edu.utez.bibliotecanfc.data.LoanReminderScheduler
import mx.edu.utez.bibliotecanfc.data.RememberedSessionStore
import mx.edu.utez.bibliotecanfc.ui.LibraryApp
import java.nio.charset.Charset
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    @Volatile private var activeNfcAction: NfcAction = NfcAction.Idle
    @Volatile private var readerModeEnabled = false
    @Volatile private var onNfcResult: ((NfcResult) -> Unit)? = null
    private val tagHandled = AtomicBoolean(false)

    private val readerCallback = NfcAdapter.ReaderCallback { tag -> handleTag(tag) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        val dao = LibraryDatabase.getInstance(applicationContext).bookDao()
        val sessionStore = RememberedSessionStore(applicationContext)
        val appSettingsStore = AppSettingsStore(applicationContext)
        val loanReminderScheduler = LoanReminderScheduler(applicationContext)

        setContent {
            var darkTheme by remember { mutableStateOf(appSettingsStore.isDarkThemeEnabled()) }
            val libraryViewModel: LibraryViewModel = viewModel(
                factory = LibraryViewModelFactory(
                    dao,
                    LibraryApi.service,
                    sessionStore,
                    appSettingsStore,
                    loanReminderScheduler
                )
            )
            val nfcAction by libraryViewModel.nfcAction.collectAsState()
            SideEffect {
                configureNfc(nfcAction, libraryViewModel::onNfcResult)
            }
            LibraryApp(
                viewModel = libraryViewModel,
                darkTheme = darkTheme,
                onDarkThemeChange = { enabled ->
                    darkTheme = enabled
                    appSettingsStore.setDarkThemeEnabled(enabled)
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        syncReaderMode()
    }

    override fun onPause() {
        disableReaderMode()
        super.onPause()
    }

    private fun configureNfc(action: NfcAction, callback: (NfcResult) -> Unit) {
        onNfcResult = callback
        if (action == NfcAction.Idle) {
            activeNfcAction = NfcAction.Idle
            disableReaderMode()
            return
        }
        val adapter = nfcAdapter
        if (adapter == null) {
            activeNfcAction = NfcAction.Idle
            callback(NfcResult.Failed("Este dispositivo no cuenta con NFC."))
            return
        }
        if (!adapter.isEnabled) {
            activeNfcAction = NfcAction.Idle
            callback(NfcResult.Failed("Activa NFC en los ajustes del teléfono e inténtalo de nuevo."))
            return
        }
        if (activeNfcAction != action && readerModeEnabled) disableReaderMode()
        if (activeNfcAction != action) tagHandled.set(false)
        activeNfcAction = action
        syncReaderMode()
    }

    private fun syncReaderMode() {
        val adapter = nfcAdapter ?: return
        if (!adapter.isEnabled || activeNfcAction == NfcAction.Idle || readerModeEnabled || isFinishing) return
        try {
            adapter.enableReaderMode(
                this,
                readerCallback,
                NfcAdapter.FLAG_READER_NFC_A or
                    NfcAdapter.FLAG_READER_NFC_B or
                    NfcAdapter.FLAG_READER_NFC_F or
                    NfcAdapter.FLAG_READER_NFC_V or
                    NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS,
                null
            )
            readerModeEnabled = true
        } catch (_: SecurityException) {
            runOnUiThread { onNfcResult?.invoke(NfcResult.Failed("No se pudo activar el lector NFC.")) }
        }
    }

    private fun disableReaderMode() {
        if (!readerModeEnabled) return
        try {
            nfcAdapter?.disableReaderMode(this)
        } catch (_: SecurityException) {
            // La actividad ya no está en primer plano.
        }
        readerModeEnabled = false
    }

    private fun handleTag(tag: Tag) {
        if (!tagHandled.compareAndSet(false, true)) return
        when (val action = activeNfcAction) {
            NfcAction.Idle -> Unit
            NfcAction.ReadBook -> {
                val payload = readTextPayload(tag) ?: "UID:${tag.id.joinToString("") { byte -> "%02X".format(byte.toInt() and 0xFF) }}"
                runOnUiThread { onNfcResult?.invoke(NfcResult.Read(payload)) }
            }
            is NfcAction.WriteBook -> {
                val payload = "LIBRO:${action.bookId}"
                val written = writeTextPayload(tag, payload)
                runOnUiThread {
                    if (written) onNfcResult?.invoke(NfcResult.Written(action.bookId, payload))
                    else onNfcResult?.invoke(NfcResult.Failed("No se pudo guardar la etiqueta. Prueba con otra etiqueta NFC."))
                }
            }
        }
    }

    private fun readTextPayload(tag: Tag): String? {
        val ndef = Ndef.get(tag) ?: return null
        return try {
            ndef.connect()
            val records = ndef.ndefMessage?.records.orEmpty()
            records.firstNotNullOfOrNull { record ->
                if (record.tnf != NdefRecord.TNF_WELL_KNOWN || !record.type.contentEquals(NdefRecord.RTD_TEXT)) {
                    null
                } else {
                    val bytes = record.payload
                    if (bytes.isEmpty()) null else {
                        val status = bytes[0].toInt() and 0xFF
                        val languageLength = status and 0x3F
                        val textStart = 1 + languageLength
                        if (textStart > bytes.size) null
                        else {
                            val charset = if ((status and 0x80) == 0) "UTF-8" else "UTF-16"
                            String(bytes, textStart, bytes.size - textStart, Charset.forName(charset))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            try { ndef.close() } catch (_: Exception) { }
        }
    }

    private fun writeTextPayload(tag: Tag, text: String): Boolean {
        val message = NdefMessage(arrayOf(NdefRecord.createTextRecord("es", text)))
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            return try {
                ndef.connect()
                if (!ndef.isWritable || ndef.maxSize < message.toByteArray().size) return false
                ndef.writeNdefMessage(message)
                true
            } catch (_: Exception) {
                false
            } finally {
                try { ndef.close() } catch (_: Exception) { }
            }
        }

        val formatable = NdefFormatable.get(tag) ?: return false
        return try {
            formatable.connect()
            formatable.format(message)
            true
        } catch (_: Exception) {
            false
        } finally {
            try { formatable.close() } catch (_: Exception) { }
        }
    }
}
