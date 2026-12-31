package org.openverein.app.ui.pairing

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openverein.app.BuildConfig
import org.openverein.app.core.PairingParseResult
import org.openverein.app.core.PairingPayload
import org.openverein.app.core.PairingUriParser
import org.openverein.app.data.remote.ApiException
import org.openverein.app.data.repository.AuthRepository

data class PairingUiState(
    val pairingInput: String = "",
    val deviceName: String = defaultDeviceName(),
    val showScanner: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val pairedSuccessfully: Boolean = false,
)

private fun defaultDeviceName(): String {
    val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
    val model = Build.MODEL?.trim().orEmpty()
    val raw = when {
        model.startsWith(manufacturer, ignoreCase = true) -> model
        manufacturer.isNotBlank() && model.isNotBlank() -> "$manufacturer $model"
        model.isNotBlank() -> model
        else -> "Android-Gerät"
    }
    return raw.replaceFirstChar { it.uppercase() }.take(60)
}

class PairingViewModel(
    private val authRepository: AuthRepository,
    initialUri: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(PairingUiState(pairingInput = initialUri.orEmpty()))
    val state: StateFlow<PairingUiState> = _state.asStateFlow()

    private var initialHandled = false

    fun consumeInitialUriIfPresent(onConsumed: () -> Unit) {
        if (initialHandled) return
        initialHandled = true
        val uri = _state.value.pairingInput
        if (uri.isNotBlank()) {
            onConsumed()
            submitRawInput(uri)
        }
    }

    fun onPairingInputChanged(value: String) {
        _state.update { it.copy(pairingInput = value, error = null) }
    }

    fun onDeviceNameChanged(value: String) {
        _state.update { it.copy(deviceName = value.take(60)) }
    }

    fun setScannerVisible(visible: Boolean) {
        _state.update { it.copy(showScanner = visible, error = if (visible) null else it.error) }
    }

    fun onQrScanned(rawValue: String) {
        if (_state.value.isSubmitting) return
        _state.update { it.copy(showScanner = false, pairingInput = rawValue, error = null) }
        submitRawInput(rawValue)
    }

    fun submitCurrentInput() {
        submitRawInput(_state.value.pairingInput)
    }

    private fun submitRawInput(raw: String) {
        if (_state.value.isSubmitting) return
        when (val parsed = PairingUriParser.parseUri(raw, allowLocalHttp = BuildConfig.ALLOW_LOCAL_HTTP)) {
            is PairingParseResult.Invalid -> {
                _state.update { it.copy(error = parsed.message) }
            }

            is PairingParseResult.Valid -> {
                exchangePayload(parsed.payload)
            }
        }
    }

    private fun exchangePayload(payload: PairingPayload) {
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, error = null) }
            try {
                authRepository.pair(payload, _state.value.deviceName)
                _state.update { it.copy(isSubmitting = false, pairedSuccessfully = true) }
            } catch (e: ApiException) {
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        error = e.message ?: "Kopplung fehlgeschlagen.",
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        error = "Kopplung fehlgeschlagen: ${e.localizedMessage ?: "Unbekannter Fehler"}",
                    )
                }
            }
        }
    }

    companion object {
        fun factory(
            authRepository: AuthRepository,
            initialUri: String?,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PairingViewModel(authRepository, initialUri) as T
            }
        }
    }
}
