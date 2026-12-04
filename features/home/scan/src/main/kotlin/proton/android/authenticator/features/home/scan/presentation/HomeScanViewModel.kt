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

package proton.android.authenticator.features.home.scan.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import proton.android.authenticator.business.applock.domain.AuthOverrideState
import proton.android.authenticator.business.applock.domain.CameraPermissionRequestState
import proton.android.authenticator.features.home.scan.usecases.CreateEntryUseCase
import proton.android.authenticator.features.home.scan.usecases.ScanEntryQrUseCase
import proton.android.authenticator.features.shared.usecases.applock.ObserveIsAppLockedUseCase
import proton.android.authenticator.shared.common.domain.scanners.QrScanResult
import proton.android.authenticator.shared.common.logs.AuthenticatorLogger
import javax.inject.Inject

@HiltViewModel
internal class HomeScanViewModel @Inject constructor(
    private val createEntryUseCase: CreateEntryUseCase,
    private val scanEntryQrUseCase: ScanEntryQrUseCase,
    private val authOverrideState: AuthOverrideState,
    private val cameraPermissionRequestState: CameraPermissionRequestState,
    observeIsAppLockedUseCase: ObserveIsAppLockedUseCase
) : ViewModel() {

    private val hasCameraPermissionFlow = MutableStateFlow<Boolean?>(value = null)

    private val isAppLockedFlow: StateFlow<Boolean> = observeIsAppLockedUseCase().stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )

    private val eventFlow = MutableStateFlow<HomeScanEvent>(value = HomeScanEvent.Idle)

    internal val stateFlow: StateFlow<HomeScanState> = combine(
        hasCameraPermissionFlow,
        eventFlow,
        isAppLockedFlow
    ) { hasCameraPermission, event, isAppLocked ->
        HomeScanState(
            hasCameraPermission = hasCameraPermission,
            event = event,
            isAppLocked = isAppLocked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeScanState.Initial
    )

    internal fun onConsumeEvent(event: HomeScanEvent) {
        eventFlow.compareAndSet(expect = event, update = HomeScanEvent.Idle)
    }

    internal fun onCameraPermissionRequesting() {
        cameraPermissionRequestState.setInFlight(inFlight = true)
    }

    internal fun onCameraPermissionRequested(isGranted: Boolean) {
        cameraPermissionRequestState.setInFlight(inFlight = false)

        if (isAppLockedFlow.value) return

        hasCameraPermissionFlow.update { isGranted }
    }

    internal fun onCameraQrScanned(uri: String) {
        logQrScanAttempt(
            source = SOURCE_CAMERA,
            outcome = OUTCOME_DECODED
        )

        createEntry(uri = uri)
    }

    internal fun onGalleryPickerLaunching() {
        authOverrideState.setOverride(enabled = true)
    }

    internal fun onScanEntryQr(uri: Uri?) {
        authOverrideState.setOverride(enabled = false)

        if (uri == null) return

        viewModelScope.launch {
            when (val result = scanEntryQrUseCase(uri = uri)) {
                is QrScanResult.Decoded -> {
                    logQrScanAttempt(
                        source = SOURCE_GALLERY,
                        outcome = OUTCOME_DECODED
                    )

                    createEntry(uri = result.value)
                }

                is QrScanResult.NotFound -> {
                    logQrScanAttempt(
                        source = SOURCE_GALLERY,
                        outcome = OUTCOME_NOT_FOUND
                    )

                    eventFlow.update { HomeScanEvent.OnEntryCreationFailed }
                }

                is QrScanResult.ReadError -> {
                    logQrScanAttempt(
                        source = SOURCE_GALLERY,
                        outcome = OUTCOME_READ_ERROR,
                        cause = result.cause
                    )

                    eventFlow.update { HomeScanEvent.OnEntryCreationFailed }
                }
            }
        }
    }

    private fun createEntry(uri: String) {
        viewModelScope.launch {
            createEntryUseCase(uri = uri)
                .fold(
                    onFailure = { HomeScanEvent.OnEntryCreationFailed },
                    onSuccess = { HomeScanEvent.OnEntryCreationSucceeded }
                )
                .also { event -> eventFlow.update { event } }
        }
    }

    private fun logQrScanAttempt(
        source: String,
        outcome: String,
        cause: String? = null
    ) {
        AuthenticatorLogger.i(TAG, "QR scan attempt: source=$source outcome=$outcome cause=${cause ?: NONE}")
    }

    private companion object {

        private const val TAG = "HomeScanViewModel"

        private const val SOURCE_CAMERA = "camera"
        private const val SOURCE_GALLERY = "gallery"

        private const val OUTCOME_DECODED = "decoded"
        private const val OUTCOME_NOT_FOUND = "not_found"
        private const val OUTCOME_READ_ERROR = "read_error"

        private const val NONE = "none"

    }

}
