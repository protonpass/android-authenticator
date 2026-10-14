/*
 * Copyright (c) 2025 Proton AG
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

package proton.android.authenticator.business.settings.domain

data class Settings(
    val isSyncEnabled: Boolean,
    val appLockType: SettingsAppLockType,
    val isHideCodesEnabled: Boolean,
    val isScreenshotsAllowed: Boolean,
    val digitType: SettingsDigitType,
    val sortingType: SettingsSortingType,
    val searchBarType: SettingsSearchBarType,
    val themeType: SettingsThemeType,
    val isCodeChangeAnimationEnabled: Boolean,
    val isPassBannerDismissed: Boolean,
    val isUndecryptableEntriesWarningDismissed: Boolean,
    val hasUndecryptableEntries: Boolean,
    val areIssuerIconsEnabled: Boolean,
    val isFirstRun: Boolean,
    val installationTime: Long?
) {

    companion object {

        val Default = Settings(
            isSyncEnabled = false,
            appLockType = SettingsAppLockType.None,
            isHideCodesEnabled = false,
            isScreenshotsAllowed = false,
            themeType = SettingsThemeType.System,
            searchBarType = SettingsSearchBarType.Bottom,
            digitType = SettingsDigitType.Plain,
            sortingType = SettingsSortingType.Manual,
            isCodeChangeAnimationEnabled = false,
            isPassBannerDismissed = false,
            isUndecryptableEntriesWarningDismissed = false,
            hasUndecryptableEntries = false,
            areIssuerIconsEnabled = true,
            isFirstRun = true,
            installationTime = null
        )

    }

}
