package tech.gomeslab.lembrou.feature.capture.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A chave do Gemini, cifrada por outra que o Android guarda e nunca entrega ao app. Fica em `noBackupFilesDir`:
 * fora do backup, da troca de celular e dos ajustes, que são legíveis antes do desbloqueio.
 */
@Singleton
class KeyVault @Inject constructor(@ApplicationContext context: Context) {
    private val file = File(context.noBackupFilesDir, "gemini")
    private val changes = MutableStateFlow(0)

    /** Só diz se existe uma chave utilizável; o valor não circula pela tela. */
    val present: Flow<Boolean> = changes.map { load() != null }.flowOn(Dispatchers.IO)

    suspend fun read(): String? = withContext(Dispatchers.IO) { load() }

    suspend fun save(key: String) = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, secret()) }
        file.writeBytes(cipher.iv + cipher.doFinal(key.toByteArray()))
        changes.value++
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        file.delete()
        changes.value++
    }

    /** Se o Android perdeu a chave que decifra, o arquivo não serve mais: é como não ter chave. */
    private fun load(): String? = runCatching {
        val bytes = file.readBytes()
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_SIZE)) }
        cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE).decodeToString()
    }.getOrNull()

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "gemini"
        const val CIPHER = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val IV_SIZE = 12
    }
}
