package com.codeonyx.codivisas.data.local

class FinanceDataCorruptException(message: String = "Los datos de finanzas están dañados y no se pueden modificar") :
    Exception(message)

class BackupImportException(message: String, cause: Throwable? = null) : Exception(message, cause)