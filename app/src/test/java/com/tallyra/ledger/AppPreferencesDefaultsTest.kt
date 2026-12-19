package com.tallyra.ledger

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.tallyra.ledger.data.prefs.UserPreferencesRepository
import com.tallyra.ledger.domain.model.AppColorPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AppPreferencesDefaultsTest {

    @Test
    fun `defaults set forecast OFF and palette EMERALD and persist updates`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val file = File(context.cacheDir, "prefs_test_${System.nanoTime()}.preferences_pb")
        val dsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val ds = PreferenceDataStoreFactory.create(
                scope = dsScope,
                produceFile = { file }
            )
            val repo = UserPreferencesRepository(ds)

            val initial = repo.current()
            assertFalse(initial.expenseForecastEnabled)
            assertEquals(30, initial.expenseForecastMinTx)
            assertFalse(initial.expenseForecastHighConfOnly)
            assertEquals(AppColorPalette.EMERALD, initial.colorPalette)

            repo.setExpenseForecastEnabled(true)
            repo.setExpenseForecastMinTx(20)
            repo.setExpenseForecastHighConfOnly(true)
            repo.setColorPalette(AppColorPalette.OCEAN)

            val updated = repo.current()
            assertTrue(updated.expenseForecastEnabled)
            assertEquals(20, updated.expenseForecastMinTx)
            assertTrue(updated.expenseForecastHighConfOnly)
            assertEquals(AppColorPalette.OCEAN, updated.colorPalette)
        } finally {
            dsScope.cancel()
            file.delete()
        }
    }
}
