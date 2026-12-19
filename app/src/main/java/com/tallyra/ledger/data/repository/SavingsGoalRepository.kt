package com.tallyra.ledger.data.repository

import com.tallyra.ledger.data.local.SavingsGoalDao
import com.tallyra.ledger.data.local.SavingsGoalEntity
import com.tallyra.ledger.domain.model.GoalFrequency
import com.tallyra.ledger.domain.model.LedgerTransaction
import com.tallyra.ledger.domain.model.Money
import com.tallyra.ledger.domain.model.SavingsGoal
import com.tallyra.ledger.domain.model.SavingsGoalType
import com.tallyra.ledger.domain.util.GoalProgressStatus
import com.tallyra.ledger.domain.util.SavingsGoalCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

class SavingsGoalRepository(
    private val dao: SavingsGoalDao
) {
    fun observeGoals(): Flow<List<SavingsGoal>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getGoals(): List<SavingsGoal> = withContext(Dispatchers.IO) {
        dao.getAll().map { it.toDomain() }
    }

    suspend fun saveGoal(goal: SavingsGoal): SavingsGoal = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val uid = goal.uid.ifBlank { UUID.randomUUID().toString() }
        val existing = dao.getByUid(uid)
        val entity = SavingsGoalEntity(
            id = existing?.id ?: goal.id,
            uid = uid,
            name = goal.name.trim(),
            goalType = goal.goalType.name,
            emoji = goal.emoji.ifBlank { goal.goalType.defaultEmoji },
            targetMinor = goal.target.minorUnits,
            initialSavedMinor = goal.initialSaved.minorUnits,
            contributionMinor = goal.contribution.minorUnits,
            frequency = goal.frequency.name,
            annualRatePct = goal.annualRatePct,
            isCompound = goal.isCompound,
            linkedCategoryUid = goal.linkedCategoryUid?.takeIf { it.isNotBlank() },
            linkedAccountUid = goal.linkedAccountUid?.takeIf { it.isNotBlank() },
            startDate = goal.startDate.toString(),
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )
        val newId = dao.upsert(entity)
        entity.copy(id = newId).toDomain()
    }

    suspend fun deleteGoal(uid: String) = withContext(Dispatchers.IO) {
        dao.deleteByUid(uid)
    }

    companion object {
        fun computeProgress(
            goal: SavingsGoal,
            allTransactions: List<LedgerTransaction>,
            activeCategoryUids: Set<String>
        ): GoalProgressStatus {
            val projection = SavingsGoalCalculator.calculate(goal)
            val linkedCat = goal.linkedCategoryUid?.takeIf { it.isNotBlank() }
            val linkedAcc = goal.linkedAccountUid?.takeIf { it.isNotBlank() }
            val isCatMissing = linkedCat != null && linkedCat !in activeCategoryUids

            val matching = if (linkedCat == null && linkedAcc == null) {
                emptyList()
            } else {
                allTransactions.filter { tx ->
                    !tx.date.isBefore(goal.startDate) &&
                        (linkedCat == null || tx.categoryUid == linkedCat || tx.parentCategoryUid == linkedCat) &&
                        (linkedAcc == null || tx.accountUid == linkedAcc || tx.toAccountUid == linkedAcc)
                }
            }

            val completedDues = matching.size
            val pendingDues = if (projection.totalContributions > 0) {
                (projection.totalContributions - completedDues).coerceAtLeast(0)
            } else {
                0
            }
            val actualContributed = Money(matching.sumOf { it.amount.minorUnits })
            val totalSaved = goal.initialSaved + actualContributed
            val progressFraction = if (goal.target.minorUnits > 0L) {
                (totalSaved.minorUnits.toFloat() / goal.target.minorUnits.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            return GoalProgressStatus(
                projection = projection,
                completedDues = completedDues,
                pendingDues = pendingDues,
                actualContributed = actualContributed,
                progressFraction = progressFraction,
                isLinkedCategoryMissing = isCatMissing
            )
        }
    }
}

private fun SavingsGoalEntity.toDomain(): SavingsGoal = SavingsGoal(
    id = id,
    uid = uid,
    name = name,
    goalType = SavingsGoalType.fromStorage(goalType),
    emoji = emoji,
    target = Money(targetMinor),
    initialSaved = Money(initialSavedMinor),
    contribution = Money(contributionMinor),
    frequency = GoalFrequency.fromStorage(frequency),
    annualRatePct = annualRatePct,
    isCompound = isCompound,
    linkedCategoryUid = linkedCategoryUid,
    linkedAccountUid = linkedAccountUid,
    startDate = runCatching { LocalDate.parse(startDate) }.getOrDefault(LocalDate.now()),
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs
)
