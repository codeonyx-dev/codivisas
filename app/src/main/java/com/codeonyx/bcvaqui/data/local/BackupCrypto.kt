package com.codeonyx.bcvaqui.data.local

import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedBackupEnvelope(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val kdf: String = "PBKDF2-HMAC-SHA256",
    val iterations: Int = ITERATIONS,
    val salt: String,
    val iv: String,
    val ciphertext: String,
) {
    companion object {
        const val FORMAT = "codivisas-backup-encrypted"
        const val VERSION = 1
        const val ITERATIONS = 210_000
    }
}

class BackupCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Cifrado opcional de respaldos con AES-256-GCM. */
object BackupCrypto {
    private val json = Json { ignoreUnknownKeys = true }
    private const val GCM_TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12

    fun isEncrypted(raw: String): Boolean {
        val t = raw.trimStart()
        if (!t.startsWith("{")) return false
        return runCatching {
            json.decodeFromString(EncryptedBackupEnvelope.serializer(), t).format == EncryptedBackupEnvelope.FORMAT
        }.getOrDefault(false)
    }

    fun encrypt(plainUtf8: String, password: CharArray): String {
        val salt = randomBytes(SALT_BYTES)
        val iv = randomBytes(IV_BYTES)
        val key = deriveKey(password, salt, EncryptedBackupEnvelope.ITERATIONS)
        val cipherBytes = encryptAesGcm(plainUtf8.toByteArray(Charsets.UTF_8), key, iv)
        password.fill('\u0000')
        val envelope = EncryptedBackupEnvelope(
            salt = Base64.getEncoder().encodeToString(salt),
            iv = Base64.getEncoder().encodeToString(iv),
            ciphertext = Base64.getEncoder().encodeToString(cipherBytes),
        )
        return json.encodeToString(EncryptedBackupEnvelope.serializer(), envelope)
    }

    fun decrypt(envelopeJson: String, password: CharArray): String {
        val env = runCatching { json.decodeFromString(EncryptedBackupEnvelope.serializer(), envelopeJson.trim()) }
            .getOrElse { throw BackupCryptoException("Formato cifrado no válido", it) }
        if (env.format != EncryptedBackupEnvelope.FORMAT) {
            throw BackupCryptoException("Formato de respaldo desconocido")
        }
        val salt = Base64.getDecoder().decode(env.salt)
        val iv = Base64.getDecoder().decode(env.iv)
        val cipherBytes = Base64.getDecoder().decode(env.ciphertext)
        val key = deriveKey(password, salt, env.iterations)
        return try {
            String(decryptAesGcm(cipherBytes, key, iv), Charsets.UTF_8)
        } catch (e: Exception) {
            throw BackupCryptoException("Contraseña incorrecta o archivo dañado", e)
        } finally {
            password.fill('\u0000')
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun encryptAesGcm(plain: ByteArray, keyBytes: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(plain)
    }

    private fun decryptAesGcm(cipherBytes: ByteArray, keyBytes: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    private fun randomBytes(n: Int): ByteArray = ByteArray(n).also { SecureRandom().nextBytes(it) }
}