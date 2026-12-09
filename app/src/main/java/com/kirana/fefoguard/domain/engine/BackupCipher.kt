package com.kirana.fefoguard.domain.engine

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Protects a backup with a passphrase, using only what the JDK and Android already ship.
 *
 * The key is derived from the passphrase with PBKDF2-HMAC-SHA256 and a random salt, and the text is sealed with
 * AES-256-GCM and a random nonce. GCM also detects a changed or truncated file, and the header is covered by the
 * check, so a file cannot be quietly downgraded to fewer iterations. There is no recovery: a lost passphrase
 * means a lost backup, and the screen says so.
 *
 * The file is five text lines: a marker, the iteration count, then salt, nonce and sealed text in Base64.
 */
object BackupCipher {
    const val MARKER = "KIRANA-ENCRYPTED-BACKUP-1"
    const val MIN_PASSPHRASE_LENGTH = 8

    /** 600,000 is the current OWASP figure for PBKDF2-HMAC-SHA256; it is stored in the file so it can be raised later. */
    const val DEFAULT_ITERATIONS = 600_000
    private const val MAX_ITERATIONS = 5_000_000
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private val random = SecureRandom()

    /** True if [contents] is an encrypted backup, so the caller knows to ask for the passphrase. */
    fun isEncrypted(contents: String): Boolean = contents.startsWith(MARKER)

    fun encrypt(
        plain: String,
        passphrase: String,
        iterations: Int = DEFAULT_ITERATIONS,
    ): String {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) { "Passphrase must be at least 8 characters" }
        require(iterations in 1..MAX_ITERATIONS) { "Unsupported backup format" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val header = header(iterations, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(passphrase, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header.toByteArray(Charsets.UTF_8))
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val b64 = Base64.getEncoder()
        return listOf(MARKER, iterations.toString(), b64.encodeToString(salt), b64.encodeToString(nonce), b64.encodeToString(sealed)).joinToString("\n")
    }

    /** Throws "Wrong passphrase, or the backup file was changed" when the passphrase or the file is not right. */
    fun decrypt(
        contents: String,
        passphrase: String,
    ): String {
        require(isEncrypted(contents)) { "This is not an encrypted Kirana backup" }
        require(passphrase.isNotEmpty()) { "Enter the backup passphrase" }
        val lines = contents.trim().split("\n").map { it.trim() }
        require(lines.size == 5) { "This is not an encrypted Kirana backup" }
        val iterations = lines[1].toIntOrNull()
        require(iterations != null && iterations in 1..MAX_ITERATIONS) { "This is not an encrypted Kirana backup" }
        val b64 = Base64.getDecoder()
        val salt: ByteArray
        val nonce: ByteArray
        val sealed: ByteArray
        try {
            salt = b64.decode(lines[2])
            nonce = b64.decode(lines[3])
            sealed = b64.decode(lines[4])
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("This is not an encrypted Kirana backup", e)
        }
        require(nonce.size == NONCE_BYTES && salt.isNotEmpty()) { "This is not an encrypted Kirana backup" }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(passphrase, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(header(iterations, salt).toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(sealed), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw IllegalArgumentException("Wrong passphrase, or the backup file was changed", e)
        }
    }

    private fun header(
        iterations: Int,
        salt: ByteArray,
    ) = "$MARKER|$iterations|" + Base64.getEncoder().encodeToString(salt)

    private fun key(
        passphrase: String,
        salt: ByteArray,
        iterations: Int,
    ): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
