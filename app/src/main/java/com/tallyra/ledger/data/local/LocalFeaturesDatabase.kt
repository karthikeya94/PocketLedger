package com.tallyra.ledger.data.local

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "recurring_rule",
    indices = [
        Index(value = ["uid"], unique = true),
        Index(value = ["isEnabled", "nextDueDate"]),
        Index(value = ["ruleType"])
    ]
)
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uid: String,
    val title: String,
    val ruleType: String, // "SIP" | "BILL"
    val amountMinor: Long,
    val dayOfMonth: Int,
    val categoryUid: String,
    val accountUid: String,
    val currencyUid: String = "INR_INR",
    val noteTemplate: String = "",
    val requireConfirmation: Boolean = false,
    val isEnabled: Boolean = true,
    val startDate: String,
    val nextDueDate: String,
    val lastPostedPeriod: String? = null,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(
    tableName = "recurring_execution_log",
    indices = [
        Index(value = ["ruleUid", "periodKey"], unique = true),
        Index(value = ["executedAtMs"])
    ]
)
data class RecurringExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ruleUid: String,
    val periodKey: String,
    val dueDate: String,
    val txUid: String?,
    val amountMinor: Long,
    val status: String, // POSTED | SKIPPED | FAILED_MISSING_REF | UNDONE
    val message: String?,
    val executedAtMs: Long
)

@Entity(
    tableName = "llm_export_preset",
    indices = [Index(value = ["name"], unique = true)]
)
data class LlmExportPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mode: String,
    val timelinePreset: String,
    val redactNotes: Boolean,
    val hideAccountNames: Boolean,
    val customQuestion: String,
    val updatedAtMs: Long
)

@Entity(
    tableName = "category_expense_forecast",
    indices = [
        Index(value = ["periodType", "periodKey", "categoryUid"], unique = true),
        Index(value = ["periodType", "periodKey"])
    ]
)
data class CategoryExpenseForecastEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val periodType: String, // "WEEKLY" | "MONTHLY" | "ANNUALLY"
    val periodKey: String,  // e.g. "2026-W50" | "2026-12" | "2026"
    val categoryUid: String,
    val predictedMinor: Long,
    val actualSoFarMinor: Long,
    val confidencePct: Int,
    val sampleCount: Int,
    val computedAtMs: Long
)

@Entity(tableName = "transaction_image")
data class TransactionImageEntity(
    @PrimaryKey val txUid: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val imageBytes: ByteArray,
    val width: Int,
    val height: Int,
    val byteSize: Int,
    val mimeType: String = MIME_WEBP,
    val createdAtMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TransactionImageEntity) return false
        return txUid == other.txUid &&
            imageBytes.contentEquals(other.imageBytes) &&
            width == other.width &&
            height == other.height &&
            byteSize == other.byteSize &&
            mimeType == other.mimeType &&
            createdAtMs == other.createdAtMs
    }

    override fun hashCode(): Int {
        var result = txUid.hashCode()
        result = 31 * result + imageBytes.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + byteSize
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + createdAtMs.hashCode()
        return result
    }

    companion object {
        const val MIME_WEBP = "image/webp"
        const val MAX_BYTE_SIZE = 400_000
    }
}

@Entity(
    tableName = "savings_goal",
    indices = [
        Index(value = ["uid"], unique = true),
        Index(value = ["goalType"])
    ]
)
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uid: String,
    val name: String,
    val goalType: String, // HOME | BIKE | EMERGENCY | FD | SIP | CUSTOM
    val emoji: String,
    val targetMinor: Long,
    val initialSavedMinor: Long,
    val contributionMinor: Long,
    val frequency: String, // DAILY | WEEKLY | MONTHLY | QUARTERLY | YEARLY
    val annualRatePct: Double,
    val isCompound: Boolean,
    val linkedCategoryUid: String?,
    val linkedAccountUid: String?,
    val startDate: String, // YYYY-MM-DD
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goal ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goal ORDER BY updatedAtMs DESC")
    suspend fun getAll(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goal WHERE uid = :uid LIMIT 1")
    suspend fun getByUid(uid: String): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavingsGoalEntity): Long

    @Query("DELETE FROM savings_goal WHERE uid = :uid")
    suspend fun deleteByUid(uid: String)
}

@Dao
interface RecurringRuleDao {
    @Query("SELECT * FROM recurring_rule ORDER BY ruleType ASC, dayOfMonth ASC, title ASC")
    fun observeAll(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rule ORDER BY ruleType ASC, dayOfMonth ASC, title ASC")
    suspend fun getAll(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rule WHERE isEnabled = 1 AND nextDueDate <= :todayIso ORDER BY nextDueDate ASC")
    suspend fun getDueRules(todayIso: String): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rule WHERE uid = :uid LIMIT 1")
    suspend fun getByUid(uid: String): RecurringRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecurringRuleEntity): Long

    @Query("DELETE FROM recurring_rule WHERE uid = :uid")
    suspend fun deleteByUid(uid: String)

    @Query("UPDATE recurring_rule SET isEnabled = :enabled, updatedAtMs = :nowMs WHERE uid = :uid")
    suspend fun setEnabled(uid: String, enabled: Boolean, nowMs: Long)

    @Query("UPDATE recurring_rule SET nextDueDate = :nextDueDate, lastPostedPeriod = :periodKey, updatedAtMs = :nowMs WHERE uid = :uid")
    suspend fun advanceSchedule(uid: String, nextDueDate: String, periodKey: String, nowMs: Long)
}

@Dao
interface RecurringExecutionLogDao {
    @Query("SELECT * FROM recurring_execution_log ORDER BY executedAtMs DESC LIMIT 100")
    fun observeRecent(): Flow<List<RecurringExecutionLogEntity>>

