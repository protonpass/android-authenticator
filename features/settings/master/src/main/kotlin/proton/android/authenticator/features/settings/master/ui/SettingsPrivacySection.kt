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

package proton.android.authenticator.features.settings.master.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import proton.android.authenticator.features.settings.master.R
import proton.android.authenticator.features.settings.master.presentation.SettingsMasterSettingsModel
import proton.android.authenticator.shared.ui.domain.components.rows.ToggleRow
import proton.android.authenticator.shared.ui.domain.models.UiText

@Composable
internal fun SettingsPrivacySection(
    settingsModel: SettingsMasterSettingsModel,
    onIssuerIconsChange: (SettingsMasterSettingsModel, Boolean) -> Unit
) {
    SettingsSection(
        title = stringResource(id = R.string.settings_privacy_section),
        contents = listOf(
            {
                ToggleRow(
                    titleText = UiText.Resource(id = R.string.settings_privacy_title_web_icons),
                    isChecked = settingsModel.areIssuerIconsEnabled,
                    onCheckedChange = { areIssuerIconsEnabled ->
                        onIssuerIconsChange(settingsModel, areIssuerIconsEnabled)
                    }
                )
            }
        )
    )
}
