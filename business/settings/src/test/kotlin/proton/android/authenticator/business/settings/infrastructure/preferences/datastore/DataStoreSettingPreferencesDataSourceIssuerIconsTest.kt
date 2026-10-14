/*
 * Copyright (c) 2026 Proton AG
 * This file is part of Proton AG and Proton Authenticator.
 *
 * Proton Authenticator is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Proton Authenticator is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Proton Authenticator.  If not, see <https://www.gnu.org/licenses/>.
 */

package proton.android.authenticator.business.settings.infrastructure.preferences.datastore

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import proton.android.authenticator.business.settings.domain.Settings
import proton.android.authenticator.proto.preferences.settings.SettingsPreferences

private class FakeSettingsPreferencesDataStore(
    initial: SettingsPreferences = SettingsPreferences.getDefaultInstance()
) : DataStore<SettingsPreferences> {

    private val state = MutableStateFlow(initial)

    override val data: Flow<SettingsPreferences> = state

    override suspend fun updateData(
        transform: suspend (t: SettingsPreferences) -> SettingsPreferences
    ): SettingsPreferences {
        state.value = transform(state.value)
        return state.value
    }
}

internal class DataStoreSettingPreferencesDataSourceIssuerIconsTest {

    @Test
    fun `issuer icons are enabled when the preference was never stored`() = runTest {
        val dataSource = DataStoreSettingPreferencesDataSource(FakeSettingsPreferencesDataStore())

        val settings = dataSource.observe().first()

        assertEquals(true, settings.areIssuerIconsEnabled)
    }

    @Test
    fun `issuer icons are enabled when the stored preference is explicitly enabled`() = runTest {
        val preferences = SettingsPreferences.newBuilder()
            .setIsIssuerIconsDisabled(false)
            .build()
        val dataSource = DataStoreSettingPreferencesDataSource(FakeSettingsPreferencesDataStore(preferences))

        val settings = dataSource.observe().first()

        assertEquals(true, settings.areIssuerIconsEnabled)
    }

    @Test
    fun `issuer icons are disabled when the stored preference is disabled`() = runTest {
        val preferences = SettingsPreferences.newBuilder()
            .setIsIssuerIconsDisabled(true)
            .build()
        val dataSource = DataStoreSettingPreferencesDataSource(FakeSettingsPreferencesDataStore(preferences))

        val settings = dataSource.observe().first()

        assertEquals(false, settings.areIssuerIconsEnabled)
    }

    @Test
    fun `disabling issuer icons is persisted across observations`() = runTest {
        val dataStore = FakeSettingsPreferencesDataStore()
        val dataSource = DataStoreSettingPreferencesDataSource(dataStore)

        dataSource.update(Settings.Default.copy(areIssuerIconsEnabled = false, installationTime = INSTALLATION_TIME))

        val settings = dataSource.observe().first()
        assertEquals(false, settings.areIssuerIconsEnabled)
        assertEquals(true, dataStore.data.first().isIssuerIconsDisabled)
    }

    @Test
    fun `enabling issuer icons again is persisted across observations`() = runTest {
        val dataStore = FakeSettingsPreferencesDataStore()
        val dataSource = DataStoreSettingPreferencesDataSource(dataStore)

        dataSource.update(Settings.Default.copy(areIssuerIconsEnabled = false, installationTime = INSTALLATION_TIME))
        dataSource.update(Settings.Default.copy(areIssuerIconsEnabled = true, installationTime = INSTALLATION_TIME))

        val settings = dataSource.observe().first()
        assertEquals(true, settings.areIssuerIconsEnabled)
        assertEquals(false, dataStore.data.first().isIssuerIconsDisabled)
    }

    private companion object {

        const val INSTALLATION_TIME = 1_750_000_000_000L

    }
}
