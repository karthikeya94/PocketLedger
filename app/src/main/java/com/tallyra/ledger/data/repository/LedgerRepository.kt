package com.tallyra.ledger.data.repository

import android.content.Context
import android.net.Uri
import com.tallyra.ledger.data.legacy.*
import com.tallyra.ledger.data.local.CategoryExpenseForecastDao
import com.tallyra.ledger.data.local.CategoryExpenseForecastEntity
import com.tallyra.ledger.data.local.CompressedTransactionImage
import com.tallyra.ledger.data.local.RecurringRuleDao
import com.tallyra.ledger.data.local.TransactionImageCompressor
import com.tallyra.ledger.data.local.TransactionImageDao
import com.tallyra.ledger.data.local.TransactionImageEntity
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.BillingPeriodCalculator
import com.tallyra.ledger.domain.util.CategoryExpenseForecastCalculator
import com.tallyra.ledger.domain.util.ForecastPeriodType
import com.tallyra.ledger.domain.util.PeriodForecastResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class LedgerRepository(
    val legacyDb: LegacyLedgerDb,
    val transactionDao: TransactionDao,
    val categoryDao: CategoryDao,
    val accountDao: AccountDao,
    val configDao: ConfigDao,
    val memoDao: MemoDao,
    val budgetDao: BudgetDao,
    val tagDao: TagDao,
    val favoriteDao: FavoriteDao,
    val repeatDao: RepeatDao,
    val photoDao: PhotoDao,
    private val forecastDao: CategoryExpenseForecastDao? = null,
    private val transactionImageDao: TransactionImageDao? = null,
    private val recurringRuleDao: RecurringRuleDao? = null
) {
    val changes: Flow<DbChangeEvent> = legacyDb.invalidations.onStart {
        emit(DbChangeEvent(0L, LegacyLedgerDb.ALL_TABLES))
    }

    val attachedTxUids: Flow<Set<String>> =
        transactionImageDao?.observeAttachedTxUids()?.map { it.toSet() } ?: flowOf(emptySet())

    suspend fun getTransactionsForMonth(yearMonth: YearMonth, startDay: Int): List<LedgerTransaction> =
        withContext(Dispatchers.IO) {
            val (start, end) = BillingPeriodCalculator.monthRange(yearMonth, startDay)
            transactionDao.getTransactionsInRange(start, end)
        }

    suspend fun getTransactionsInRange(start: LocalDate, end: LocalDate, asc: Boolean = false): List<LedgerTransaction> =
        withContext(Dispatchers.IO) {
            transactionDao.getTransactionsInRange(start, end, orderAsc = asc)
        }

    suspend fun getAllTransactions(asc: Boolean = false): List<LedgerTransaction> =
        withContext(Dispatchers.IO) {
            transactionDao.getAllActiveTransactions(orderAsc = asc)
        }

    suspend fun getTransactionByUid(uid: String): LedgerTransaction? =
        withContext(Dispatchers.IO) { transactionDao.getByUid(uid) }

    suspend fun getNoteSuggestions(prefix: String): List<String> =
        withContext(Dispatchers.IO) { transactionDao.getDistinctNoteSuggestions(prefix) }

    suspend fun saveTransaction(
        existingUid: String?,
        type: TxType,
        amount: Money,
        date: LocalDate,
        categoryUid: String,
        accountUid: String,
        toAccountUid: String = "",
        note: String = "",
        description: String = "",
        tagUids: Set<String> = emptySet(),
        photoPath: String? = null
    ): String = withContext(Dispatchers.IO) {
        val now = java.time.LocalTime.now()
        val tsMs = date.atTime(now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val currency = accountDao.getMainCurrency().uid
        val txUid = if (existingUid.isNullOrBlank()) {
            transactionDao.insert(
                type = type,
                amount = amount,
                date = date,
                timestampMs = tsMs,
                categoryUid = categoryUid,
                accountUid = accountUid,
                toAccountUid = toAccountUid,
                note = note,
                description = description,
                currencyUid = currency
            )
        } else {
            transactionDao.update(
                uid = existingUid,
                type = type,
                amount = amount,
                date = date,
                timestampMs = tsMs,
                categoryUid = categoryUid,
                accountUid = accountUid,
                toAccountUid = toAccountUid,
                note = note,
                description = description
            )
            existingUid
        }
        tagUids.forEach { tagUid ->
            runCatching { tagDao.linkTransactionTag(txUid, tagUid) }
        }
        if (!photoPath.isNullOrBlank()) {
            runCatching { photoDao.insertPhotoRef(txUid, photoPath, File(photoPath).name) }
        }
        txUid
    }

    suspend fun deleteTransaction(uid: String) = withContext(Dispatchers.IO) {
        transactionDao.deleteHard(uid)
        transactionImageDao?.deleteByTxUid(uid)
    }

    suspend fun getTransactionImage(txUid: String): TransactionImageEntity? =
        withContext(Dispatchers.IO) { transactionImageDao?.getByTxUid(txUid) }

    suspend fun saveTransactionImage(txUid: String, image: CompressedTransactionImage) =
        withContext(Dispatchers.IO) {
            TransactionImageCompressor.validateByteSize(image.byteSize)
            val dao = transactionImageDao
                ?: throw IllegalStateException("Local image storage is not configured.")
            dao.upsert(
                TransactionImageEntity(
                    txUid = txUid,
                    imageBytes = image.bytes,
                    width = image.width,
                    height = image.height,
                    byteSize = image.byteSize,
                    mimeType = image.mimeType,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }

    suspend fun deleteTransactionImage(txUid: String) =
        withContext(Dispatchers.IO) { transactionImageDao?.deleteByTxUid(txUid) }

    suspend fun computeAndCacheExpenseForecast(
        periodType: ForecastPeriodType,
        anchorDate: LocalDate,
        anchorMonth: YearMonth,
        startDay: Int,
        weekStartDay: Int,
        today: LocalDate = LocalDate.now(),
        minTransactions: Int = 0,
        highConfidenceOnly: Boolean = false
    ): PeriodForecastResult = withContext(Dispatchers.IO) {
        val (fetchStart, fetchEnd) = CategoryExpenseForecastCalculator.combinedFetchRange(
            periodType = periodType,
            anchorDate = anchorDate,
            anchorMonth = anchorMonth,
            startDay = startDay,
            weekStartDay = weekStartDay
        )
        val txs = transactionDao.getTransactionsInRange(fetchStart, fetchEnd)
        val fixedByParent = if (periodType == ForecastPeriodType.MONTHLY && recurringRuleDao != null) {
            val catParentMap = categoryDao.getAllActive().associate { cat ->
                cat.uid to if (cat.isParent) cat.uid else cat.parentUid
            }
            recurringRuleDao.getAll()
                .filter { it.isEnabled }
                .groupBy { rule -> catParentMap[rule.categoryUid] ?: rule.categoryUid }
                .mapValues { (_, rules) -> rules.sumOf { it.amountMinor } }
        } else {
            emptyMap()
        }
        val result = CategoryExpenseForecastCalculator.compute(
            periodType = periodType,
            anchorDate = anchorDate,
            anchorMonth = anchorMonth,
            startDay = startDay,
            weekStartDay = weekStartDay,
            transactions = txs,
            today = today,
            fixedCommitmentsByParentCategory = fixedByParent,
            minTransactions = minTransactions,
            highConfidenceOnly = highConfidenceOnly
        )
        forecastDao?.let { dao ->
            val nowMs = System.currentTimeMillis()
            dao.deleteForPeriod(periodType.name, result.periodKey)
            if (result.byCategory.isNotEmpty()) {
                val rows = result.byCategory.values.map { item ->
                    CategoryExpenseForecastEntity(
                        periodType = periodType.name,
                        periodKey = result.periodKey,
                        categoryUid = item.categoryUid,
                        predictedMinor = item.predicted.minorUnits,
                        actualSoFarMinor = item.actual.minorUnits,
                        confidencePct = item.confidencePct,
                        sampleCount = item.sampleCount,
                        computedAtMs = nowMs
                    )
                }
                dao.upsertAll(rows)
            }
        }
        result
    }

    suspend fun clearForecastCache() = withContext(Dispatchers.IO) {
        forecastDao?.clearAll()
    }

    suspend fun getCategories(): List<Category> = withContext(Dispatchers.IO) {
        categoryDao.getAllActive()
    }

    suspend fun getAccounts(): List<Account> = withContext(Dispatchers.IO) {
        accountDao.getAccounts()
    }

    suspend fun getAssetGroups(): List<AssetGroup> = withContext(Dispatchers.IO) {
        accountDao.getAssetGroups()
    }

    suspend fun getMainCurrency(): CurrencyInfo = withContext(Dispatchers.IO) {
        accountDao.getMainCurrency()
    }

    suspend fun getAccountBalances(upToDate: LocalDate? = null): List<AccountBalance> =
        withContext(Dispatchers.IO) {
            val groups = accountDao.getAssetGroups().associateBy { it.uid }
            val netMap = transactionDao.getAccountNetMap(upToDate)
            accountDao.getAccounts().map { acc ->
                val group = groups[acc.groupUid] ?: AssetGroup(acc.groupUid, "Others", 7, 99)
                val bal = netMap[acc.uid] ?: Money.ZERO
                AccountBalance(
                    account = acc,
                    group = group,
                    balance = bal,
                    balancePayable = if (group.uid == "2" && bal.isNegative) bal.abs else Money.ZERO,
                    outstandingBalance = if (group.uid == "2" && bal.isNegative) bal.abs else Money.ZERO
                )
            }
        }

    suspend fun getTotalStatsPoints(anchorMonth: YearMonth, startDay: Int, monthCount: Int = 6): List<TotalStatsPoint> =
        withContext(Dispatchers.IO) {
            val all = transactionDao.getAllActiveTransactions(orderAsc = true)
            computeTotalStatsPoints(all, anchorMonth, startDay, monthCount)
        }

    fun computeTotalStatsPoints(
        allTransactions: List<LedgerTransaction>,
        anchorMonth: YearMonth,
        startDay: Int,
        monthCount: Int = 6
    ): List<TotalStatsPoint> {
        val months = (monthCount - 1 downTo 0).map { anchorMonth.minusMonths(it.toLong()) }
        return months.map { ym ->
            val (start, end) = BillingPeriodCalculator.monthRange(ym, startDay)
            var cum = Money.ZERO
            var inc = Money.ZERO
            var exp = Money.ZERO
            for (tx in allTransactions) {
                if (!tx.date.isAfter(end)) {
                    when (tx.type) {
                        TxType.INCOME -> cum += tx.amount
                        TxType.EXPENSE -> cum -= tx.amount
                        TxType.TRANSFER -> Unit
                    }
                }
                if (!tx.date.isBefore(start) && !tx.date.isAfter(end)) {
                    when (tx.type) {
                        TxType.INCOME -> inc += tx.amount
                        TxType.EXPENSE -> exp += tx.amount
                        TxType.TRANSFER -> Unit
                    }
                }
            }
            TotalStatsPoint(
                label = ym.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() },
                yearMonth = ym,
                cumulativeBalance = cum,
                income = inc,
                expense = exp
            )
        }
    }

    suspend fun getMonthlySummaries(year: Int, startDay: Int): List<MonthlySummary> =
        withContext(Dispatchers.IO) {
            val (yStart, yEnd) = BillingPeriodCalculator.yearRange(year, startDay)
            val txs = transactionDao.getTransactionsInRange(yStart, yEnd)
            (12 downTo 1).map { m ->
                val ym = YearMonth.of(year, m)
                val (start, end) = BillingPeriodCalculator.monthRange(ym, startDay)
                var inc = Money.ZERO
                var exp = Money.ZERO
                for (tx in txs) {
                    if (!tx.date.isBefore(start) && !tx.date.isAfter(end)) {
                        when (tx.type) {
                            TxType.INCOME -> inc += tx.amount
                            TxType.EXPENSE -> exp += tx.amount
                            TxType.TRANSFER -> Unit
                        }
                    }
                }
                MonthlySummary(ym, start, end, inc, exp)
            }
        }

    suspend fun computeStats(
        transactions: List<LedgerTransaction>,
        type: TxType
    ): List<StatsSlice> {
        val filtered = transactions.filter { it.type == type }
        val totalMinor = filtered.sumOf { it.amount.minorUnits }
        if (totalMinor <= 0L) return emptyList()
        return filtered
            .groupBy { it.parentCategoryUid }
            .map { (parentUid, items) ->
                val parentName = items.first().parentCategoryName
                val sum = items.sumOf { it.amount.minorUnits }
                val subSlices = items
                    .groupBy { it.categoryUid }
                    .map { (cUid, subItems) ->
                        SubStatsSlice(
                            categoryUid = cUid,
                            categoryName = subItems.first().categoryName,
                            amount = Money(subItems.sumOf { it.amount.minorUnits }),
                            count = subItems.size
                        )
                    }
                    .sortedByDescending { it.amount.minorUnits }
                StatsSlice(
                    categoryUid = parentUid,
                    categoryName = parentName,
                    amount = Money(sum),
                    sharePercent = (sum.toDouble() / totalMinor.toDouble()) * 100.0,
                    transactionCount = items.size,
                    subSlices = subSlices
                )
            }
            .sortedByDescending { it.amount.minorUnits }
    }

    suspend fun getConfig(): LedgerConfig = withContext(Dispatchers.IO) { configDao.getConfig() }

    suspend fun setConfigKey(key: String, value: String) = withContext(Dispatchers.IO) {
        configDao.setKey(key, value)
    }

    suspend fun getMemos(): List<MemoItem> = withContext(Dispatchers.IO) { memoDao.getAll() }
    suspend fun saveMemo(uid: String?, title: String, content: String, pinned: Boolean) =
        withContext(Dispatchers.IO) { memoDao.upsert(uid, title, content, pinned) }
    suspend fun deleteMemo(uid: String) = withContext(Dispatchers.IO) { memoDao.softDelete(uid) }

    suspend fun getBudgets(): List<BudgetItem> = withContext(Dispatchers.IO) { budgetDao.getAll() }
    suspend fun addBudget(targetUid: String, amount: Money, isTotal: Boolean) =
        withContext(Dispatchers.IO) { budgetDao.insertMonthlyBudget(targetUid, amount, isTotal) }
    suspend fun deleteBudget(uid: String) = withContext(Dispatchers.IO) { budgetDao.delete(uid) }

    suspend fun getTags(): List<TagItem> = withContext(Dispatchers.IO) { tagDao.getAll() }
    suspend fun addTag(name: String) = withContext(Dispatchers.IO) { tagDao.insert(name) }
    suspend fun deleteTag(uid: String) = withContext(Dispatchers.IO) { tagDao.delete(uid) }

    suspend fun getFavorites(): List<FavoriteItem> = withContext(Dispatchers.IO) { favoriteDao.getAll() }
    suspend fun addFavorite(type: TxType, amount: Money, categoryUid: String, accountUid: String, memo: String) =
        withContext(Dispatchers.IO) { favoriteDao.insert(type, amount, categoryUid, accountUid, memo) }

    suspend fun getRepeats(): List<RepeatTemplate> = withContext(Dispatchers.IO) { repeatDao.getAll() }

    suspend fun addCategory(name: String, type: Int, parentUid: String) =
        withContext(Dispatchers.IO) { categoryDao.insert(name, type, parentUid) }
    suspend fun renameCategory(uid: String, name: String) =
        withContext(Dispatchers.IO) { categoryDao.updateName(uid, name) }
    suspend fun updateCategory(uid: String, name: String, parentUid: String) =
        withContext(Dispatchers.IO) { categoryDao.updateCategory(uid, name, parentUid) }
    suspend fun deleteCategory(uid: String) =
        withContext(Dispatchers.IO) { categoryDao.softDelete(uid) }
    suspend fun deleteCategoryCascade(uid: String) =
        withContext(Dispatchers.IO) { categoryDao.softDeleteWithChildren(uid) }
    suspend fun reorderCategories(orderedUids: List<String>) =
        withContext(Dispatchers.IO) { categoryDao.updateOrder(orderedUids) }
    suspend fun countTransactionsForCategory(uid: String): Int =
        withContext(Dispatchers.IO) { transactionDao.countByCategory(uid) }

    suspend fun addAccount(name: String, groupUid: String, cardDayFin: String, cardDayPay: String) =
        withContext(Dispatchers.IO) { accountDao.insertAccount(name, groupUid, cardDayFin = cardDayFin, cardDayPay = cardDayPay) }
    suspend fun updateAccount(uid: String, name: String, groupUid: String, cardDayFin: String, cardDayPay: String) =
        withContext(Dispatchers.IO) { accountDao.updateAccount(uid, name, groupUid, cardDayFin, cardDayPay) }

    suspend fun clearContentsOnly() = withContext(Dispatchers.IO) {
        transactionDao.clearContentsOnly()
    }

    suspend fun completeReset() = withContext(Dispatchers.IO) {
        legacyDb.resetFromEmptyAsset()
    }
}

class BackupRestoreUseCase(
    private val context: Context,
    private val legacyDb: LegacyLedgerDb
) {
    suspend fun exportToUri(destUri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            legacyDb.checkpointAndFlush()
            val file = legacyDb.ensureInitialized()
            val out = context.contentResolver.openOutputStream(destUri)
                ?: throw IllegalStateException("Could not open destination file for writing.")
            out.use { output ->
                FileInputStream(file).use { input ->
                    input.copyTo(output)
                }
            }
            file.length()
        }
    }

    suspend fun restoreFromUri(sourceUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "restore_staging.sqlite")
        try {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: return@withContext Result.failure(IllegalStateException("Could not open selected backup file."))
            input.use { stream ->
                staging.outputStream().use { out -> stream.copyTo(out) }
            }
            when (val result = LegacyLedgerDb.validateSqliteFile(staging)) {
                is LegacyLedgerDb.ValidationResult.Invalid -> {
                    staging.delete()
                    Result.failure(IllegalArgumentException(result.reason))
                }
                is LegacyLedgerDb.ValidationResult.Valid -> {
                    legacyDb.replaceDatabaseFileAtomically(staging, saveRollbackSnapshot = true)
                    staging.delete()
                    Result.success(result.tableCount)
                }
            }
        } catch (e: Exception) {
            staging.delete()
            Result.failure(e)
        }
    }
}
