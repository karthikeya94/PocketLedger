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
    fun `repository saves compressed image metadata, rejects oversized BLOB, and cascades delete`() = runTest {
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

        // Deleting transaction cascades delete to transaction_image
        repo.deleteTransaction(txUid)
        assertNull(repo.getTransactionImage(txUid))
        assertTrue(repo.attachedTxUids.first().isEmpty())
    }

    @Test
    fun `migrated pocketledger export passes validation, preserves all active rows, splits, notes, and card mapping`() = runTest {
        val migratedFile = File("../docs/pocketledger_backup_migrated.sqlite")
        assertTrue("Expected migrated backup at ${migratedFile.absolutePath}", migratedFile.exists())

        val validation = LegacyLedgerDb.validateSqliteFile(migratedFile)
        assertTrue("Expected Valid result, got $validation", validation is LegacyLedgerDb.ValidationResult.Valid)

        legacyDb.replaceDatabaseFileAtomically(migratedFile, saveRollbackSnapshot = false)
        val db = legacyDb.getDatabase()

        val userVersion = db.rawQuery("PRAGMA user_version", null).use { c ->
            c.moveToFirst(); c.getInt(0)
        }
        assertEquals(19, userVersion)

        val tables = mutableSetOf<String>()
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'",
            null
        ).use { c ->
            while (c.moveToNext()) tables.add(c.getString(0))
        }
        assertEquals(LegacyLedgerDb.REQUIRED_TABLES, tables)

        val indexCount = db.rawQuery(
            "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name NOT LIKE 'sqlite_%'",
            null
        ).use { c -> c.moveToFirst(); c.getInt(0) }
        assertEquals(32, indexCount)

        val triggerCount = db.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='trigger'", null)
            .use { c -> c.moveToFirst(); c.getInt(0) }
        val viewCount = db.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='view'", null)
            .use { c -> c.moveToFirst(); c.getInt(0) }
        assertEquals(0, triggerCount)
        assertEquals(0, viewCount)

        // All 2,195 active transactions load with exact totals and zero uncategorized entries
        val all = repo.getAllTransactions()
        assertEquals(2195, all.size)
        assertTrue(all.none { it.categoryUid.isBlank() })
        val totalIncome = all.filter { it.type == TxType.INCOME }.sumOf { it.amount.minorUnits }
        val totalExpense = all.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits }
        assertEquals(350000L, totalIncome)
        assertEquals(63415723L, totalExpense)

        // Split rows expanded with exact category and amount
        val split2142Tea = all.firstOrNull { it.uid == "tx-2142-split-1" }
        val split2142Bev = all.firstOrNull { it.uid == "tx-2142-split-2" }
        val split2150Laundry = all.firstOrNull { it.uid == "tx-2150-split-5" }
        val split2150Snack = all.firstOrNull { it.uid == "tx-2150-split-6" }
        assertNotNull(split2142Tea)
        assertNotNull(split2142Bev)
        assertNotNull(split2150Laundry)
        assertNotNull(split2150Snack)
        assertEquals(2000L, split2142Tea!!.amount.minorUnits)
        assertEquals("tea", split2142Tea.categoryName)
        assertEquals(2000L, split2142Bev!!.amount.minorUnits)
        assertEquals("Beverages", split2142Bev.categoryName)
        assertEquals(9900L, split2150Laundry!!.amount.minorUnits)
        assertEquals("Laundry", split2150Laundry.categoryName)
        assertEquals(17600L, split2150Snack!!.amount.minorUnits)
        assertEquals("snack", split2150Snack.categoryName)

        // 8 backfilled txn.note descriptions appear in ZDATA/description
        val notes = all.map { it.description }.filter { it.isNotBlank() }
        assertEquals(8, notes.size)
        assertTrue(notes.contains("Xerox"))
        assertTrue(notes.contains("pg eb"))
        assertTrue(notes.contains("tea snack"))

        // All 67 active categories including new PG Rent / rent / eb / turf
        val categories = repo.getCategories()
        assertEquals(67, categories.size)
        val catNames = categories.map { it.name }.toSet()
        assertTrue(catNames.containsAll(setOf("PG Rent", "rent", "eb", "turf")))

        // Reference ASSETGROUP/ASSETS mapping ensures only Card uses group.uid == "2"
        val groups = repo.getAssetGroups()
        assertEquals(11, groups.size)
        val balances = repo.getAccountBalances()
        assertEquals(3, balances.size)
        val accountsBal = balances.first { it.account.name == "Accounts" }
        val cashBal = balances.first { it.account.name == "Cash" }
        val cardBal = balances.first { it.account.name == "Card" }
        assertEquals("1", accountsBal.group.uid)
        assertEquals(Money.ZERO, accountsBal.balancePayable)
        assertEquals("11", cashBal.group.uid)
        assertEquals("2", cardBal.group.uid)

        // Empty optional tables return empty collections cleanly
        assertTrue(repo.getBudgets().isEmpty())
        assertTrue(repo.getMemos().isEmpty())
        assertTrue(repo.getFavorites().isEmpty())
        assertTrue(repo.getRepeats().isEmpty())
        assertEquals(2, repo.getTags().size)
    }

    @Test
    fun `unmigrated hybrid pocketledger export is rejected due to missing uppercase CURRENCY`() {
        val rawExport = File("../docs/1pocketledger_export.sqlite")
        assertTrue("Expected source export at ${rawExport.absolutePath}", rawExport.exists())

        val result = LegacyLedgerDb.validateSqliteFile(rawExport)
        assertTrue("Expected Invalid result, got $result", result is LegacyLedgerDb.ValidationResult.Invalid)
        val reason = (result as LegacyLedgerDb.ValidationResult.Invalid).reason
        assertTrue("Expected CURRENCY missing in reason: $reason", reason.contains("CURRENCY"))
    }

    @Test
    fun `frequent categories query enforces 90-day cutoff, limit 5, non-transfer filter, tie-break, and soft-delete exclusion`() = runTest {
        val today = LocalDate.now()
        val foodParent = repo.addCategory("Food", type = 1, parentUid = "0")
        val lunchSub = repo.addCategory("Lunch", type = 1, parentUid = foodParent)
        val dinnerSub = repo.addCategory("Dinner", type = 1, parentUid = foodParent)
        val transportParent = repo.addCategory("Transport", type = 1, parentUid = "0")
        val healthParent = repo.addCategory("Health", type = 1, parentUid = "0")
        val salaryParent = repo.addCategory("Salary", type = 0, parentUid = "0")
        val extraParent = repo.addCategory("Books", type = 1, parentUid = "0")
        val deletedParent = repo.addCategory("OldCat", type = 1, parentUid = "0")

        suspend fun addTx(type: TxType, catUid: String, daysAgo: Long) {
            repo.saveTransaction(
                existingUid = null,
                type = type,
                amount = Money.fromDouble(100.0),
                date = today.minusDays(daysAgo),
                categoryUid = catUid,
                accountUid = "1"
            )
        }

        // Lunch: 4 recent
        repeat(4) { addTx(TxType.EXPENSE, lunchSub, it.toLong() + 1) }
        // Dinner: 3 recent + 5 older than 90 days (old ones must be ignored)
        repeat(3) { addTx(TxType.EXPENSE, dinnerSub, it.toLong() + 2) }
        repeat(5) { addTx(TxType.EXPENSE, dinnerSub, 95L + it) }
        // Deleted category: 10 recent (must be excluded after soft delete)
        repeat(10) { addTx(TxType.EXPENSE, deletedParent, it.toLong() + 1) }
        repo.deleteCategory(deletedParent)
        // Transfer: 8 recent (must be excluded)
        repeat(8) { addTx(TxType.TRANSFER, extraParent, it.toLong() + 1) }
        // Transport: 2 recent (latest 1 day ago)
        addTx(TxType.EXPENSE, transportParent, 1)
        addTx(TxType.EXPENSE, transportParent, 10)
        // Health: 2 recent (latest 3 days ago -> loses tie to Transport)
        addTx(TxType.EXPENSE, healthParent, 3)
        addTx(TxType.EXPENSE, healthParent, 8)
        // Salary (Income): 1 recent
        addTx(TxType.INCOME, salaryParent, 5)
        // Books (6th place): 1 recent, older than Salary
        addTx(TxType.EXPENSE, extraParent, 20)

        val top5 = repo.getFrequentCategories(days = 90, limit = 5)
        assertEquals(5, top5.size)
        assertEquals(lunchSub, top5[0].categoryUid)
        assertEquals(foodParent, top5[0].parentCategoryUid)
        assertEquals("Food", top5[0].parentCategoryName)
        assertEquals(TxType.EXPENSE, top5[0].type)
        assertEquals(4, top5[0].usageCount)

        assertEquals(dinnerSub, top5[1].categoryUid)
        assertEquals(3, top5[1].usageCount)

        assertEquals(transportParent, top5[2].categoryUid)
        assertEquals(2, top5[2].usageCount)

        assertEquals(healthParent, top5[3].categoryUid)
        assertEquals(2, top5[3].usageCount)

        assertEquals(salaryParent, top5[4].categoryUid)
        assertEquals(TxType.INCOME, top5[4].type)
        assertEquals(1, top5[4].usageCount)
    }
}
