# GOOGLE PLAY PERMISSIONS DECLARATION & COMPLIANCE DOSSIER
**App Name:** Royal Shield  
**Package Name:** `com.royalshield.app`  
**Current Release Version:** 1.5 (`versionCode: 7`)  
**Target SDK:** 35 (Android 15)  
**Min SDK:** 26 (Android 8.0 Oreo)  
**Date of Audit & Certification:** November 2026  
**Architectural Audience:** Google Play Policy Review Team, Security Auditors, and Muse AI  

---

## 0. EXECUTIVE SUMMARY & ARCHITECTURAL INTENT

Royal Shield is a mission-critical personal physical security, cyber-defense, and threat-forecasting application. It unifies real-time physical danger alerts, discrete silent duress SOS dispatch, local DNS/malware packet filtering via on-device VPN, and package vulnerability scanning.

Because Royal Shield protects users in active life-or-death and high-risk cyber scenarios, it requires specific sensitive permissions. Every declared permission strictly conforms to:
1. **Google Play User Data & Device and Network Abuse Policies**.
2. **Principle of Least Privilege**: Sensitive features remain inactive until explicit, voluntary user opt-in with prominent pre-prompt disclosures.
3. **Zero Third-Party Data Monetization**: No personal data, location traces, SMS contents, installed apps, or audio samples are ever sold, rented, monetized, or shared with advertising brokers.
4. **On-Device Local Processing**: URL phishing inspection, packet filtering, and audio decibel anomaly detection execute directly on-device using local sandboxes.

---

## 1. SMS PERMISSIONS (`SEND_SMS`, `RECEIVE_SMS`, `READ_SMS`)

### 1.1 Declared Categories in Google Play Console
- **Primary Category:** **Physical Safety / Emergency Alerts (Silent Duress SOS)**
- **Secondary Category:** **Device Security / Anti-Phishing Guard (SMS Guard)**

### 1.2 Justification for `android.permission.SEND_SMS` (Direct Silent SOS Transmission)
> **Question in Console:** *Why can't your app use an external SMS intent (`Intent.ACTION_SENDTO`) instead of requesting direct SMS sending permissions?*

**Official Technical Declaration (for Play Console Submission):**
```text
Royal Shield is a personal safety and emergency duress protection suite. The primary feature requiring SEND_SMS is the "Silent Duress SOS Panic Alert" (SosManager).

When a user triggers the discrete SOS button (or emergency shortcut) during an active assault, kidnapping, physical stalker encounter, or severe physical crisis, the application must immediately and autonomously transmit the user's high-precision GPS coordinates (Google Maps URL) to up to 5 designated emergency contacts via carrier SMS.

If the app were forced to use an external intent (Intent.ACTION_SENDTO):
1. The Android OS would switch focus to a third-party messaging app, displaying an interactive compose screen that requires manual confirmation to press "Send".
2. In an active assault, hostage, or stalking situation, this visual change alerts the aggressor, immediately escalating physical danger to the victim.
3. A victim who is incapacitated or physically restrained cannot tap a second confirmation button.
4. When mobile data (4G/5G/Wi-Fi) is unavailable, jammed, or out of range, direct cellular SMS is the only reliable fallback when cloud push (Firebase/Twilio) fails.

Therefore, direct background transmission via SmsManager is an indispensable life-safety requirement.
```

### 1.3 Justification for `android.permission.RECEIVE_SMS` & `android.permission.READ_SMS` (SMS Guard Phishing Shield)
> **Question in Console:** *Why does your app require RECEIVE_SMS and READ_SMS?*

**Official Technical Declaration (for Play Console Submission):**
```text
Royal Shield includes an integrated SMS Phishing Guard (SmsReceiver / PhishingDetectionService) designed to protect users against smishing, malicious banking trojan delivery links, and credential-harvesting vectors.

1. Strict User Opt-In: SMS Guard is disabled by default. It activates ONLY when the user explicitly enables "SMS Phishing Protection" within the Security Settings screen after reviewing a prominent privacy disclosure.
2. Strict Privacy Sandbox: Royal Shield does NOT store, transmit, read, or profile personal SMS conversations. The local broadcast receiver scans incoming messages exclusively for hyperlinks matching Android's Patterns.WEB_URL. Extracted URLs are evaluated against on-device malware indicators and trusted threat feeds. The body of personal messages is instantly discarded from memory.
3. Time-to-Exploit Mitigation: Mobile phishing attacks succeed within seconds of receipt. Real-time background analysis upon receipt is the only technical mechanism capable of intercepting and alerting the user before they tap a compromised link.
```

