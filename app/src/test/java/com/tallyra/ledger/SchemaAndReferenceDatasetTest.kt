package com.tallyra.ledger

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tallyra.ledger.data.legacy.*
import com.tallyra.ledger.data.local.CompressedTransactionImage
import com.tallyra.ledger.data.local.ImageTooLargeException
import com.tallyra.ledger.data.local.LocalFeaturesDatabase
import com.tallyra.ledger.data.local.TransactionImageEntity
import com.tallyra.ledger.data.prefs.UserPreferencesRepository
import com.tallyra.ledger.data.repository.LedgerRepository
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.usecase.EvaluateRecurringRulesUseCase
import com.tallyra.ledger.domain.util.ForecastPeriodType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class SchemaAndReferenceDatasetTest {

    private lateinit var context: Context
    private lateinit var legacyDb: LegacyLedgerDb
    private lateinit var localDb: LocalFeaturesDatabase
    private lateinit var repo: LedgerRepository
    private lateinit var recurringUseCase: EvaluateRecurringRulesUseCase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getDatabasePath(LegacyLedgerDb.DB_FILE_NAME).delete()
        legacyDb = LegacyLedgerDb(context)
        localDb = Room.inMemoryDatabaseBuilder(context, LocalFeaturesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val txDao = TransactionDao(legacyDb)
        val catDao = CategoryDao(legacyDb)
        val accDao = AccountDao(legacyDb)
        repo = LedgerRepository(
            legacyDb = legacyDb,
            transactionDao = txDao,
            categoryDao = catDao,
            accountDao = accDao,
            configDao = ConfigDao(legacyDb),
            memoDao = MemoDao(legacyDb),
            budgetDao = BudgetDao(legacyDb),
            tagDao = TagDao(legacyDb),
            favoriteDao = FavoriteDao(legacyDb),
            repeatDao = RepeatDao(legacyDb),
            photoDao = PhotoDao(legacyDb),
            forecastDao = localDb.categoryExpenseForecastDao(),
            transactionImageDao = localDb.transactionImageDao()
        )
        recurringUseCase = EvaluateRecurringRulesUseCase(
            ruleDao = localDb.recurringRuleDao(),
            logDao = localDb.recurringExecutionLogDao(),
            transactionDao = txDao,
            categoryDao = catDao,
            accountDao = accDao,
            prefsRepo = UserPreferencesRepository(context)
        )
    }

    @After
    fun tearDown() {
        legacyDb.close()
        localDb.close()
    }

    @Test
    fun `empty initialized db matches exact reference schema with zero room_master_table`() {
        val db = legacyDb.getDatabase()
        val userVersion = db.rawQuery("PRAGMA user_version", null).use { c ->
            c.moveToFirst(); c.getInt(0)
        }
        assertEquals(19, userVersion)

        val tables = mutableSetOf<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'", null).use { c ->
            while (c.moveToNext()) tables.add(c.getString(0))
        }
        assertEquals(LegacyLedgerDb.REQUIRED_TABLES, tables)
        assertFalse(tables.contains("room_master_table"))
        assertFalse(tables.contains("recurring_rule"))

        val indexCount = db.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name NOT LIKE 'sqlite_%'", null).use { c ->
            c.moveToFirst(); c.getInt(0)
        }
        assertEquals(32, indexCount)
    }

    @Test
    fun `reference dataset loads exact 2126 rows and matches verified Nov 2025 stats and balances`() = runTest {
        val refFile = File("../docs/ref/money_android.sqlite")
        if (!refFile.exists()) return@runTest
        legacyDb.replaceDatabaseFileAtomically(refFile, saveRollbackSnapshot = false)

        val all = repo.getAllTransactions()
        assertEquals(2126, all.size)

        // Zero-amount row AID=2092 loads cleanly
        val zeroRow = all.firstOrNull { it.aid == 2092L }
        assertNotNull(zeroRow)
        assertEquals(Money.ZERO, zeroRow!!.amount)

        // Nov 2025 exact check
        val nov2025 = repo.getTransactionsForMonth(YearMonth.of(2025, 11), 1)
        val novExp = nov2025.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits }
        assertEquals(743200L, novExp)

        val slices = repo.computeStats(nov2025, TxType.EXPENSE)
        assertEquals(5, slices.size)
        assertEquals(629700L, slices[0].amount.minorUnits) // Other
        assertEquals(39000L, slices[1].amount.minorUnits)  // Health
        assertEquals(35800L, slices[2].amount.minorUnits)  // Transport
        assertEquals(32700L, slices[3].amount.minorUnits)  // Apparel
        assertEquals(6000L, slices[4].amount.minorUnits)   // Beauty

        // Account balances across full SQLite
        val balances = repo.getAccountBalances().associateBy { it.account.uid }
        assertEquals(-5798600L, balances["11"]!!.balance.minorUnits)  // Cash
        assertEquals(-52850265L, balances["1"]!!.balance.minorUnits)  // Accounts

        // Verify ZCATEGORY.NAME remains untouched (plain text subcategories)
        val lunch = repo.getCategories().first { it.uid == "18" }
        assertEquals("Lunch", lunch.name)
    }

    @Test
    fun `recurring scheduler handles auto-post, confirmation checkbox, idempotency, catch-up and undo`() = runTest {
        val sipRule = RecurringRule(
            uid = "sip-1",
            title = "Nifty 50 SIP",
            ruleType = RecurringRuleType.SIP,
            amount = Money.fromDouble(5000.0),
            dayOfMonth = 5,
            categoryUid = "17", // Other
            accountUid = "1",   // Accounts
            requireConfirmation = false,
            startDate = LocalDate.of(2026, 12, 1),
            nextDueDate = LocalDate.of(2026, 12, 5)
        )
        val billConfirmRule = RecurringRule(
            uid = "bill-1",
            title = "Electricity",
            ruleType = RecurringRuleType.BILL,
            amount = Money.fromDouble(650.0),
            dayOfMonth = 5,
            categoryUid = "11", // Household
            accountUid = "1",
            requireConfirmation = true,
            startDate = LocalDate.of(2026, 12, 1),
            nextDueDate = LocalDate.of(2026, 12, 5)
        )
        val missingRefRule = RecurringRule(
            uid = "bad-1",
            title = "Deleted Cat Bill",
            ruleType = RecurringRuleType.BILL,
            amount = Money.fromDouble(100.0),
            dayOfMonth = 5,
            categoryUid = "nonexistent-uid",
            accountUid = "1",
            requireConfirmation = false,
            startDate = LocalDate.of(2026, 12, 1),
            nextDueDate = LocalDate.of(2026, 12, 5)
        )

        recurringUseCase.saveRule(sipRule)
        recurringUseCase.saveRule(billConfirmRule)
        recurringUseCase.saveRule(missingRefRule)

        // Opened late on Dec 8 -> SIP catches up dated Dec 5; Electricity queues for confirmation; bad-1 logs failure
        val run1 = recurringUseCase.evaluateDue(today = LocalDate.of(2026, 12, 8), forceIgnoreCadence = true)
        assertEquals(1, run1.postedCount)
        assertEquals(500000L, run1.postedAmount.minorUnits)
        assertEquals(1, run1.pendingConfirmations.size)
        assertEquals("bill-1", run1.pendingConfirmations.first().rule.uid)
        assertEquals(1, run1.failedCount)

        // Reopen same day -> zero duplicate posts
        val run2 = recurringUseCase.evaluateDue(today = LocalDate.of(2026, 12, 8), forceIgnoreCadence = true)
        assertEquals(0, run2.postedCount)

        // Confirm variable bill with adjusted amount
        recurringUseCase.confirmAndPost(run1.pendingConfirmations.first(), Money.fromDouble(840.0), "Dec EB")
        val allTxs = repo.getAllTransactions()
        assertEquals(2, allTxs.size)
        assertTrue(allTxs.any { it.amount == Money.fromDouble(5000.0) && it.date == LocalDate.of(2026, 12, 5) })
        assertTrue(allTxs.any { it.amount == Money.fromDouble(840.0) && it.date == LocalDate.of(2026, 12, 5) })

        // Undo auto-posted SIP
        recurringUseCase.undoPosted(run1.postedTxUids)
        assertEquals(1, repo.getAllTransactions().size)
    }

    @Test
    fun `category update preserves emoji, reassigns parent, keeps transaction links, and cascade soft-deletes`() = runTest {
        val parentA = repo.addCategory("Food", type = 1, parentUid = "0")
        val parentB = repo.addCategory("Lifestyle", type = 1, parentUid = "0")
        val sub = repo.addCategory("Coffee", type = 1, parentUid = parentA)

        // Link a transaction to the subcategory
        val txUid = repo.saveTransaction(
            existingUid = null,
            type = TxType.EXPENSE,
            amount = Money.fromDouble(150.0),
            date = LocalDate.of(2026, 12, 10),
            categoryUid = sub,
            accountUid = "1",
            note = "Latte"
        )

        // Backdate C_UTIME and set isSynced=1 to confirm update refreshes both
        val db = legacyDb.getDatabase()
        db.execSQL("UPDATE ZCATEGORY SET C_UTIME = 1000, isSynced = 1 WHERE uid = ?", arrayOf(sub))

        // Rename with inline emoji and reassign parent from Food -> Lifestyle
        repo.updateCategory(sub, "☕ Espresso", parentB)

        val updated = repo.getCategories().first { it.uid == sub }
        assertEquals("☕ Espresso", updated.name)
        assertEquals(parentB, updated.parentUid)
        assertEquals(2, updated.status)

        db.rawQuery("SELECT C_UTIME, isSynced FROM ZCATEGORY WHERE uid = ?", arrayOf(sub)).use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.getLong(0) > 1000L)
            assertEquals(0, c.getInt(1))
        }

        // Rename parent while keeping it root
        repo.updateCategory(parentB, "🌿 Lifestyle", "0")
        val updatedParent = repo.getCategories().first { it.uid == parentB }
        assertEquals("🌿 Lifestyle", updatedParent.name)
        assertEquals("0", updatedParent.parentUid)
        assertEquals(0, updatedParent.status)

        // Self-parent guard promotes/keeps category as root
        repo.updateCategory(parentA, "Dining", parentA)
        val selfGuarded = repo.getCategories().first { it.uid == parentA }
        assertEquals("0", selfGuarded.parentUid)
        assertEquals(0, selfGuarded.status)

        // Historical transaction join still resolves updated category and parent names
        val tx = repo.getTransactionByUid(txUid)
        assertNotNull(tx)
        assertEquals(sub, tx!!.categoryUid)
        assertEquals("☕ Espresso", tx.categoryName)
        assertEquals(parentB, tx.parentCategoryUid)
        assertEquals("🌿 Lifestyle", tx.parentCategoryName)
        assertEquals(1, repo.countTransactionsForCategory(sub))

        // Cascade soft-delete parentB marks both parentB and child sub as deleted without orphans
        repo.deleteCategoryCascade(parentB)
        val remaining = repo.getCategories().map { it.uid }.toSet()
        assertFalse(remaining.contains(parentB))
        assertFalse(remaining.contains(sub))
        assertTrue(remaining.contains(parentA))

        // Soft-deleted historical rows still resolve via LEFT JOIN
        assertNotNull(repo.getTransactionByUid(txUid))
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `consecutive single-table invalidations emit distinct versions and use_sub_category round-trips`() = runTest {
        val events = mutableListOf<DbChangeEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            repo.changes.take(4).toList(events)
        }

        // Toggle OFF -> ON -> OFF consecutively on the same table (ZETC)
        repo.setConfigKey("use_sub_category", "0")
        assertFalse(repo.getConfig().useSubCategory)

        repo.setConfigKey("use_sub_category", "1")
        assertTrue(repo.getConfig().useSubCategory)

        repo.setConfigKey("use_sub_category", "0")
        assertFalse(repo.getConfig().useSubCategory)

        collectJob.join()
        assertEquals(4, events.size)
        // Every emission has a strictly increasing version so State equality never drops repeats
        assertTrue(events[0].version < events[1].version)
        assertTrue(events[1].version < events[2].version)
        assertTrue(events[2].version < events[3].version)
        assertEquals(setOf("ZETC"), events[1].tables)
        assertEquals(setOf("ZETC"), events[2].tables)
        assertEquals(setOf("ZETC"), events[3].tables)
        assertNotEquals(events[1], events[2])
        assertNotEquals(events[2], events[3])
    }

    @Test
    fun `backup validation rejects corrupt non-sqlite files`() {
        val junk = File(context.cacheDir, "corrupt.sqlite").apply { writeText("not a database") }
        val res = LegacyLedgerDb.validateSqliteFile(junk)
        assertTrue(res is LegacyLedgerDb.ValidationResult.Invalid)
        junk.delete()
    }

    @Test
    fun `repository saves compressed image metadata, rejects oversized BLOB, cascades delete, and caches forecast`() = runTest {
        val txUid = repo.saveTransaction(
            existingUid = null,
            type = TxType.EXPENSE,
            amount = Money.fromDouble(250.0),
            date = LocalDate.of(2026, 11, 10),
            categoryUid = "17",
            accountUid = "1",
            note = "Receipt test"
        )

        // Oversized payload is rejected before DB insert
        var threwOversized = false
        try {
            repo.saveTransactionImage(
                txUid,
                CompressedTransactionImage(ByteArray(TransactionImageEntity.MAX_BYTE_SIZE + 1), 800, 600)
            )
        } catch (_: ImageTooLargeException) {
            threwOversized = true
        }
        assertTrue(threwOversized)
        assertTrue(repo.attachedTxUids.first().isEmpty())

        // Valid compressed payload stores cleanly and shows up in lightweight txUid flow
        val smallBytes = byteArrayOf(82, 73, 70, 70, 1, 2, 3)
        repo.saveTransactionImage(txUid, CompressedTransactionImage(smallBytes, 320, 240))
        assertEquals(setOf(txUid), repo.attachedTxUids.first())
        assertArrayEquals(smallBytes, repo.getTransactionImage(txUid)!!.imageBytes)

        // Forecast computes and persists into isolated sidecar table
        val forecast = repo.computeAndCacheExpenseForecast(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            today = LocalDate.of(2026, 12, 19)
        )
        assertTrue(forecast.totalPredicted.minorUnits > 0L)
        val cachedRows = localDb.categoryExpenseForecastDao().getForPeriod("MONTHLY", "2026-12")
        assertTrue(cachedRows.isNotEmpty())

        // Deleting transaction cascades delete to transaction_image
        repo.deleteTransaction(txUid)
        assertNull(repo.getTransactionImage(txUid))
        assertTrue(repo.attachedTxUids.first().isEmpty())
    }
}
