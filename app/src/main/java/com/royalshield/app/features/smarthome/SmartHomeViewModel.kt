package com.royalshield.app.features.smarthome

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.royalshield.app.data.db.AppDatabase
import com.royalshield.app.features.smarthome.data.SmartDevice
import com.royalshield.app.features.smarthome.data.SmartHomeRepository
import com.royalshield.app.features.smarthome.google.GoogleHomeRepository
import com.royalshield.app.features.smarthome.domain.AutomationTemplateCatalog
import com.royalshield.app.features.smarthome.domain.ConnectedProvider
import com.royalshield.app.features.smarthome.domain.DeviceCapability
import com.royalshield.app.features.smarthome.domain.ProviderConnectionState
import com.royalshield.app.features.smarthome.domain.SmartAutomationTemplate
import com.royalshield.app.features.smarthome.domain.SurveillanceMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SmartHomeUiState(
    val isScanning: Boolean = false,
    val scannedDevices: List<SmartDevice> = emptyList(),
    val connectedDevices: List<SmartDevice> = emptyList(),
    val message: String? = null,
    val diagnosticDetail: String? = null,
    val isDemoProvider: Boolean = false,
    val activeSurveillanceMode: SurveillanceMode = SurveillanceMode.HOME,
    val templates: List<SmartAutomationTemplate> = AutomationTemplateCatalog.all,
    val connectedProviders: List<ConnectedProvider> = defaultConnectedProviders()
)

private fun defaultConnectedProviders(): List<ConnectedProvider> = listOf(
    ConnectedProvider(
        id = "google_home",
        name = "Google Home",
        state = ProviderConnectionState.AUTHORIZATION_REQUIRED,
        supportedCapabilities = setOf(
            DeviceCapability.ON_OFF,
            DeviceCapability.BRIGHTNESS,
            DeviceCapability.COLOR_RGB,
            DeviceCapability.COLOR_TEMPERATURE,
            DeviceCapability.LOCK_CONTROL,
            DeviceCapability.TEMPERATURE_CONTROL,
            DeviceCapability.CONTACT_SENSOR,
            DeviceCapability.MOTION_SENSOR
        ),
        diagnosticMessage = "Requires OAuth Test User + debug SHA-1 in Google Cloud Console (royalshield-fbd06)."
    ),
    ConnectedProvider(
        id = "smartthings",
        name = "Samsung SmartThings",
        state = ProviderConnectionState.NOT_CONFIGURED,
        supportedCapabilities = setOf(DeviceCapability.ON_OFF, DeviceCapability.BRIGHTNESS, DeviceCapability.COLOR_RGB),
        diagnosticMessage = "OAuth developer credentials pending authorization."
    ),
    ConnectedProvider(
        id = "matter",
        name = "Matter",
        state = ProviderConnectionState.AUTHORIZATION_REQUIRED,
        supportedCapabilities = setOf(DeviceCapability.ON_OFF, DeviceCapability.BRIGHTNESS, DeviceCapability.LOCK_CONTROL),
        diagnosticMessage = "Available via Google Home Matter bridge once authorized."
    ),
    ConnectedProvider(
        id = "philips_hue",
        name = "Philips Hue",
        state = ProviderConnectionState.NOT_CONFIGURED,
        supportedCapabilities = setOf(DeviceCapability.ON_OFF, DeviceCapability.BRIGHTNESS, DeviceCapability.COLOR_RGB, DeviceCapability.COLOR_TEMPERATURE)
    ),
    ConnectedProvider(
        id = "home_assistant",
        name = "Home Assistant",
        state = ProviderConnectionState.NOT_CONFIGURED,
        supportedCapabilities = setOf(DeviceCapability.ON_OFF, DeviceCapability.BRIGHTNESS, DeviceCapability.CAMERA_STREAM)
    ),
    ConnectedProvider(
        id = "tuya",
        name = "Tuya Smart",
        state = ProviderConnectionState.NOT_CONFIGURED,
        supportedCapabilities = setOf(DeviceCapability.ON_OFF, DeviceCapability.BRIGHTNESS, DeviceCapability.CONTACT_SENSOR)
    ),
    ConnectedProvider(
        id = "alexa",
        name = "Amazon Alexa",
        state = ProviderConnectionState.UNAVAILABLE,
        supportedCapabilities = emptySet(),
        diagnosticMessage = "Evaluation only — limited mobile control surface."
    ),
    ConnectedProvider(
        id = "lg_thinq",
        name = "LG ThinQ",
        state = ProviderConnectionState.NOT_CONFIGURED,
        supportedCapabilities = setOf(DeviceCapability.TEMPERATURE_CONTROL, DeviceCapability.ON_OFF)
    )
)

class SmartHomeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: SmartHomeRepository = GoogleHomeRepository(
        application,
        AppDatabase.getDatabase(application).smartDeviceDao()
    )
    private val _uiState = MutableStateFlow(SmartHomeUiState())
    val uiState: StateFlow<SmartHomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.connectedDevices.collect { connected ->
                _uiState.update { state ->
                    state.copy(
                        connectedDevices = connected,
                        scannedDevices = state.scannedDevices.filterNot { candidate ->
                            connected.any { it.id == candidate.id }
                        }
                    )
                }
            }
        }
    }

    fun scan() {
        if (_uiState.value.isScanning) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _uiState.update { it.copy(message = "Google Home requires Android 10 or newer") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, message = null) }
            runCatching {
                val authorized = repository.hasPermission() || repository.requestPermission()
                if (!authorized) error("Google Home permission was not granted")
                repository.scan()
            }
                .onSuccess { found ->
                    val connectedIds = _uiState.value.connectedDevices.mapTo(mutableSetOf()) { it.id }
                    val available = found.filterNot { it.id in connectedIds }
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            scannedDevices = available,
                            message = if (available.isEmpty()) "No new devices found" else null
                        )
                    }
                }
                .onFailure { error ->
                    val detail = classifyGoogleHomeError(error)
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            message = detail,
                            diagnosticDetail = error.javaClass.simpleName
                        )
                    }
                }
        }
    }

    fun setSurveillanceMode(mode: SurveillanceMode) {
        _uiState.update { it.copy(activeSurveillanceMode = mode) }
    }

    private fun classifyGoogleHomeError(error: Throwable): String {
        val raw = error.message.orEmpty()
        return when {
            raw.contains("not verified", ignoreCase = true) || raw.contains("OAuth", ignoreCase = true) ->
                "Google Home OAuth not verified yet. Add your Gmail to Test Users and debug SHA-1 in Cloud Console."
            raw.contains("permission", ignoreCase = true) ->
                "Google Home permission was denied. Re-authorize from Connected Services."
            raw.contains("network", ignoreCase = true) || raw.contains("timeout", ignoreCase = true) ->
                "Google Home could not be reached. Check internet connection and retry."
            else -> "Google Home scan failed (${error.javaClass.simpleName}). Check authorization and Home setup."
        }
    }

    fun connect(device: SmartDevice) {
        viewModelScope.launch {
            runCatching { repository.save(device.copy(isConnected = true)) }
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            scannedDevices = state.scannedDevices.filterNot { it.id == device.id },
                            message = "Connected to ${device.name}"
                        )
                    }
                }
                .onFailure { _uiState.update { it.copy(message = "Unable to save device") } }
        }
    }

    fun updateDevice(device: SmartDevice) {
        viewModelScope.launch {
            runCatching { repository.save(device.copy(brightness = device.brightness.coerceIn(0f, 1f))) }
                .onFailure { _uiState.update { it.copy(message = "Unable to update device") } }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