### 1.4 Code References in Repository
- `app/src/main/java/com/royalshield/app/features/sos/SosManager.kt` (Direct SOS SMS dispatch via `SmsManager.getDefault()`)
- `app/src/main/java/com/royalshield/app/features/security/sms/SmsReceiver.kt` (Protected with `android.permission.BROADCAST_SMS`)
- `app/src/main/java/com/royalshield/app/features/security/sms/PhishingDetectionService.kt` (Local regex URL extraction & threat classification)

---

## 2. PACKAGE VISIBILITY (`QUERY_ALL_PACKAGES`)

### 2.1 Permitted Exception Category in Google Play Console
- **Category:** **Antivirus / Security Apps**

### 2.2 Form Answers for Google Play Console
> **Question in Console:** *Explain how your app qualifies for the QUERY_ALL_PACKAGES permission.*

**Official Technical Declaration:**
```text
Royal Shield provides comprehensive endpoint protection, antivirus capabilities, and device security posture analysis (MalwareScanner and AppThreatAnalyzer).

To safeguard users against malware, stalkerware, fake financial overlays, and ransomware:
1. The antivirus engine must inspect all installed packages (PackageInfo, ApplicationInfo) to assess package identity, version codes, install origins, digital certificate SHA-256 fingerprints, and sensitive permission combinations (such as dangerous overlay SYSTEM_ALERT_WINDOW combined with accessibility abuse).
2. The scanner hashes installed APK packages and verifies them against vulnerability datasets (including CVE, NVD, and threat intelligence engines).
3. Filtered package queries or static <queries> elements are fundamentally insufficient because zero-day malware, stalkerware, and side-loaded malicious APKs use dynamic, arbitrary package names specifically crafted to evade static query filters.

All package telemetry is processed strictly on-device for security scoring and is never exported, sold, or shared for behavioral profiling or advertising.
```

### 2.3 Code References in Repository
- `app/src/main/java/com/royalshield/app/features/security/antivirus/MalwareScanner.kt`
- `app/src/main/java/com/royalshield/app/features/security/antivirus/AppThreatAnalyzer.kt`

---

## 3. GEOLOCATION & BACKGROUND LOCATION (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`)

### 3.1 Declared Category in Google Play Console
- **Category:** **Physical Safety & Geospatial Threat Geo-Fencing**

### 3.2 Form Answers for Google Play Console
> **Question in Console:** *Why does your app need access to location in the background?*

**Official Technical Declaration:**
```text
Royal Shield delivers real-time physical protection and live danger navigation through two vital background services:

1. Geospatial Threat Prediction & Safe Zone Geo-Fencing: Users can configure personal Safe Corridors and receive automated alerts when approaching high-crime zones or leaving safe areas. The background LocationTrackerService evaluates device proximity to active danger zones (using H3 hexagonal geospatial risk models) even when the app is in the background or the screen is locked, providing life-saving warnings before a user enters an active hazard area.
2. Emergency SOS Dynamic Beacon: When an SOS duress event is initiated, if the user moves or is forcibly transported, the background location service continues updating high-precision GPS coordinates so designated emergency contacts receive updated coordinates in real time.

Prominent In-App Disclosure:
Before requesting ACCESS_BACKGROUND_LOCATION, Royal Shield presents a dedicated full-screen disclosure explaining in clear, unambiguous language that location data is collected continuously in the background solely to power active safety alerts and the emergency beacon.
```

### 3.3 Code References in Repository
- `app/src/main/java/com/royalshield/app/features/location/LocationTrackerService.kt` (Foreground location service with sticky notification)
- `app/src/main/java/com/royalshield/app/features/riskprediction/ForecastEngine.kt` (Real-time H3 spatial risk assessment)
- `app/src/main/java/com/royalshield/app/features/sos/EmergencyBeaconService.kt`

---

## 4. LOCAL NETWORK & VPN DEFENSE (`BIND_VPN_SERVICE`, `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `NEARBY_WIFI_DEVICES`)

### 4.1 Declared Category in Google Play Console
- **Category:** **Device Security / Local DNS & Threat Firewall**

### 4.2 Justification for `BIND_VPN_SERVICE`
> **Question in Console:** *Explain how your app utilizes Android's VpnService API.*

**Official Technical Declaration:**
```text
Royal Shield utilizes Android's VpnService API to operate an on-device local DNS firewall and packet-level threat filter (LocalVpnService).

1. Local Loopback Processing: The VPN does NOT route user traffic to external commercial proxy servers. All IP/DNS packets are processed locally inside the Android kernel tun interface on 127.0.0.1.
2. Threat Neutralization: The engine inspects outbound DNS queries against an on-device blacklist of known phishing hosts, malware command-and-control (C2) domains, and invasive tracking endpoints, returning NXDOMAIN to block unauthorized network calls.
3. Complete Privacy: Because inspection occurs on-device, no unencrypted browsing traffic or personal user telemetry is ever collected, routed through external proxy servers, or inspected remotely.
```

