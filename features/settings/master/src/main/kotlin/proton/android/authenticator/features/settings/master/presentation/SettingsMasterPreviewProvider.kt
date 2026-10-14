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

package proton.android.authenticator.features.settings.master.presentation

import me.proton.core.account.domain.entity.AccountType
import me.proton.core.auth.presentation.DefaultHelpOptionHandler
import me.proton.core.auth.presentation.HelpOptionHandler
import me.proton.core.domain.entity.AppStore
import me.proton.core.domain.entity.Product
import proton.android.authenticator.business.settings.domain.Settings
import proton.android.authenticator.business.users.domain.User
import proton.android.authenticator.shared.common.domain.builds.BuildFlavor
import proton.android.authenticator.shared.common.domain.configs.AppConfig

internal object SettingsMasterPreviewProvider {

    private val fakeAppConfig = object : AppConfig {

        override val accountType: AccountType = AccountType.External

        override val applicationId: String = "proton.android.authenticator"

        override val appStore: AppStore = AppStore.GooglePlay

        override val buildFlavor: BuildFlavor = BuildFlavor.PlayProd

        override val isDebug: Boolean = false

        override val product: Product = Product.Authenticator

        override val versionName: String = "1.3.11"

        override val helpOptionHandler: HelpOptionHandler = DefaultHelpOptionHandler()

        override val productOnlyPaidPlans: Boolean = false

        override val supportSignupPaidPlans: Boolean = false

        override val supportUpgradePaidPlans: Boolean = true

    }

    private val fakeConfigModel = SettingsMasterConfigModel(
        appVersionName = "1.3.11",
        buildFlavor = BuildFlavor.PlayProd,
        canExportEntries = true,
        anonymousData = null
    )

    private val fakeUser = User(
        id = "preview-user-id",
        email = "preview@proton.me",
        username = null
    )

    fun createState(areIssuerIconsEnabled: Boolean): SettingsMasterState.Ready = SettingsMasterState.Ready(
        event = SettingsMasterEvent.Idle,
        configModel = fakeConfigModel,
        settings = Settings.Default.copy(
            areIssuerIconsEnabled = areIssuerIconsEnabled,
            isFirstRun = false
        ),
        uninstalledProtonApps = emptyList(),
        user = fakeUser,
        appConfig = fakeAppConfig
    )

}
