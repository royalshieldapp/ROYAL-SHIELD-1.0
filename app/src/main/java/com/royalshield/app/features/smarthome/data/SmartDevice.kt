package com.royalshield.app.features.smarthome.data

import com.royalshield.app.features.smarthome.domain.DeviceCapability

enum class DeviceType {
    LIGHT,
    SWITCH,
    PLUG,
    THERMOSTAT,
    AC,
    CAMERA,
    MOTION_SENSOR,
    CONTACT_SENSOR,
    LOCK,
    ALARM,
    BLIND,
    SPEAKER,
    TV,
    APPLIANCE,
    OTHER
}

data class SmartDevice(
    val id: String,
    val name: String,
    val type: DeviceType,
    val isConnected: Boolean = false,
    val isOn: Boolean = false,
    val brightness: Float = 1f,
    val lightColorArgb: Long = 0xFFFFE4B5,
    val colorTempKelvin: Int? = null,
    val roomName: String = "Unassigned",
    val capabilities: Set<DeviceCapability> = emptySet(),
    val provider: String = DEMO_PROVIDER,
    val endpointLabel: String = "Demo device"
) {
    companion object {
        const val DEMO_PROVIDER = "Royal Shield Demo"
        const val GOOGLE_HOME_PROVIDER = "Google Home"
        const val SMARTTHINGS_PROVIDER = "Samsung SmartThings"
        const val MATTER_PROVIDER = "Matter"
    }
}
