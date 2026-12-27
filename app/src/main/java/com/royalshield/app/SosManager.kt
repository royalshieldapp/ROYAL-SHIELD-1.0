package com.royalshield.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.util.Log
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import com.royalshield.app.managers.SosSmsManager
import android.widget.Toast
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.LocationServices
import com.royalshield.app.managers.PreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object SosManager {

    /**
     * Triggers a comprehensive SOS alert:
     * 1. Vibrates device for feedback.
     * 2. Gathers location.
     * 3. Requests SMS through the authenticated gateway or the device.
     * 4. Logs event locally and in Firebase.
     */
    fun triggerSos(context: Context, silent: Boolean = false) {
        // 1. Initial haptic feedback
        vibrate(context, 100)
        
        // 2. Gather All Contacts
        val allContacts = emergencyNumbers(context)

        if (allContacts.isEmpty()) {
            Toast.makeText(
                context,
                "No emergency contacts configured! Please add emergency contacts to enable SOS dispatch.",
                Toast.LENGTH_LONG
            ).show()
            try {
                val intent = Intent(context, MainActivity::class.java).apply {
                    putExtra("navigate_to", "contacts")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.e("SosManager", "Failed to auto-open contacts screen", e)
            }
            return
        }

        // A stalled location request must not block dispatch.
        CoroutineScope(Dispatchers.Main).launch {
            val location = if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                runCatching {
                    withTimeoutOrNull(3000) { LocationServices.getFusedLocationProviderClient(context).lastLocation.await() }
                }.getOrNull()
            } else null
            executeSosDelivery(context, allContacts, location, silent)
        }
    }

    fun triggerSilentSos(context: Context) = triggerSos(context, silent = true)

    private fun executeSosDelivery(context: Context, phoneNumbers: List<String>, location: Location?, silent: Boolean) {
        val lat = location?.latitude
        val lng = location?.longitude
        
        val mapsUrl = if (lat != null && lng != null) {
            "https://maps.google.com/?q=$lat,$lng"
        } else {
            "Unknown Location"
        }
        
        val message = "🚨 SOS ALERT! I am in danger! Need help immediately. Last known location: $mapsUrl"

        // 1. Log Local History
        PreferencesManager.addSOSEvent(
            hasLocation = location != null,
            latitude = lat,
            longitude = lng
        )

        // 2. Notify Cloud (Firebase)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = com.royalshield.app.data.SosRepository()
                repository.sendSosAlert(latitude = lat, longitude = lng)
            } catch (e: Exception) {
                Log.e("SosManager", "Firebase SOS update failed", e)
            }
        }

        SosSmsManager(context).send(phoneNumbers, message, lat, lng, silent = silent)

        // 4. Final confirmation vibration
        vibrate(context, 500)
    }

    internal fun emergencyNumbers(context: Context): List<String> =
        (listOfNotNull(PreferencesManager.getEmergencyPhone()) +
            PreferencesManager.getEmergencyContacts().map { it.phone })
            .mapNotNull { emergencyNumber(context, it) }.distinct()

    private fun vibrate(context: Context, duration: Long) {
        if (!PreferencesManager.isVibrationEnabled()) return
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            vibrator.vibrate(duration)
        }
    }
}
