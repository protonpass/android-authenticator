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
package proton.android.authenticator.initializers

import android.content.Context
import androidx.startup.Initializer
import io.sentry.android.core.SentryAndroid
import proton.android.authenticator.BuildConfig
import proton.android.authenticator.common.BuildFlavor
import proton.android.authenticator.common.BuildFlavor.Companion.toValue
import proton.android.authenticator.shared.common.logs.PrivacySanitizer

internal class SentryInitializer : Initializer<Unit> {

    override fun create(context: Context) {
        if (BuildConfig.DEBUG) return

        if (BuildConfig.SENTRY_DSN.isNullOrBlank()) return

        SentryAndroid.init(context) { options ->
            options.isDebug = BuildConfig.DEBUG
            options.dsn = BuildConfig.SENTRY_DSN
            options.release = BuildConfig.VERSION_NAME
            options.environment = BuildFlavor.from(BuildConfig.FLAVOR).toValue()
            options.isAttachAnrThreadDump = true
            // Log breadcrumbs are dropped; any other free-form text is redacted, not removed
            options.setBeforeBreadcrumb { breadcrumb, _ ->
                breadcrumb
                    .takeUnless { it.category?.lowercase() in LOG_BREADCRUMB_CATEGORIES }
                    ?.apply { message = message?.let(PrivacySanitizer::sanitize) }
            }
            options.setBeforeSend { event, _ ->
                event.apply {
                    message?.let { eventMessage ->
                        eventMessage.message = eventMessage.message?.let(PrivacySanitizer::sanitize)
                        eventMessage.formatted = eventMessage.formatted?.let(PrivacySanitizer::sanitize)
                        eventMessage.params = eventMessage.params?.map(PrivacySanitizer::sanitize)
                    }
                    exceptions?.forEach { exception ->
                        exception.value = exception.value?.let(PrivacySanitizer::sanitize)
                    }
                    breadcrumbs?.forEach { breadcrumb ->
                        breadcrumb.message = breadcrumb.message?.let(PrivacySanitizer::sanitize)
                    }
                }
            }
        }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()

    private companion object {

        private val LOG_BREADCRUMB_CATEGORIES = setOf("logcat", "console", "timber")

    }

}
