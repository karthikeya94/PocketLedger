package com.tallyra.ledger.data.legacy

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong

/**
 * Versioned invalidation event emitted on SQLite writes so consecutive writes
 * to the same table always carry distinct equality values for Compose state.
 */
data class DbChangeEvent(
    val version: Long,
    val tables: Set<String>
) {
    companion object {
        val INITIAL = DbChangeEvent(version = -1L, tables = emptySet())
    }
}

/**
 * Pure SQLite wrapper around money_android.sqlite.
 * Intentionally avoids Room so `room_master_table` is NEVER injected into
 * exported backups, preserving exact reference schema compatibility:
 * PRAGMA user_version = 19, 18 app tables, 32 indexes.
 */
class LegacyLedgerDb(
    private val context: Context,
    private val dbFileName: String = DB_FILE_NAME,
    private val assetFileName: String = ASSET_FILE_NAME
) {
    private val lock = Any()
    @Volatile
    private var database: SQLiteDatabase? = null

    private val changeCounter = AtomicLong(0L)
    private val _invalidations = MutableSharedFlow<DbChangeEvent>(extraBufferCapacity = 32)
    val invalidations: SharedFlow<DbChangeEvent> = _invalidations.asSharedFlow()

    val dbFile: File
        get() = context.getDatabasePath(dbFileName)

    fun ensureInitialized(): File {
        synchronized(lock) {
            val target = dbFile
            if (!target.exists() || target.length() == 0L) {
                target.parentFile?.mkdirs()
                context.assets.open(assetFileName).use { input ->
                    FileOutputStream(target).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            return target
        }
    }

    fun getDatabase(): SQLiteDatabase {
        database?.let { if (it.isOpen) return it }
        synchronized(lock) {
            database?.let { if (it.isOpen) return it }
            val file = ensureInitialized()
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
            // Keep journal mode DELETE so exported file is self-contained
            db.rawQuery("PRAGMA journal_mode=DELETE", null).use { }
            database = db
            return db
        }
    }

    fun notifyChanged(vararg tables: String) {
        if (tables.isNotEmpty()) {
            _invalidations.tryEmit(DbChangeEvent(changeCounter.incrementAndGet(), tables.toSet()))
        }
    }

    fun notifyAllChanged() {
        _invalidations.tryEmit(DbChangeEvent(changeCounter.incrementAndGet(), ALL_TABLES))
    }

    fun checkpointAndFlush() {
        synchronized(lock) {
            val db = database
            if (db != null && db.isOpen) {
                runCatching { db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { } }
            }
        }
    }

    fun close() {
        synchronized(lock) {
            database?.let {
                if (it.isOpen) it.close()
            }
            database = null
        }
    }

    fun replaceDatabaseFileAtomically(stagingFile: File, saveRollbackSnapshot: Boolean = true) {
        synchronized(lock) {
            val target = dbFile
            close()
            if (saveRollbackSnapshot && target.exists()) {
                val rollback = File(context.filesDir, ROLLBACK_FILE_NAME)
                target.copyTo(rollback, overwrite = true)
            }
            File("${target.absolutePath}-wal").delete()
            File("${target.absolutePath}-shm").delete()
            File("${target.absolutePath}-journal").delete()
            target.parentFile?.mkdirs()
            stagingFile.copyTo(target, overwrite = true)
            getDatabase()
            notifyAllChanged()
        }
    }

    fun resetFromEmptyAsset() {
        synchronized(lock) {
            close()
            val target = dbFile
            File("${target.absolutePath}-wal").delete()
            File("${target.absolutePath}-shm").delete()
            File("${target.absolutePath}-journal").delete()
            target.parentFile?.mkdirs()
            context.assets.open(assetFileName).use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            }
            getDatabase()
            notifyAllChanged()
        }
    }

    companion object {
        const val DB_FILE_NAME = "money_android.sqlite"
        const val ASSET_FILE_NAME = "money_android_empty.sqlite"
        const val ROLLBACK_FILE_NAME = "pre_restore_backup.sqlite"
        const val EXPECTED_USER_VERSION = 19

        val REQUIRED_TABLES = setOf(
            "ASSETGROUP", "ASSETS", "BUDGET", "BUDGET_AMOUNT", "CODE_DATA",
            "CODE_LINK", "CURRENCY", "FAVTRANSACTION", "INOUTCOME", "MEMO",
            "MESSAGEMACRO2", "PHOTO", "REPEATTRANSACTION", "SMS_RAW_READ",
            "TAG", "TX_TAG", "ZCATEGORY", "ZETC"
        )

        val ALL_TABLES = REQUIRED_TABLES

        fun validateSqliteFile(file: File): ValidationResult {
            if (!file.exists() || file.length() < 100) {
                return ValidationResult.Invalid("File is empty or unreadable.")
            }
            val header = ByteArray(16)
            file.inputStream().use { it.read(header) }
            val magic = String(header, Charsets.US_ASCII)
            if (!magic.startsWith("SQLite format 3")) {
                return ValidationResult.Invalid("Selected file is not a valid SQLite database.")
            }
            return try {
                SQLiteDatabase.openDatabase(
                    file.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                ).use { db ->
                    val integrity = db.rawQuery("PRAGMA integrity_check", null).use { c ->
                        if (c.moveToFirst()) c.getString(0) else "error"
                    }
                    if (!integrity.equals("ok", ignoreCase = true)) {
                        return ValidationResult.Invalid("Database integrity check failed: $integrity")
                    }
                    val tables = mutableSetOf<String>()
                    db.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table'",
                        null
                    ).use { c ->
                        while (c.moveToNext()) tables.add(c.getString(0))
                    }
                    val coreMissing = setOf("INOUTCOME", "ZCATEGORY", "ASSETS", "ASSETGROUP", "CURRENCY", "ZETC") - tables
                    if (coreMissing.isNotEmpty()) {
                        return ValidationResult.Invalid("Missing required tables: ${coreMissing.joinToString()}")
                    }
                    ValidationResult.Valid(tableCount = tables.size)
                }
            } catch (e: Exception) {
                ValidationResult.Invalid("Unable to open SQLite file: ${e.message ?: "unknown error"}")
            }
        }
    }

    sealed interface ValidationResult {
        data class Valid(val tableCount: Int) : ValidationResult
        data class Invalid(val reason: String) : ValidationResult
    }
}
