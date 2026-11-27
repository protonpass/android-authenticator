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

package proton.android.authenticator.platform.buildlogic.plugins

import org.gradle.api.Project
import proton.android.authenticator.platform.buildlogic.domain.platform.dependencies.PlatformDependencyBundle
import proton.android.authenticator.platform.buildlogic.domain.platform.dependencies.PlatformDependencyConfigurationName
import proton.android.authenticator.platform.buildlogic.domain.platform.dependencies.PlatformDependencyModule
import proton.android.authenticator.platform.buildlogic.domain.platform.dependencies.PlatformDependencyPlatform
import proton.android.authenticator.platform.buildlogic.domain.platform.plugins.PlatformPlugin
import proton.android.authenticator.platform.buildlogic.domain.plugins.LibraryConventionPlugin

internal class FeatureLibraryConventionPlugin : LibraryConventionPlugin() {

    override fun apply(project: Project) = with(project) {
        applyPlugin(PlatformPlugin.AndroidLibrary)
        applyPlugin(PlatformPlugin.DaggerHilt)
        applyPlugin(PlatformPlugin.KotlinAndroid)
        applyPlugin(PlatformPlugin.KotlinCompose)
        applyPlugin(PlatformPlugin.Ksp)

        configureAndroidEnvironment()
        configureKotlinOptions()

        addPlatformDependency(
            platform = PlatformDependencyPlatform.ComposeBom,
            configurationName = PlatformDependencyConfigurationName.Implementation,
        )

        addBundleDependency(
            bundle = PlatformDependencyBundle.FeatureLibraryImplementation,
            configurationName = PlatformDependencyConfigurationName.Implementation,
        )

        addBundleDependency(
            bundle = PlatformDependencyBundle.FeatureLibraryDebugImplementation,
            configurationName = PlatformDependencyConfigurationName.DebugImplementation,
        )

        addBundleDependency(
            bundle = PlatformDependencyBundle.FeatureLibraryKsp,
            configurationName = PlatformDependencyConfigurationName.Ksp,
        )

        addBundleDependency(
            bundle = PlatformDependencyBundle.FeatureLibraryKspDebug,
            configurationName = PlatformDependencyConfigurationName.KspDebug,
        )

        addModuleDependency(
            module = PlatformDependencyModule.FeaturesShared,
            configurationName = PlatformDependencyConfigurationName.Implementation,
        )

        addModuleDependency(
            module = PlatformDependencyModule.SharedCommon,
            configurationName = PlatformDependencyConfigurationName.Implementation,
        )

        addModuleDependency(
            module = PlatformDependencyModule.SharedUi,
            configurationName = PlatformDependencyConfigurationName.Implementation,
        )
    }

}