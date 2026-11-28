package mx.edu.utez.bibliotecanfc.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Sesión cifrada localmente; el archivo vive en noBackupFilesDir y no se incluye en respaldos. */
data class RememberedSession(
    val identifier: String,
    val password: String,
    val role: String
)

class RememberedSessionStore(context: Context) {
    private val directory = context.applicationContext.noBackupFilesDir
    private val sessionFile = File(directory, SESSION_FILE_NAME)

    @Synchronized
    fun save(identifier: String, password: String, role: String) {
        val payload = ByteArrayOutputStream().also { buffer ->
            DataOutputStream(buffer).use { output ->
                output.writeUTF(identifier)
                output.writeUTF(password)
                output.writeUTF(role)
            }
        }.toByteArray()

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey() ?: throw IllegalStateException("No se pudo proteger la sesión."))
        val encrypted = cipher.iv + cipher.doFinal(payload)
        val temporaryFile = File(directory, "$SESSION_FILE_NAME.tmp")
        FileOutputStream(temporaryFile).use { output ->
            output.write(encrypted)
            output.fd.sync()
        }
        if (sessionFile.exists() && !sessionFile.delete()) {
            temporaryFile.delete()
            throw IllegalStateException("No se pudo actualizar la sesión guardada.")
        }
        if (!temporaryFile.renameTo(sessionFile)) {
            temporaryFile.delete()
            throw IllegalStateException("No se pudo guardar la sesión en este dispositivo.")
        }
    }

    @Synchronized
    fun load(): RememberedSession? {
        if (!sessionFile.isFile) return null
        return try {
            val stored = sessionFile.readBytes()
            if (stored.size <= NONCE_LENGTH + GCM_TAG_LENGTH_BYTES) throw IllegalStateException("Registro inválido.")
            val key = getOrCreateKey(createIfMissing = false) ?: throw IllegalStateException("No se encontró la llave local.")
            val nonce = stored.copyOfRange(0, NONCE_LENGTH)
            val ciphertext = stored.copyOfRange(NONCE_LENGTH, stored.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce))
            val decrypted = cipher.doFinal(ciphertext)
            DataInputStream(ByteArrayInputStream(decrypted)).use { input ->
                val session = RememberedSession(
                    identifier = input.readUTF(),
                    password = input.readUTF(),
                    role = input.readUTF()
                )
                if (input.available() != 0 || session.identifier.isBlank() || session.password.isBlank()) {
                    throw IllegalStateException("Registro inválido.")
                }
                session
            }
        } catch (_: Exception) {
            discardInvalidSession()
            null
        }
    }

    @Synchronized
    fun clear() {
        sessionFile.delete()
        File(directory, "$SESSION_FILE_NAME.tmp").delete()
    }

    private fun getOrCreateKey(createIfMissing: Boolean = true): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (!createIfMissing) return null

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val parameters = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(parameters)
        return generator.generateKey()
    }

    private fun discardInvalidSession() {
        clear()
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "libronfc_remembered_session_v1"
        const val SESSION_FILE_NAME = "remembered_session.bin"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val NONCE_LENGTH = 12
        const val GCM_TAG_LENGTH_BITS = 128
        const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8
    }
}
