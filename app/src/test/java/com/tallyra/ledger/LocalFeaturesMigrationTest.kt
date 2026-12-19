package com.tallyra.ledger

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tallyra.ledger.data.local.CategoryExpenseForecastEntity
import com.tallyra.ledger.data.local.LocalFeaturesDatabase
import com.tallyra.ledger.data.local.SavingsGoalEntity
import com.tallyra.ledger.data.local.TransactionImageEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LocalFeaturesMigrationTest {

    private lateinit var context: Context
    private lateinit var dbFile: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("migration_test_local.db")
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()
    }

    @After
    fun tearDown() {
        if (dbFile.exists()) dbFile.delete()
    }

    @Test
    fun `MIGRATION_1_2 preserves v1 rows and passes Room v2 schema validation`() = runTest {
        // Seed exact v1 schema from app/schemas/.../1.json
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { v1 ->
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `recurring_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uid` TEXT NOT NULL, `title` TEXT NOT NULL, `ruleType` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL, `categoryUid` TEXT NOT NULL, `accountUid` TEXT NOT NULL, `currencyUid` TEXT NOT NULL, `noteTemplate` TEXT NOT NULL, `requireConfirmation` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `startDate` TEXT NOT NULL, `nextDueDate` TEXT NOT NULL, `lastPostedPeriod` TEXT, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)"
            )
            v1.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recurring_rule_uid` ON `recurring_rule` (`uid`)")
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rule_isEnabled_nextDueDate` ON `recurring_rule` (`isEnabled`, `nextDueDate`)")
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rule_ruleType` ON `recurring_rule` (`ruleType`)")

            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `recurring_execution_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ruleUid` TEXT NOT NULL, `periodKey` TEXT NOT NULL, `dueDate` TEXT NOT NULL, `txUid` TEXT, `amountMinor` INTEGER NOT NULL, `status` TEXT NOT NULL, `message` TEXT, `executedAtMs` INTEGER NOT NULL)"
            )
            v1.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recurring_execution_log_ruleUid_periodKey` ON `recurring_execution_log` (`ruleUid`, `periodKey`)")
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_execution_log_executedAtMs` ON `recurring_execution_log` (`executedAtMs`)")

            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `llm_export_preset` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `mode` TEXT NOT NULL, `timelinePreset` TEXT NOT NULL, `redactNotes` INTEGER NOT NULL, `hideAccountNames` INTEGER NOT NULL, `customQuestion` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL)"
            )
            v1.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_llm_export_preset_name` ON `llm_export_preset` (`name`)")

            v1.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            v1.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'e059d1ae36f7f4464bb43a14e3889890')")

            v1.execSQL(
                "INSERT INTO recurring_rule (uid, title, ruleType, amountMinor, dayOfMonth, categoryUid, accountUid, currencyUid, noteTemplate, requireConfirmation, isEnabled, startDate, nextDueDate, lastPostedPeriod, createdAtMs, updatedAtMs) " +
                    "VALUES ('rule-1', 'Index SIP', 'SIP', 500000, 5, '17', '1', 'INR_INR', 'Auto', 0, 1, '2026-01-01', '2026-12-05', '2026-11', 1000, 2000)"
            )
            v1.execSQL(
                "INSERT INTO recurring_execution_log (ruleUid, periodKey, dueDate, txUid, amountMinor, status, message, executedAtMs) " +
                    "VALUES ('rule-1', '2026-11', '2026-11-05', 'tx-1', 500000, 'POSTED', 'ok', 3000)"
            )
            v1.execSQL(
                "INSERT INTO llm_export_preset (name, mode, timelinePreset, redactNotes, hideAccountNames, customQuestion, updatedAtMs) " +
                    "VALUES ('Monthly Review', 'SUMMARY', 'LAST_3_MONTHS', 1, 0, 'How am I doing?', 4000)"
            )
            v1.version = 1
        }

        // Open with Room v3 using MIGRATION_1_2 + MIGRATION_2_3 — validates exact schema on open
        val migratedDb = Room.databaseBuilder(context, LocalFeaturesDatabase::class.java, dbFile.absolutePath)
            .addMigrations(LocalFeaturesDatabase.MIGRATION_1_2, LocalFeaturesDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            // Existing v1 rows preserved intact
            val rules = migratedDb.recurringRuleDao().getAll()
            assertEquals(1, rules.size)
            assertEquals("Index SIP", rules.first().title)

            val logs = migratedDb.recurringExecutionLogDao().findByRuleAndPeriod("rule-1", "2026-11")
            assertNotNull(logs)
            assertEquals("POSTED", logs!!.status)

            val presets = migratedDb.llmExportPresetDao().observeAll().first()
            assertEquals(1, presets.size)
            assertEquals("Monthly Review", presets.first().name)

            // New tables exist and start empty
            assertTrue(migratedDb.categoryExpenseForecastDao().getForPeriod("MONTHLY", "2026-12").isEmpty())
            assertTrue(migratedDb.transactionImageDao().getAttachedTxUids().isEmpty())

            // Verify unique index on (periodType, periodKey, categoryUid) replaces cleanly
            val fDao = migratedDb.categoryExpenseForecastDao()
            fDao.upsertAll(
                listOf(
                    CategoryExpenseForecastEntity(
                        periodType = "MONTHLY",
                        periodKey = "2026-12",
                        categoryUid = "cat-food",
                        predictedMinor = 10000L,
                        actualSoFarMinor = 4000L,
                        confidencePct = 72,
                        sampleCount = 5,
                        computedAtMs = 100L
                    )
                )
            )
            fDao.upsertAll(
                listOf(
                    CategoryExpenseForecastEntity(
                        periodType = "MONTHLY",
                        periodKey = "2026-12",
                        categoryUid = "cat-food",
                        predictedMinor = 12000L,
                        actualSoFarMinor = 5000L,
                        confidencePct = 75,
                        sampleCount = 6,
                        computedAtMs = 200L
                    )
                )
            )
            val stored = fDao.getForPeriod("MONTHLY", "2026-12")
            assertEquals(1, stored.size)
            assertEquals(12000L, stored.first().predictedMinor)

            // Verify transaction_image stores BLOB and getAttachedTxUids works
            val bytes = byteArrayOf(1, 2, 3, 4)
            migratedDb.transactionImageDao().upsert(
                TransactionImageEntity(
                    txUid = "tx-1",
                    imageBytes = bytes,
                    width = 100,
                    height = 80,
                    byteSize = bytes.size,
                    createdAtMs = 500L
                )
            )
            assertEquals(listOf("tx-1"), migratedDb.transactionImageDao().getAttachedTxUids())
            assertArrayEquals(bytes, migratedDb.transactionImageDao().getByTxUid("tx-1")!!.imageBytes)
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun `fresh v3 database initializes new tables empty and supports savings_goal`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, LocalFeaturesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            assertTrue(db.categoryExpenseForecastDao().getForPeriod("WEEKLY", "2026-W50").isEmpty())
            assertTrue(db.transactionImageDao().getAttachedTxUids().isEmpty())
            assertNull(db.transactionImageDao().getByTxUid("missing"))
            assertTrue(db.savingsGoalDao().getAll().isEmpty())

            db.savingsGoalDao().upsert(
                SavingsGoalEntity(
                    uid = "goal-1",
                    name = "Bike",
                    goalType = "BIKE",
                    emoji = "🏍️",
                    targetMinor = 15000000L,
                    initialSavedMinor = 2000000L,
                    contributionMinor = 1000000L,
                    frequency = "MONTHLY",
                    annualRatePct = 0.0,
                    isCompound = true,
                    linkedCategoryUid = "cat-bike",
                    linkedAccountUid = "acc-1",
                    startDate = "2026-01-01",
                    createdAtMs = 1000L,
                    updatedAtMs = 2000L
                )
            )
            val saved = db.savingsGoalDao().getByUid("goal-1")
            assertNotNull(saved)
            assertEquals("Bike", saved!!.name)
        } finally {
            db.close()
        }
    }

    @Test
    fun `MIGRATION_2_3 preserves v2 rows and adds savings_goal table`() = runTest {
        val v2File = context.getDatabasePath("migration_v2_v3_test.db")
        if (v2File.exists()) v2File.delete()
        SQLiteDatabase.openOrCreateDatabase(v2File, null).use { v2 ->
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `recurring_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uid` TEXT NOT NULL, `title` TEXT NOT NULL, `ruleType` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL, `categoryUid` TEXT NOT NULL, `accountUid` TEXT NOT NULL, `currencyUid` TEXT NOT NULL, `noteTemplate` TEXT NOT NULL, `requireConfirmation` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `startDate` TEXT NOT NULL, `nextDueDate` TEXT NOT NULL, `lastPostedPeriod` TEXT, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)"
            )
            v2.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recurring_rule_uid` ON `recurring_rule` (`uid`)")
            v2.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rule_isEnabled_nextDueDate` ON `recurring_rule` (`isEnabled`, `nextDueDate`)")
            v2.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rule_ruleType` ON `recurring_rule` (`ruleType`)")
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `recurring_execution_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ruleUid` TEXT NOT NULL, `periodKey` TEXT NOT NULL, `dueDate` TEXT NOT NULL, `txUid` TEXT, `amountMinor` INTEGER NOT NULL, `status` TEXT NOT NULL, `message` TEXT, `executedAtMs` INTEGER NOT NULL)"
            )
            v2.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recurring_execution_log_ruleUid_periodKey` ON `recurring_execution_log` (`ruleUid`, `periodKey`)")
            v2.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_execution_log_executedAtMs` ON `recurring_execution_log` (`executedAtMs`)")
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `llm_export_preset` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `mode` TEXT NOT NULL, `timelinePreset` TEXT NOT NULL, `redactNotes` INTEGER NOT NULL, `hideAccountNames` INTEGER NOT NULL, `customQuestion` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL)"
            )
            v2.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_llm_export_preset_name` ON `llm_export_preset` (`name`)")
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `category_expense_forecast` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `periodType` TEXT NOT NULL, `periodKey` TEXT NOT NULL, `categoryUid` TEXT NOT NULL, `predictedMinor` INTEGER NOT NULL, `actualSoFarMinor` INTEGER NOT NULL, `confidencePct` INTEGER NOT NULL, `sampleCount` INTEGER NOT NULL, `computedAtMs` INTEGER NOT NULL)"
            )
            v2.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_category_expense_forecast_periodType_periodKey_categoryUid` ON `category_expense_forecast` (`periodType`, `periodKey`, `categoryUid`)")
            v2.execSQL("CREATE INDEX IF NOT EXISTS `index_category_expense_forecast_periodType_periodKey` ON `category_expense_forecast` (`periodType`, `periodKey`)")
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `transaction_image` (`txUid` TEXT NOT NULL, `imageBytes` BLOB NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `byteSize` INTEGER NOT NULL, `mimeType` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`txUid`))"
            )
            v2.execSQL(
                "INSERT INTO recurring_rule (uid, title, ruleType, amountMinor, dayOfMonth, categoryUid, accountUid, currencyUid, noteTemplate, requireConfirmation, isEnabled, startDate, nextDueDate, lastPostedPeriod, createdAtMs, updatedAtMs) " +
                    "VALUES ('rule-v2', 'Rent', 'BILL', 1500000, 1, '10', '1', 'INR_INR', '', 0, 1, '2026-01-01', '2026-12-01', '2026-11', 1000, 2000)"
            )
            v2.version = 2
        }

        val db = Room.databaseBuilder(context, LocalFeaturesDatabase::class.java, v2File.absolutePath)
            .addMigrations(LocalFeaturesDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(1, db.recurringRuleDao().getAll().size)
            assertEquals("Rent", db.recurringRuleDao().getAll().first().title)
            assertTrue(db.savingsGoalDao().getAll().isEmpty())
        } finally {
            db.close()
            v2File.delete()
        }
    }
}
