package com.kirana.fefoguard.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCipherTest {
    private val plain = """{"format":"kirana-backup","version":7,"products":[]}"""
    private val fast = 1_000

    private fun failure(block: () -> Unit): String {
        try {
            block()
        } catch (e: IllegalArgumentException) {
            return e.message.orEmpty()
        }
        fail("Expected the call to be rejected")
        return ""
    }

    @Test
    fun roundTripsTheBackupExactly() {
        val sealed = BackupCipher.encrypt(plain, "correct horse", fast)
        assertEquals(plain, BackupCipher.decrypt(sealed, "correct horse"))
    }

    @Test
    fun roundTripsWithTheRealIterationCountAndANonAsciiPassphrase() {
        val sealed = BackupCipher.encrypt(plain, "दुकान-सुरक्षित-९")
        assertTrue(sealed.lines()[1] == BackupCipher.DEFAULT_ITERATIONS.toString())
        assertEquals(plain, BackupCipher.decrypt(sealed, "दुकान-सुरक्षित-९"))
    }

    @Test
    fun theFileDoesNotContainTheBackupText() {
        val sealed = BackupCipher.encrypt(plain, "correct horse", fast)
        assertFalse(sealed.contains("kirana-backup"))
        assertFalse(sealed.contains("products"))
        assertTrue(BackupCipher.isEncrypted(sealed))
        assertFalse(BackupCipher.isEncrypted(plain))
    }

    @Test
    fun sealingTheSameTextTwiceGivesDifferentFiles() {
        assertNotEquals(BackupCipher.encrypt(plain, "correct horse", fast), BackupCipher.encrypt(plain, "correct horse", fast))
    }

    @Test
    fun aWrongPassphraseIsRejectedWithTheStandardMessage() {
        val sealed = BackupCipher.encrypt(plain, "correct horse", fast)
        assertEquals("Wrong passphrase, or the backup file was changed", failure { BackupCipher.decrypt(sealed, "wrong horse!") })
    }

    @Test
    fun aChangedCiphertextIsRejected() {
        val lines = BackupCipher.encrypt(plain, "correct horse", fast).lines().toMutableList()
        val body = lines[4]
        lines[4] = (if (body[10] == 'A') 'B' else 'A').let { body.substring(0, 10) + it + body.substring(11) }
        assertEquals("Wrong passphrase, or the backup file was changed", failure { BackupCipher.decrypt(lines.joinToString("\n"), "correct horse") })
    }

    @Test
    fun aLoweredIterationCountIsRejectedBecauseTheHeaderIsCoveredByTheCheck() {
        val lines = BackupCipher.encrypt(plain, "correct horse", fast).lines().toMutableList()
        lines[1] = "10"
        assertEquals("Wrong passphrase, or the backup file was changed", failure { BackupCipher.decrypt(lines.joinToString("\n"), "correct horse") })
    }

    @Test
    fun aTruncatedFileIsRejected() {
        val sealed = BackupCipher.encrypt(plain, "correct horse", fast)
        val message = failure { BackupCipher.decrypt(sealed.lines().take(4).joinToString("\n"), "correct horse") }
        assertEquals("This is not an encrypted Kirana backup", message)
    }

    @Test
    fun aShortPassphraseIsRefusedWhenSealing() {
        assertEquals("Passphrase must be at least 8 characters", failure { BackupCipher.encrypt(plain, "short", fast) })
    }

    @Test
    fun plainTextIsNotTreatedAsEncrypted() {
        assertEquals("This is not an encrypted Kirana backup", failure { BackupCipher.decrypt(plain, "correct horse") })
    }

    @Test
    fun anAbsurdIterationCountInAFileIsRefusedBeforeAnyWork() {
        val lines = BackupCipher.encrypt(plain, "correct horse", fast).lines().toMutableList()
        lines[1] = "2000000000"
        assertEquals("This is not an encrypted Kirana backup", failure { BackupCipher.decrypt(lines.joinToString("\n"), "correct horse") })
    }
}
