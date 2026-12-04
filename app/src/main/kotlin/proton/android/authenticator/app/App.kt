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

package proton.android.authenticator.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.startup.AppInitializer
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.launch
import proton.android.authenticator.app.initializers.AccountCoreInitializer
import proton.android.authenticator.app.initializers.AccountStateHandlerInitializer
import proton.android.authenticator.app.initializers.BackupPeriodicWorkInitializer
import proton.android.authenticator.app.initializers.DefaultNightModeInitializer
import proton.android.authenticator.app.initializers.FeatureFlagInitializer
import proton.android.authenticator.app.initializers.KeyWorkInitializer
import proton.android.authenticator.app.initializers.SessionExpiredWorkInitializer
import proton.android.authenticator.app.initializers.SyncPeriodicWorkInitializer
import proton.android.authenticator.app.initializers.SyncWorkInitializer
import proton.android.authenticator.app.logging.AuthenticatorExceptionHandler
import proton.android.authenticator.business.applock.domain.AuthOverrideState
import proton.android.authenticator.business.shared.telemetry.AuthenticatorTelemetryEvent
import proton.android.authenticator.business.shared.telemetry.AuthenticatorTelemetryManager
import proton.android.authenticator.features.shared.usecases.applock.UpdateAppLockStateUseCase
import proton.android.authenticator.initializers.LoggerInitializer
import proton.android.authenticator.initializers.SentryInitializer
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
internal class App : Application(), Configuration.Provider, ImageLoaderFactory {

    @Inject
    internal lateinit var hiltWorkerFactory: HiltWorkerFactory

    @Inject
    internal lateinit var imageLoader: Provider<ImageLoader>

    @Inject
    internal lateinit var updateAppLockStateUseCase: UpdateAppLockStateUseCase

    @Inject
    internal lateinit var authOverrideState: AuthOverrideState

    @Inject
    internal lateinit var telemetryManager: AuthenticatorTelemetryManager

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(hiltWorkerFactory)
            .build()

    override fun newImageLoader(): ImageLoader = imageLoader.get()

    override fun onCreate() {
        super.onCreate()

        initUncaughtExceptionHandler()
        initAppLockObserver()

        initInitializerComponents()
    }

    private fun initUncaughtExceptionHandler() {
        val currentHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(
            AuthenticatorExceptionHandler(currentHandler)
        )
    }

    private fun initAppLockObserver() {
        val appLockArmer = AppLockArmer(updateAppLockStateUseCase, authOverrideState)

        AppLifecycleObserver(
            onForeground = {
                ProcessLifecycleOwner.get().lifecycleScope.launch {
                    appLockArmer.onProcessStarted()
                    // spec: open_app counts both cold launches and background returns
                    telemetryManager.sendEvent(AuthenticatorTelemetryEvent.OpenApp)
                }
            },
            onBackground = {
                ProcessLifecycleOwner.get().lifecycleScope.launch {
                    appLockArmer.onProcessStopped()
                }
            }
        ).also { observer ->
            ProcessLifecycleOwner.get().lifecycle.addObserver(observer)
        }

        // A lock/unlock cycle shorter than the process stop delay emits no lifecycle events
        registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    ProcessLifecycleOwner.get().lifecycleScope.launch {
                        appLockArmer.onScreenOff()
                    }
                }
            },
            IntentFilter(Intent.ACTION_SCREEN_OFF)
        )
    }

    private fun initInitializerComponents() {
        with(AppInitializer.getInstance(applicationContext)) {
            initializeComponent(AccountCoreInitializer::class.java)
            initializeComponent(AccountStateHandlerInitializer::class.java)
            initializeComponent(BackupPeriodicWorkInitializer::class.java)
            initializeComponent(DefaultNightModeInitializer::class.java)
            initializeComponent(FeatureFlagInitializer::class.java)
            initializeComponent(KeyWorkInitializer::class.java)
            initializeComponent(LoggerInitializer::class.java)
            initializeComponent(SentryInitializer::class.java)
            initializeComponent(SessionExpiredWorkInitializer::class.java)
            initializeComponent(SyncPeriodicWorkInitializer::class.java)
            initializeComponent(SyncWorkInitializer::class.java)
        }
    }

}
