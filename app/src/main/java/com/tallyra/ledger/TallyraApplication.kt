package com.tallyra.ledger

import android.app.Application
import android.content.Context
import com.tallyra.ledger.data.legacy.*
import com.tallyra.ledger.data.local.LocalFeaturesDatabase
import com.tallyra.ledger.data.prefs.UserPreferencesRepository
import com.tallyra.ledger.data.repository.BackupRestoreUseCase
import com.tallyra.ledger.data.repository.LedgerRepository
import com.tallyra.ledger.data.repository.SavingsGoalRepository
import com.tallyra.ledger.domain.model.PendingConfirmationItem
import com.tallyra.ledger.domain.model.RecurringRunResult
import com.tallyra.ledger.domain.usecase.EvaluateRecurringRulesUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val legacyDb = LegacyLedgerDb(appContext)
    val localDb = LocalFeaturesDatabase.create(appContext)
    val prefsRepo = UserPreferencesRepository(appContext)

    val transactionDao = TransactionDao(legacyDb)
    val categoryDao = CategoryDao(legacyDb)
    val accountDao = AccountDao(legacyDb)
    val configDao = ConfigDao(legacyDb)
    val memoDao = MemoDao(legacyDb)
    val budgetDao = BudgetDao(legacyDb)
    val tagDao = TagDao(legacyDb)
    val favoriteDao = FavoriteDao(legacyDb)
    val repeatDao = RepeatDao(legacyDb)
    val photoDao = PhotoDao(legacyDb)

    val ledgerRepo = LedgerRepository(
        legacyDb = legacyDb,
        transactionDao = transactionDao,
        categoryDao = categoryDao,
        accountDao = accountDao,
        configDao = configDao,
        memoDao = memoDao,
        budgetDao = budgetDao,
        tagDao = tagDao,
        favoriteDao = favoriteDao,
        repeatDao = repeatDao,
        photoDao = photoDao,
        forecastDao = localDb.categoryExpenseForecastDao(),
        transactionImageDao = localDb.transactionImageDao(),
        recurringRuleDao = localDb.recurringRuleDao()
    )

    val savingsGoalRepo = SavingsGoalRepository(localDb.savingsGoalDao())

    val backupRestoreUseCase = BackupRestoreUseCase(appContext, legacyDb)

    val recurringUseCase = EvaluateRecurringRulesUseCase(
        ruleDao = localDb.recurringRuleDao(),
        logDao = localDb.recurringExecutionLogDao(),
        transactionDao = transactionDao,
        categoryDao = categoryDao,
        accountDao = accountDao,
        prefsRepo = prefsRepo
    )

    private val _lastRecurringResult = MutableStateFlow<RecurringRunResult?>(null)
    val lastRecurringResult: StateFlow<RecurringRunResult?> = _lastRecurringResult.asStateFlow()

    private val _pendingConfirmations = MutableStateFlow<List<PendingConfirmationItem>>(emptyList())
    val pendingConfirmations: StateFlow<List<PendingConfirmationItem>> = _pendingConfirmations.asStateFlow()

    fun runForegroundRecurringCheck(forceIgnoreCadence: Boolean = false) {
        appScope.launch {
            runCatching {
                val result = recurringUseCase.evaluateDue(forceIgnoreCadence = forceIgnoreCadence)
                if (result.postedCount > 0 || result.failedCount > 0) {
                    _lastRecurringResult.value = result
                }
                if (result.pendingConfirmations.isNotEmpty() || forceIgnoreCadence) {
                    _pendingConfirmations.value = result.pendingConfirmations
                }
            }
        }
    }

    fun clearRecurringBanner() {
        _lastRecurringResult.value = null
    }

    fun removePendingConfirmation(ruleUid: String) {
        _pendingConfirmations.value = _pendingConfirmations.value.filterNot { it.rule.uid == ruleUid }
    }
}

class TallyraApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
