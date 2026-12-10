package com.taigashinohara.kikkake

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// 保存したキーの様子。画面には末尾4桁だけ見せ、キー全体は出さない
sealed interface ApiKeyStatus {
    data object None : ApiKeyStatus
    data class Saved(val suffix: String) : ApiKeyStatus
    // 暗号の鍵が失われた等で、保存したキーを読めなくなった。再入力が必要
    data object Unreadable : ApiKeyStatus
}

// キー設定ダイアログの保存ボタンが何をするか。空欄の保存では消さない（削除は専用ボタンから）
object ApiKeyEdit {
    sealed interface Result {
        data object Keep : Result
        data class Replace(val key: String) : Result
    }

    fun onSave(input: String): Result = input.trim().let { if (it.isEmpty()) Result.Keep else Result.Replace(it) }

    fun suffix(key: String): String = key.trim().takeLast(4)
}

internal class ApiKeyStore(context: Context, private val legacy: SharedPreferences) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "gemini-key"))

    // 読めない時は空を返す（AIに聞くは端末AIだけで動く）。読めない理由は status() で分かる
    fun read(): String = synchronized(lock) { readOrThrow().getOrDefault("") }

    fun status(): ApiKeyStatus = synchronized(lock) {
        readOrThrow().fold(
            onSuccess = { if (it.isBlank()) ApiKeyStatus.None else ApiKeyStatus.Saved(ApiKeyEdit.suffix(it)) },
            onFailure = { ApiKeyStatus.Unreadable }
        )
    }

    private fun readOrThrow(): Result<String> = synchronized(lock) {
        runCatching {
            if (file.baseFile.exists()) {
                val bytes = file.readFully()
                require(bytes.size > IV_SIZE)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOf(IV_SIZE)))
                return@runCatching cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE).decodeToString()
            }
            val previous = legacy.getString(LEGACY_ENTRY, "").orEmpty()
            if (previous.isNotBlank()) write(previous)
            previous
        }
    }

    fun write(value: String) = synchronized(lock) {
        if (value.isBlank()) {
            check(legacy.edit().remove(LEGACY_ENTRY).commit())
            file.delete()
            check(!file.baseFile.exists())
        } else {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            check(cipher.iv.size == IV_SIZE)
            val bytes = cipher.iv + cipher.doFinal(value.encodeToByteArray())
            val stream = file.startWrite()
            try {
                stream.write(bytes)
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
            check(legacy.edit().remove(LEGACY_ENTRY).commit())
        }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }

    private companion object {
        const val LEGACY_ENTRY = "aiApiKey"
        const val ALIAS = "kikkake-gemini-key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        val lock = Any()
    }
}
