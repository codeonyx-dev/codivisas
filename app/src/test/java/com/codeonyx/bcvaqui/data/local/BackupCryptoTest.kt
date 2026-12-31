package com.codeonyx.bcvaqui.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {
    private val sample = """{"version":2,"createdAt":1,"debts":[],"goals":[],"paymentContacts":[]}"""

    @Test fun roundTrip() {
        val enc = BackupCrypto.encrypt(sample, "test-pass".toCharArray())
        assertTrue(BackupCrypto.isEncrypted(enc))
        val dec = BackupCrypto.decrypt(enc, "test-pass".toCharArray())
        assertEquals(sample, dec)
    }

    @Test(expected = BackupCryptoException::class)
    fun wrongPassword() {
        val enc = BackupCrypto.encrypt(sample, "good".toCharArray())
        BackupCrypto.decrypt(enc, "bad".toCharArray())
    }

    @Test
    fun plainJsonIsNotEncrypted() {
        assertFalse(BackupCrypto.isEncrypted(sample))
    }

    @Test(expected = BackupCryptoException::class)
    fun corruptEnvelope() {
        val enc = BackupCrypto.encrypt(sample, "secret".toCharArray())
        val tampered = enc.replaceAfter("ciphertext\":\"", "AAAA\"}")
        BackupCrypto.decrypt(tampered, "secret".toCharArray())
    }
}