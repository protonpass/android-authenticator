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

package proton.android.authenticator.app.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.work.Configuration
import androidx.work.WorkManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.components.SingletonComponent
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import proton.android.authenticator.business.biometrics.application.authentication.AuthenticateBiometricCommand
import proton.android.authenticator.business.biometrics.application.authentication.AuthenticateBiometricReason
import proton.android.authenticator.features.shared.usecases.biometrics.AuthenticateBiometricUseCase
import proton.android.authenticator.features.unlock.master.ui.UnlockMasterScreen
import proton.android.authenticator.shared.common.domain.answers.Answer
import proton.android.authenticator.shared.common.domain.answers.AnswerReason
import proton.android.authenticator.shared.common.domain.infrastructure.commands.Command
import proton.android.authenticator.shared.common.domain.infrastructure.commands.CommandBus
import proton.android.authenticator.shared.ui.domain.theme.Theme
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Singleton

@HiltAndroidTest
internal class UnlockBiometricPromptTest {

    private val hiltRule = HiltAndroidRule(this)

    private val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(hiltRule).around(composeRule)

    @Before
    fun setUp() {
        hiltRule.inject()

        // HiltTestApplication is not a Configuration.Provider and the app disables the auto initializer
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(composeRule.activity.applicationContext, Configuration.Builder().build())
        }

        CountingCommandBus.promptRequests.set(0)
    }

    // The overlay stays composed across a screen off while the app is in the foreground, so a
    // composition-bound request would prompt only once and the user would be left on a locked
    // screen without a prompt after the next unlock.
    @Test
    fun requestsThePromptOnceForEachResume() {
        composeRule.setContent {
            Theme(isDarkTheme = false) {
                UnlockMasterScreen(onUnlockClosed = {}, onUnlockSucceeded = {})
            }
        }
        awaitPromptRequests(expected = 1)

        repeat(times = 2) { cycle ->
            moveActivityTo(Lifecycle.State.CREATED)
            moveActivityTo(Lifecycle.State.RESUMED)

            awaitPromptRequests(expected = 2 + cycle)
        }

        // Stays at one request per resume, no repeats while the screen remains resumed
        composeRule.waitForIdle()
        assertEquals(3, CountingCommandBus.promptRequests.get())
    }

    // ActivityScenario cannot stop the activity without another activity covering this one, which
    // is what a screen off does to the app, so the activity lifecycle is moved directly.
    private fun moveActivityTo(state: Lifecycle.State) {
        composeRule.runOnUiThread {
            (composeRule.activity.lifecycle as LifecycleRegistry).currentState = state
        }
        composeRule.waitForIdle()
    }

    private fun awaitPromptRequests(expected: Int) {
        composeRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
            CountingCommandBus.promptRequests.get() >= expected
        }
        assertEquals(expected, CountingCommandBus.promptRequests.get())
    }

    // Showing a real BiometricPrompt would need a FragmentActivity and a human, so the request is
    // counted at the command bus and answered as cancelled.
    private object CountingCommandBus : CommandBus {

        val promptRequests = AtomicInteger()

        @Suppress("UNCHECKED_CAST")
        override suspend fun <T, A : AnswerReason> dispatch(command: Command): Answer<T, A> {
            if (command is AuthenticateBiometricCommand) {
                promptRequests.incrementAndGet()
            }

            return Answer.Failure<Unit, AuthenticateBiometricReason>(AuthenticateBiometricReason.Canceled) as Answer<T, A>
        }

    }

    // AuthenticateBiometricUseCase is @Inject-constructed, so an explicit binding overrides it
    // without having to replace the internal modules that bind the real command bus.
    @[Module InstallIn(SingletonComponent::class)]
    internal object CountingCommandBusModule {

        @[Provides Singleton]
        fun provideAuthenticateBiometricUseCase(): AuthenticateBiometricUseCase =
            AuthenticateBiometricUseCase(commandBus = CountingCommandBus)

    }

    private companion object {

        private const val TIMEOUT_MILLIS = 5_000L

    }

}