### 4.3 Justification for Wi-Fi & Nearby Device Permissions
- `ACCESS_WIFI_STATE` & `NEARBY_WIFI_DEVICES` (Android 12+): Allows `WifiSecurityAuditor` to inspect Wi-Fi encryption protocols (detecting unencrypted open networks, WEP vulnerabilities, and Evil Twin spoofed SSIDs) to warn the user before transmitting sensitive data.

### 4.4 Code References in Repository
- `app/src/main/java/com/royalshield/app/features/security/vpn/LocalVpnService.kt`
- `app/src/main/java/com/royalshield/app/features/security/wifi/WifiSecurityAuditor.kt`

---

## 5. AUDIO & VISUAL SENSORS (`RECORD_AUDIO`, `CAMERA`)

### 5.1 Declared Category in Google Play Console
- **Category:** **Physical Safety & Emergency Incident Recording**

### 5.2 Technical Justification
- `RECORD_AUDIO`:
  1. **Audio Guard (Ambient Threat Detection):** Analyzes ambient acoustic decibel spikes, distress frequencies, and sudden acoustic anomalies (e.g., gunshots, breaking glass, screams). All audio is analyzed in an on-device circular buffer; raw audio is never recorded or uploaded during normal monitoring.
  2. **Emergency SOS Evidence Capture:** When SOS panic mode is activated by the user, the app captures an encrypted 30-second audio/video snapshot stored in private sandbox storage to assist law enforcement.
- `CAMERA`: Used exclusively during an active, user-triggered SOS emergency event for emergency evidence capture and by the QR scanner for secure device pairing.

### 5.3 Code References in Repository
- `app/src/main/java/com/royalshield/app/features/security/audio/AudioGuardService.kt`
- `app/src/main/java/com/royalshield/app/features/sos/EmergencyMediaCapture.kt`

---

## 6. FOREGROUND SERVICE DECLARATIONS (ANDROID 14+ / API 34 COMPLIANCE)

Android 14 (API 34) and Android 15 (API 35) require strict declaration of foreground service types in `AndroidManifest.xml` and specific policy justifications in Google Play Console.

| Foreground Service Type | Android Permission | Service Implementation | Mandatory Play Console Justification |
|:---|:---|:---|:---|
| **Location** | `FOREGROUND_SERVICE_LOCATION` | `LocationTrackerService` | Continuous geo-fence risk calculation and live emergency SOS beacon updates while traveling. |
| **Camera** | `FOREGROUND_SERVICE_CAMERA` | `EmergencyMediaCaptureService` | Captures covert emergency evidence during an active user-initiated SOS alarm. |
| **Microphone** | `FOREGROUND_SERVICE_MICROPHONE` | `AudioGuardService` | Continuous decibel anomaly and distress frequency analysis for personal safety. |
| **Special Use** | `FOREGROUND_SERVICE_SPECIAL_USE` | `SecurityAuditService` | Deep device security audit and continuous real-time malware monitoring. |

---

## 7. HARDWARE, BLUETOOTH & SYSTEM PERMISSIONS

1. `BLUETOOTH_SCAN` (`usesPermissionFlags="neverForLocation"`), `BLUETOOTH_CONNECT`, `BLUETOOTH`, `BLUETOOTH_ADMIN`:
   - Used for **Stalker Tag Detection** (scanning for untrusted BLE tracking beacons/AirTags traveling with the user) and pairing with optional physical SOS panic buttons / wearables.
   - The flag `neverForLocation` guarantees that BLE scans are never derived for geospatial positioning.
2. `SYSTEM_ALERT_WINDOW`:
   - Displays a high-priority, tamper-resistant emergency SOS overlay over the lock screen during active crisis triggers, allowing one-touch police dialing and duress PIN cancellation.
3. `POST_NOTIFICATIONS` (Android 13+):
   - Delivers immediate push alerts for high-risk perimeter breaches, incoming smishing alerts, and active VPN firewall state notifications.
4. `com.android.vending.BILLING`:
   - Google Play In-App Billing for Royal Shield Pro/Enterprise subscriptions.
5. `READ_EXTERNAL_STORAGE` (`android:maxSdkVersion="32"`):
   - On-device file scanner for legacy storage looking for malicious APK downloads.

---

## 8. PROMINENT IN-APP DISCLOSURES & USER CONSENT FLOW

To comply with Google Play User Data policies:
1. **Pre-Permission Educational Dialogs:** Before invoking the system permission prompt (`ActivityResultContracts.RequestPermission`), Royal Shield displays an unmissable modal dialog explaining:
   - What data is requested.
   - Why it is essential to the safety feature.
   - That data is processed locally and never sold or shared.