    @Query("SELECT * FROM recurring_execution_log WHERE ruleUid = :ruleUid AND periodKey = :periodKey LIMIT 1")
    suspend fun findByRuleAndPeriod(ruleUid: String, periodKey: String): RecurringExecutionLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RecurringExecutionLogEntity): Long

    @Query("UPDATE recurring_execution_log SET status = :status, message = :message WHERE txUid = :txUid")
    suspend fun updateStatusByTxUid(txUid: String, status: String, message: String?)
}

@Dao
interface LlmExportPresetDao {
    @Query("SELECT * FROM llm_export_preset ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<LlmExportPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LlmExportPresetEntity): Long

    @Query("DELETE FROM llm_export_preset WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CategoryExpenseForecastDao {
    @Query("SELECT * FROM category_expense_forecast WHERE periodType = :periodType AND periodKey = :periodKey")
    suspend fun getForPeriod(periodType: String, periodKey: String): List<CategoryExpenseForecastEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<CategoryExpenseForecastEntity>)

    @Query("DELETE FROM category_expense_forecast WHERE periodType = :periodType AND periodKey = :periodKey")
    suspend fun deleteForPeriod(periodType: String, periodKey: String)

    @Query("DELETE FROM category_expense_forecast")
    suspend fun clearAll()
}

@Dao
interface TransactionImageDao {
    // Lightweight metadata query: never loads imageBytes BLOB in list views
    @Query("SELECT txUid FROM transaction_image")
    fun observeAttachedTxUids(): Flow<List<String>>

    @Query("SELECT txUid FROM transaction_image")
    suspend fun getAttachedTxUids(): List<String>

    @Query("SELECT * FROM transaction_image WHERE txUid = :txUid LIMIT 1")
    suspend fun getByTxUid(txUid: String): TransactionImageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransactionImageEntity)

    @Query("DELETE FROM transaction_image WHERE txUid = :txUid")
    suspend fun deleteByTxUid(txUid: String)
}

/**
 * Isolated sidecar Room DB storing Tallyra/Coinleaf-only features (SIP/Bill rules,
 * execution logs, LLM export presets, category expense forecasts, and compressed
 * transaction image BLOBs). Never merged into money_android.sqlite.
 */
@Database(
    entities = [
        RecurringRuleEntity::class,
        RecurringExecutionLogEntity::class,
        LlmExportPresetEntity::class,
        CategoryExpenseForecastEntity::class,
        TransactionImageEntity::class,
        SavingsGoalEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class LocalFeaturesDatabase : RoomDatabase() {
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun recurringExecutionLogDao(): RecurringExecutionLogDao
    abstract fun llmExportPresetDao(): LlmExportPresetDao
    abstract fun categoryExpenseForecastDao(): CategoryExpenseForecastDao
    abstract fun transactionImageDao(): TransactionImageDao
    abstract fun savingsGoalDao(): SavingsGoalDao

    companion object {
        const val DB_NAME = "pocket_ledger_local.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `category_expense_forecast` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `periodType` TEXT NOT NULL,
                        `periodKey` TEXT NOT NULL,
                        `categoryUid` TEXT NOT NULL,
                        `predictedMinor` INTEGER NOT NULL,
                        `actualSoFarMinor` INTEGER NOT NULL,
                        `confidencePct` INTEGER NOT NULL,
                        `sampleCount` INTEGER NOT NULL,
                        `computedAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_category_expense_forecast_periodType_periodKey_categoryUid` ON `category_expense_forecast` (`periodType`, `periodKey`, `categoryUid`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_category_expense_forecast_periodType_periodKey` ON `category_expense_forecast` (`periodType`, `periodKey`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transaction_image` (
                        `txUid` TEXT NOT NULL,
                        `imageBytes` BLOB NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `byteSize` INTEGER NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`txUid`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_goal` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `uid` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `goalType` TEXT NOT NULL,
                        `emoji` TEXT NOT NULL,
                        `targetMinor` INTEGER NOT NULL,
                        `initialSavedMinor` INTEGER NOT NULL,
                        `contributionMinor` INTEGER NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `annualRatePct` REAL NOT NULL,
                        `isCompound` INTEGER NOT NULL,
                        `linkedCategoryUid` TEXT,
                        `linkedAccountUid` TEXT,
                        `startDate` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_savings_goal_uid` ON `savings_goal` (`uid`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_savings_goal_goalType` ON `savings_goal` (`goalType`)"
                )
            }
        }

        fun create(context: Context): LocalFeaturesDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                LocalFeaturesDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
