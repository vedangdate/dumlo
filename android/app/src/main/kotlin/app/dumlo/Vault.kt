package app.dumlo

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Gives the secret that locks the API key. The real one comes from Android's keystore and never leaves it. */
fun interface Lock { fun key(): SecretKey }

object PhoneLock : Lock {
    private const val NAME = "dumlo-claude-key"
    override fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(NAME, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
}

/**
 * Keeps one person's own Claude API key, encrypted, on their phone. The key is never logged, never shown again in
 * full, left out of backups (see the manifest), and sent only to api.anthropic.com.
 */
class Vault(ctx: Context, private val lock: Lock = PhoneLock) {
    private val p = ctx.getSharedPreferences("vault", Context.MODE_PRIVATE)
    val has: Boolean get() = p.contains("key")
    /** What the settings page shows, such as "sk-ant-…wxyz". */
    val masked: String get() = p.getString("mask", "").orEmpty()

    fun save(key: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, lock.key()) }
        val out = c.iv + c.doFinal(key.toByteArray())
        p.edit().putString("key", Base64.encodeToString(out, Base64.NO_WRAP)).putString("mask", "sk-ant-…" + key.takeLast(4)).apply()
    }
    /** Null when there is no key, or the phone can no longer unlock it. */
    fun read(): String? = p.getString("key", null)?.let { s ->
        runCatching { val b = Base64.decode(s, Base64.NO_WRAP); val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, lock.key(), GCMParameterSpec(128, b, 0, 12)); String(c.doFinal(b, 12, b.size - 12)) }.getOrNull()
    }
    fun remove() = p.edit().clear().apply()

    companion object {
        /** The key without stray spaces, or null if it can't be a Claude API key. */
        fun clean(s: String): String? = s.filterNot { it.isWhitespace() }.takeIf { it.startsWith("sk-ant-") && it.length in 30..300 && it.all { c -> c in '!'..'~' } }
    }
}
