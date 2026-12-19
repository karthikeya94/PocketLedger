package com.tallyra.ledger.data.local

import android.content.Context
import androidx.room.*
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

/**
 * Isolated sidecar Room DB storing Tallyra-only features (SIP/Bill rules,
 * execution logs, LLM export presets). Never merged into money_android.sqlite.
 */
@Database(
    entities = [
        RecurringRuleEntity::class,
        RecurringExecutionLogEntity::class,
        LlmExportPresetEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class LocalFeaturesDatabase : RoomDatabase() {
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun recurringExecutionLogDao(): RecurringExecutionLogDao
    abstract fun llmExportPresetDao(): LlmExportPresetDao

    companion object {
        const val DB_NAME = "pocket_ledger_local.db"

        fun create(context: Context): LocalFeaturesDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                LocalFeaturesDatabase::class.java,
                DB_NAME
            ).build()
    }
}
