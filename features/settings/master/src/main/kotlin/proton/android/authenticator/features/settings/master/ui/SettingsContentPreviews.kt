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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import proton.android.authenticator.features.settings.master.presentation.SettingsMasterPreviewProvider
import proton.android.authenticator.shared.ui.domain.theme.ThemePreviewContainer
import proton.android.authenticator.shared.ui.domain.theme.ThemePreviewProvider

@Preview
@Composable
fun SettingsPrivacyWebIconsOnPreview(@PreviewParameter(ThemePreviewProvider::class) isDark: Boolean) {
    ThemePreviewContainer(isDark = isDark) {
        SettingsPrivacySection(
            settingsModel = SettingsMasterPreviewProvider
                .createState(areIssuerIconsEnabled = true)
                .settingsModel,
            onIssuerIconsChange = { _, _ -> }
        )
    }
}

@Preview
@Composable
fun SettingsPrivacyWebIconsOffPreview(@PreviewParameter(ThemePreviewProvider::class) isDark: Boolean) {
    ThemePreviewContainer(isDark = isDark) {
        SettingsPrivacySection(
            settingsModel = SettingsMasterPreviewProvider
                .createState(areIssuerIconsEnabled = false)
                .settingsModel,
            onIssuerIconsChange = { _, _ -> }
        )
    }
}
