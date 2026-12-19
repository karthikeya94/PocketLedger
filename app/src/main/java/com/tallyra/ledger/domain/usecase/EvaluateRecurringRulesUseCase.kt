package com.tallyra.ledger.domain.usecase

import com.tallyra.ledger.data.legacy.AccountDao
import com.tallyra.ledger.data.legacy.CategoryDao
import com.tallyra.ledger.data.legacy.TransactionDao
import com.tallyra.ledger.data.local.*
import com.tallyra.ledger.data.prefs.UserPreferencesRepository
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.RecurringDateCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

class EvaluateRecurringRulesUseCase(
    private val ruleDao: RecurringRuleDao,
    private val logDao: RecurringExecutionLogDao,
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val accountDao: AccountDao,
    private val prefsRepo: UserPreferencesRepository
) {
    fun observeRules(): Flow<List<RecurringRule>> =
        ruleDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeLogs(): Flow<List<RecurringExecutionLog>> =
        logDao.observeRecent().map { list -> list.map { it.toDomain() } }

    suspend fun saveRule(rule: RecurringRule) = withContext(Dispatchers.IO) {
        ruleDao.upsert(rule.toEntity())
    }

    suspend fun deleteRule(uid: String) = withContext(Dispatchers.IO) {
        ruleDao.deleteByUid(uid)
    }

    suspend fun setEnabled(uid: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        ruleDao.setEnabled(uid, enabled, System.currentTimeMillis())
    }

    /**
     * Foreground-only scheduler check. Zero WorkManager, AlarmManager, or background service.
     */
    suspend fun evaluateDue(
        today: LocalDate = LocalDate.now(),
        forceIgnoreCadence: Boolean = false
    ): RecurringRunResult = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.current()
        val todayIso = today.toString()
        if (!forceIgnoreCadence &&
            prefs.recurringCheckCadence == RecurringCheckCadence.ONCE_PER_DAY &&
            prefs.lastRecurringCheckDate == todayIso
        ) {
            return@withContext RecurringRunResult()
        }

        val dueRules = ruleDao.getDueRules(todayIso)
        if (dueRules.isEmpty()) {
            prefsRepo.setLastRecurringCheckDate(todayIso)
            return@withContext RecurringRunResult()
        }

        val categories = categoryDao.getAllActive().associateBy { it.uid }
        val accounts = accountDao.getAccounts().associateBy { it.uid }

        var postedCount = 0
        var postedMinor = 0L
        val postedTxUids = mutableListOf<String>()
        var failedCount = 0
        val missingRefTitles = mutableListOf<String>()
        val pendingConfirmations = mutableListOf<PendingConfirmationItem>()

        for (entity in dueRules) {
            val cat = categories[entity.categoryUid]
            val acc = accounts[entity.accountUid]
            if (cat == null || acc == null) {
                val period = entity.nextDueDate.take(7)
                val existing = logDao.findByRuleAndPeriod(entity.uid, period)
                if (existing == null || existing.status != "POSTED") {
                    logDao.insert(
                        RecurringExecutionLogEntity(
                            ruleUid = entity.uid,
                            periodKey = period,
                            dueDate = entity.nextDueDate,
                            txUid = null,
                            amountMinor = entity.amountMinor,
                            status = "FAILED_MISSING_REF",
                            message = if (cat == null) "Missing category (${entity.categoryUid})" else "Missing account (${entity.accountUid})",
                            executedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                failedCount++
                missingRefTitles.add(entity.title)
                continue
            }

            if (entity.requireConfirmation) {
                val dueDate = LocalDate.parse(entity.nextDueDate)
                val periodKey = RecurringDateCalculator.periodKey(dueDate)
                val existingLog = logDao.findByRuleAndPeriod(entity.uid, periodKey)
                if (existingLog == null || existingLog.status == "FAILED_MISSING_REF") {
                    pendingConfirmations.add(
                        PendingConfirmationItem(
                            rule = entity.toDomain(),
                            dueDate = dueDate,
                            periodKey = periodKey,
                            categoryName = cat.name,
                            accountName = acc.name
                        )
                    )
                }
                continue
            }

            // Auto-post loop with missed-date catch-up (capped at 12 months per open)
            var currentDue = LocalDate.parse(entity.nextDueDate)
            var lastPostedPeriod = entity.lastPostedPeriod
            var safety = 0
            while (!currentDue.isAfter(today) && safety < 12) {
                safety++
                val periodKey = RecurringDateCalculator.periodKey(currentDue)
                val existingLog = logDao.findByRuleAndPeriod(entity.uid, periodKey)
                if (existingLog != null && (existingLog.status == "POSTED" || existingLog.status == "SKIPPED")) {
                    currentDue = RecurringDateCalculator.advanceNextMonth(currentDue, entity.dayOfMonth)
                    lastPostedPeriod = periodKey
                    continue
                }
                val note = entity.noteTemplate.ifBlank { entity.title }
                val amount = Money(entity.amountMinor)
                val tsMs = currentDue.atTime(LocalTime.of(9, 0))
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val txUid = transactionDao.insert(
                    type = TxType.EXPENSE,
                    amount = amount,
                    date = currentDue,
                    timestampMs = tsMs,
                    categoryUid = entity.categoryUid,
                    accountUid = entity.accountUid,
                    note = note,
                    currencyUid = entity.currencyUid
                )
                logDao.insert(
                    RecurringExecutionLogEntity(
                        ruleUid = entity.uid,
                        periodKey = periodKey,
                        dueDate = currentDue.toString(),
                        txUid = txUid,
                        amountMinor = amount.minorUnits,
                        status = "POSTED",
                        message = "Auto-posted ${entity.ruleType}",
                        executedAtMs = System.currentTimeMillis()
                    )
                )
                postedCount++
                postedMinor += amount.minorUnits
                postedTxUids.add(txUid)
                lastPostedPeriod = periodKey
                currentDue = RecurringDateCalculator.advanceNextMonth(currentDue, entity.dayOfMonth)
            }
            if (lastPostedPeriod != null) {
                ruleDao.advanceSchedule(
                    uid = entity.uid,
                    nextDueDate = currentDue.toString(),
                    periodKey = lastPostedPeriod,
                    nowMs = System.currentTimeMillis()
                )
            }
        }

        prefsRepo.setLastRecurringCheckDate(todayIso)
        RecurringRunResult(
            postedCount = postedCount,
            postedAmount = Money(postedMinor),
            postedTxUids = postedTxUids,
            failedCount = failedCount,
            missingRefRuleTitles = missingRefTitles,
            pendingConfirmations = pendingConfirmations
        )
    }

    suspend fun confirmAndPost(
        item: PendingConfirmationItem,
        adjustedAmount: Money,
        adjustedNote: String
    ): String = withContext(Dispatchers.IO) {
        val tsMs = item.dueDate.atTime(LocalTime.of(9, 0))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val txUid = transactionDao.insert(
            type = TxType.EXPENSE,
            amount = adjustedAmount,
            date = item.dueDate,
            timestampMs = tsMs,
            categoryUid = item.rule.categoryUid,
            accountUid = item.rule.accountUid,
            note = adjustedNote.ifBlank { item.rule.title },
            currencyUid = item.rule.currencyUid
        )
        logDao.insert(
            RecurringExecutionLogEntity(
                ruleUid = item.rule.uid,
                periodKey = item.periodKey,
                dueDate = item.dueDate.toString(),
                txUid = txUid,
                amountMinor = adjustedAmount.minorUnits,
                status = "POSTED",
                message = "Confirmed by user",
                executedAtMs = System.currentTimeMillis()
            )
        )
        val nextDue = RecurringDateCalculator.advanceNextMonth(item.dueDate, item.rule.dayOfMonth)
        ruleDao.advanceSchedule(
            uid = item.rule.uid,
            nextDueDate = nextDue.toString(),
            periodKey = item.periodKey,
            nowMs = System.currentTimeMillis()
        )
        txUid
    }

    suspend fun skipPeriod(item: PendingConfirmationItem) = withContext(Dispatchers.IO) {
        logDao.insert(
            RecurringExecutionLogEntity(
                ruleUid = item.rule.uid,
                periodKey = item.periodKey,
                dueDate = item.dueDate.toString(),
                txUid = null,
                amountMinor = 0L,
                status = "SKIPPED",
                message = "Skipped by user for ${item.periodKey}",
                executedAtMs = System.currentTimeMillis()
            )
        )
        val nextDue = RecurringDateCalculator.advanceNextMonth(item.dueDate, item.rule.dayOfMonth)
        ruleDao.advanceSchedule(
            uid = item.rule.uid,
            nextDueDate = nextDue.toString(),
            periodKey = item.periodKey,
            nowMs = System.currentTimeMillis()
        )
    }

    suspend fun undoPosted(txUids: List<String>) = withContext(Dispatchers.IO) {
        for (uid in txUids) {
            transactionDao.deleteHard(uid)
            logDao.updateStatusByTxUid(uid, "UNDONE", "Undone from snackbar")
        }
    }

    private fun RecurringExecutionLogEntity.toDomain() = RecurringExecutionLog(
        id = id,
        ruleUid = ruleUid,
        periodKey = periodKey,
        dueDate = dueDate,
        txUid = txUid,
        amount = Money(amountMinor),
        status = status,
        message = message,
        executedAtMs = executedAtMs
    )

    private fun RecurringRuleEntity.toDomain() = RecurringRule(
        id = id,
        uid = uid,
        title = title,
        ruleType = RecurringRuleType.fromValue(ruleType),
        amount = Money(amountMinor),
        dayOfMonth = dayOfMonth,
        categoryUid = categoryUid,
        accountUid = accountUid,
        currencyUid = currencyUid,
        noteTemplate = noteTemplate,
        requireConfirmation = requireConfirmation,
        isEnabled = isEnabled,
        startDate = LocalDate.parse(startDate),
        nextDueDate = LocalDate.parse(nextDueDate),
        lastPostedPeriod = lastPostedPeriod,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )

    private fun RecurringRule.toEntity() = RecurringRuleEntity(
        id = id,
        uid = uid.ifBlank { UUID.randomUUID().toString() },
        title = title.trim(),
        ruleType = ruleType.storageValue,
        amountMinor = amount.minorUnits,
        dayOfMonth = dayOfMonth.coerceIn(1, 31),
        categoryUid = categoryUid,
        accountUid = accountUid,
        currencyUid = currencyUid,
        noteTemplate = noteTemplate.trim(),
        requireConfirmation = requireConfirmation,
        isEnabled = isEnabled,
        startDate = startDate.toString(),
        nextDueDate = nextDueDate.toString(),
        lastPostedPeriod = lastPostedPeriod,
        createdAtMs = createdAtMs,
        updatedAtMs = System.currentTimeMillis()
    )
}
