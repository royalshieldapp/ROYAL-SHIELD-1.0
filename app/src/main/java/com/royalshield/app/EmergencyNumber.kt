package com.royalshield.app

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager

internal fun cleanEmergencyNumber(raw: String): String? =
    raw.filterNot { it.isWhitespace() || it in "()-." }
        .takeIf { it.matches(Regex("[+]?[0-9]{7,15}")) && !it.startsWith("+0") }

internal fun emergencyNumber(context: Context, raw: String): String? {
    val number = cleanEmergencyNumber(raw) ?: return null
    if (number.startsWith("+")) return number
    val region = context.getSystemService(TelephonyManager::class.java)?.simCountryIso
        ?.takeIf { it.length == 2 } ?: return number
    return PhoneNumberUtils.formatNumberToE164(number, region.uppercase(java.util.Locale.ROOT)) ?: number
}
