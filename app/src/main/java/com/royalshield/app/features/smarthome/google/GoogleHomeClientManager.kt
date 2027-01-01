package com.royalshield.app.features.smarthome.google

import android.content.Context
import androidx.activity.ComponentActivity
import com.google.home.FactoryRegistry
import com.google.home.Home
import com.google.home.HomeClient
import com.google.home.HomeConfig
import com.google.home.matter.standard.BooleanState
import com.google.home.matter.standard.ColorControl
import com.google.home.matter.standard.ColorTemperatureLightDevice
import com.google.home.matter.standard.ContactSensorDevice
import com.google.home.matter.standard.DimmableLightDevice
import com.google.home.matter.standard.DimmablePlugInUnitDevice
import com.google.home.matter.standard.DoorLock
import com.google.home.matter.standard.DoorLockDevice
import com.google.home.matter.standard.ExtendedColorLightDevice
import com.google.home.matter.standard.HeatingCoolingUnitDevice
import com.google.home.matter.standard.LevelControl
import com.google.home.matter.standard.OccupancySensing
import com.google.home.matter.standard.OccupancySensorDevice
import com.google.home.matter.standard.OnOff
import com.google.home.matter.standard.OnOffLightDevice
import com.google.home.matter.standard.OnOffPluginUnitDevice
import com.google.home.matter.standard.TemperatureSensorDevice
import com.google.home.matter.standard.Thermostat
import kotlinx.coroutines.Dispatchers

object GoogleHomeClientManager {
    @Volatile
    private var clientInstance: HomeClient? = null

    fun getClient(context: Context): HomeClient = clientInstance ?: synchronized(this) {
        clientInstance ?: Home.getClient(
            context.applicationContext,
            HomeConfig(
                coroutineContext = Dispatchers.IO,
                factoryRegistry = FactoryRegistry(
                    traits = listOf(
                        OnOff,
                        LevelControl,
                        ColorControl,
                        DoorLock,
                        Thermostat,
                        OccupancySensing,
                        BooleanState
                    ),
                    types = listOf(
                        OnOffLightDevice,
                        DimmableLightDevice,
                        ColorTemperatureLightDevice,
                        ExtendedColorLightDevice,
                        OnOffPluginUnitDevice,
                        DimmablePlugInUnitDevice,
                        DoorLockDevice,
                        HeatingCoolingUnitDevice,
                        ContactSensorDevice,
                        OccupancySensorDevice,
                        TemperatureSensorDevice
                    )
                )
            )
        ).also { clientInstance = it }
    }

    fun registerPermissionCaller(activity: ComponentActivity) {
        getClient(activity).registerActivityResultCallerForPermissions(activity)
    }
}
