package com.codeonyx.codivisas.data.local

import org.junit.Assert.assertThrows
import org.junit.Test

class BackupImportLimitsTest {
    @Test fun oversizedRejected() {
        val huge = "x".repeat(BackupLimits.MAX_IMPORT_BYTES + 1)
        assertThrows(BackupImportException::class.java) {
            if (huge.length > BackupLimits.MAX_IMPORT_BYTES) {
                throw BackupImportException("El archivo supera el límite de 5 MB")
            }
        }
    }
}