2. **Explicit Opt-In Toggles:** SMS Phishing Guard, Background Location, and Audio Guard each feature dedicated hardware-style switches in the Settings UI with individual granular consent.
3. **Revocation Support:** Users can revoke permissions at any time directly through the app UI, which gracefully degrades to offline mode without crashing.
4. **Public Privacy Policy:** Full disclosure hosted at `https://royalshield.app/privacy` and embedded locally inside the APK at `app/src/main/assets/privacy_policy_embed.html`.

---

## 9. GOOGLE PLAY REVIEWER DEMONSTRATION SCRIPTS

Google Play requires video links demonstrating sensitive permissions in action.

### 9.1 Video 1: Emergency SOS & SMS Permissions (`SEND_SMS`)
- **Format:** Unlisted YouTube Video (1 to 2 minutes).
- **Step-by-step Script:**
  1. Open Royal Shield on device.
  2. Navigate to **Emergency Settings** -> Show configured Emergency Contact phone number.
  3. Show the prominent in-app disclosure dialog explaining background SMS transmission.
  4. Press and hold the **SOS Panic Shield Button**.
  5. The device triggers haptic vibration and displays the active emergency overlay.
  6. Transition to second phone (emergency contact): Show immediate receipt of the SMS with exact GPS coordinates link: `"🚨 SOS ALERT! I am in danger! Need help immediately. Location: https://maps.google.com/?q=25.7617,-80.1918"`.

### 9.2 Video 2: Antivirus Package Visibility (`QUERY_ALL_PACKAGES`)
- **Format:** Unlisted YouTube Video (1 minute).
- **Step-by-step Script:**
  1. Open Royal Shield -> Navigate to **Cyber Guard / Antivirus Scanner**.
  2. Tap **"Full System Scan"**.
  3. Show the UI dynamically enumerating installed application packages, calculating SHA-256 signatures, and displaying the clean security score.

### 9.3 Video 3: Background Location & Geo-Fence Risk Alert (`ACCESS_BACKGROUND_LOCATION`)
- **Format:** Unlisted YouTube Video (1 to 2 minutes).
- **Step-by-step Script:**
  1. Open Royal Shield -> Navigate to **Royal Map Pro**.
  2. Show prominent disclosure for background location.
  3. Minimize app to background / lock screen.
  4. Simulate movement into a designated high-threat hexagon zone.
  5. Show immediate high-priority heads-up notification: `"⚠️ High-Risk Zone Detected: High incident rate in current sector. Caution advised."`

---

## 10. TECHNICAL REFERENCE FOR MUSE AI & DOWNSTREAM SYSTEMS

```yaml
system: Royal Shield Security & Compliance Architecture
package: com.royalshield.app
version_code: 7
version_name: "1.5"
play_billing_version: "8.0.0"
target_sdk: 35
permissions_total: 29
core_modules:
  sos_dispatch:
    permissions: [SEND_SMS, VIBRATE, SYSTEM_ALERT_WINDOW]
    entrypoint: com.royalshield.app.features.sos.SosManager
    safety_classification: LIFE_CRITICAL
  sms_guard:
    permissions: [RECEIVE_SMS, READ_SMS]
    entrypoint: com.royalshield.app.features.security.sms.SmsReceiver
    data_retention: ZERO_STORAGE_LOCAL_REGEX_ONLY
  malware_scanner:
    permissions: [QUERY_ALL_PACKAGES, READ_EXTERNAL_STORAGE]
    entrypoint: com.royalshield.app.features.security.antivirus.MalwareScanner
    classification: ANTIVIRUS_SECURITY_EXCEPTION
  geospatial_risk:
    permissions: [ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, ACCESS_BACKGROUND_LOCATION, FOREGROUND_SERVICE_LOCATION]
    entrypoint: com.royalshield.app.features.location.LocationTrackerService
    algorithm: H3_HEXAGONAL_SPATIAL_INDEXING
  local_firewall:
    permissions: [BIND_VPN_SERVICE, INTERNET, ACCESS_NETWORK_STATE]
    entrypoint: com.royalshield.app.features.security.vpn.LocalVpnService
    architecture: ON_DEVICE_LOOPBACK_DNS_FILTER
  audio_guard:
    permissions: [RECORD_AUDIO, FOREGROUND_SERVICE_MICROPHONE]
    entrypoint: com.royalshield.app.features.security.audio.AudioGuardService
    processing: ON_DEVICE_CIRCULAR_BUFFER_DECIBEL_ANOMALY
```

*Certified by Royal Shield Engineering & Compliance Team — November 2026.*
