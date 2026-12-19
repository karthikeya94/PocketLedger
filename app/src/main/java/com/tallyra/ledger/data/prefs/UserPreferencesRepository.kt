package com.tallyra.ledger.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.tallyra.ledger.domain.model.AppColorPalette
import com.tallyra.ledger.domain.model.DigitGrouping
import com.tallyra.ledger.domain.model.RecurringCheckCadence
import com.tallyra.ledger.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.tallyraPrefs: DataStore<Preferences> by preferencesDataStore(name = "tallyra_prefs")

data class AppPreferences(
    val privacyMaskEnabled: Boolean = false,
    val recurringCheckCadence: RecurringCheckCadence = RecurringCheckCadence.EVERY_OPEN,
    val lastRecurringCheckDate: String? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val digitGrouping: DigitGrouping = DigitGrouping.INDIAN,
    val colorPalette: AppColorPalette = AppColorPalette.EMERALD,
    val expenseForecastEnabled: Boolean = false,
    val expenseForecastMinTx: Int = 30,
    val expenseForecastHighConfOnly: Boolean = false
)

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.tallyraPrefs)

    val preferences: Flow<AppPreferences> = dataStore.data.map { prefs ->
        AppPreferences(
            privacyMaskEnabled = prefs[KEY_PRIVACY_MASK] ?: false,
            recurringCheckCadence = runCatching {
                RecurringCheckCadence.valueOf(prefs[KEY_RECURRING_CADENCE] ?: RecurringCheckCadence.EVERY_OPEN.name)
            }.getOrDefault(RecurringCheckCadence.EVERY_OPEN),
            lastRecurringCheckDate = prefs[KEY_LAST_RECURRING_DATE],
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            digitGrouping = runCatching {
                DigitGrouping.valueOf(prefs[KEY_DIGIT_GROUPING] ?: DigitGrouping.INDIAN.name)
            }.getOrDefault(DigitGrouping.INDIAN),
            colorPalette = runCatching {
                AppColorPalette.valueOf(prefs[KEY_COLOR_PALETTE] ?: AppColorPalette.EMERALD.name)
            }.getOrDefault(AppColorPalette.EMERALD),
            expenseForecastEnabled = prefs[KEY_EXPENSE_FORECAST_ENABLED] ?: false,
            expenseForecastMinTx = prefs[KEY_EXPENSE_FORECAST_MIN_TX] ?: 30,
            expenseForecastHighConfOnly = prefs[KEY_EXPENSE_FORECAST_HIGH_CONF_ONLY] ?: false
        )
    }

    suspend fun current(): AppPreferences = preferences.first()

    suspend fun togglePrivacyMask() {
        dataStore.edit { prefs ->
            prefs[KEY_PRIVACY_MASK] = !(prefs[KEY_PRIVACY_MASK] ?: false)
        }
    }

    suspend fun setPrivacyMask(enabled: Boolean) {
        dataStore.edit { it[KEY_PRIVACY_MASK] = enabled }
    }

    suspend fun setRecurringCheckCadence(cadence: RecurringCheckCadence) {
        dataStore.edit { it[KEY_RECURRING_CADENCE] = cadence.name }
    }

    suspend fun setLastRecurringCheckDate(isoDate: String) {
        dataStore.edit { it[KEY_LAST_RECURRING_DATE] = isoDate }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDigitGrouping(grouping: DigitGrouping) {
        dataStore.edit { it[KEY_DIGIT_GROUPING] = grouping.name }
    }

    suspend fun setColorPalette(palette: AppColorPalette) {
        dataStore.edit { it[KEY_COLOR_PALETTE] = palette.name }
    }

    suspend fun setExpenseForecastEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_EXPENSE_FORECAST_ENABLED] = enabled }
    }

    suspend fun setExpenseForecastMinTx(minTx: Int) {
        dataStore.edit { it[KEY_EXPENSE_FORECAST_MIN_TX] = minTx.coerceAtLeast(1) }
    }

    suspend fun setExpenseForecastHighConfOnly(enabled: Boolean) {
        dataStore.edit { it[KEY_EXPENSE_FORECAST_HIGH_CONF_ONLY] = enabled }
    }

    companion object {
        val KEY_PRIVACY_MASK = booleanPreferencesKey("privacy_mask_enabled")
        val KEY_RECURRING_CADENCE = stringPreferencesKey("recurring_check_cadence")
        val KEY_LAST_RECURRING_DATE = stringPreferencesKey("last_recurring_check_date")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DIGIT_GROUPING = stringPreferencesKey("digit_grouping")
        val KEY_COLOR_PALETTE = stringPreferencesKey("color_palette")
        val KEY_EXPENSE_FORECAST_ENABLED = booleanPreferencesKey("expense_forecast_enabled")
        val KEY_EXPENSE_FORECAST_MIN_TX = intPreferencesKey("expense_forecast_min_tx")
        val KEY_EXPENSE_FORECAST_HIGH_CONF_ONLY = booleanPreferencesKey("expense_forecast_high_conf_only")
    }
}
