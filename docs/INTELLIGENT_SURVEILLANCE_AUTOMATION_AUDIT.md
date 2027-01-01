# Royal Shield — Intelligent Surveillance & Smart Automation Audit

**Branch:** `feature/intelligent-surveillance-automation` (branched from `royalshield-v1.0.2-unified` at `65e63e0d`)  
**Date:** 2027-01-01

---

## 1. Phase 0 — Repository & Branch Comparison

| Branch | Status vs `royalshield-v1.0.2-unified` | Role |
| :--- | :--- | :--- |
| `royalshield-v1.0.2-unified` | Current base (`65e63e0d`) | Active Android v1.5 (versionCode 7, Billing 8.0.0) + Unified FastAPI backend (44 routes live on Render) |
| `origin/master` | 29 commits behind | Legacy base |
| `feature/intelligent-surveillance-automation` | New isolated branch | All Surveillance & Smart Automation work |

### Existing Components Inventoried
- **Surveillance / Cameras:** `SecurityCameraScreen.kt`, `SecurityCameraViewModel.kt`, `CameraDesignComponents.kt`, `EmergencyCameraManager.kt`, `SoundDetectionScreen.kt`
- **Smart Home / Google Home:** `features/smarthome/SmartHomeViewModel.kt`, `data/SmartDevice.kt`, `data/SmartDeviceEntity.kt`, `data/SmartDeviceDao.kt`, `data/SmartHomeRepository.kt`, `google/GoogleHomeClientManager.kt`, `google/GoogleHomeRepository.kt`
- **Automation & Rules:** `AutomationScreen.kt`, `AutomationLawsScreen.kt`, `data/db/AutomationRule.kt`, `data/db/Routine.kt`, `data/db/RoutineDao.kt`, `services/AutomationEngine.kt`, `services/AutomationService.kt`, `services/AutomationBootReceiver.kt`, `managers/AutomationEvaluator.kt`
- **Business Automation:** `BusinessDashboardScreen.kt`, `BusinessScreen.kt`
- **Royal Map / Forecast / Orb:** `RoyalMapScreen.kt`, `RiskApiClient.kt`, `RoyalSecurityOrb.kt`, `DashboardAgentControls.kt`

---

## 2. Root Cause Analysis

### A. Google Home Authorization Error (`"App not verified"`)
- **Cause:** OAuth Consent Screen / Google Home Developer Console for project `royalshield-fbd06` is not verified for external users, and test accounts / debug SHA-1 (`5C:A7:E2:AF:63:5E:15:36:8F:B4:6E:A3:2C:D6:49:3E:3B:2F:18:DA`) must be registered.
- **Secondary Code Cause:** `SmartHomeViewModel.kt` caught all exceptions and replaced them with the generic message `"Google Home authorization or scan failed"`, hiding actionable causes (permission denied, unverified OAuth, missing home structure, network error).

### B. Missing Lights, Color Controls, Locks, Thermostats & Sensors
- **Cause 1:** `GoogleHomeClientManager.kt` only registered `traits = listOf(OnOff, LevelControl)` and only 5 device types (`OnOffLightDevice`, `DimmableLightDevice`, `ExtendedColorLightDevice`, `OnOffPluginUnitDevice`, `DimmablePlugInUnitDevice`).
- **Cause 2:** `GoogleHomeRepository.kt` silently returned `null` for any device that was not a light or plug (`else -> return null`), dropping locks, thermostats, AC units, contact/motion/temperature sensors, etc.
- **Cause 3:** `ColorTemperatureLightDevice` and `ColorControl` trait were never registered or written back to Google Home.

### C. Existing Local Work Preserved
- Pre-existing staged `RoyalSplash-Gold` files and unstaged `RoyalIcon.kt` / `RoyalIconTest.kt` edits were **preserved untouched**.

---

## 3. Provider Compatibility Matrix

| Provider | Integration Status | Auth Required | Capabilities | Notes |
| :--- | :---: | :---: | :--- | :--- |
| **Google Home APIs (SDK 17.1.0)** | Active (upgraded) | Google OAuth + Home Console | Lights (On/Off, Dim, RGB/Color), Plugs, Locks, Thermostats, Sensors | Requires SHA-1 + Test User in `royalshield-fbd06` |
| **Samsung SmartThings API** | Architecture Ready (External Token Pending) | OAuth 2.0 / PAT | Full device graph, scenes, routines | Needs SmartThings Developer App credentials |
| **Matter** | Partial via Google Home | Local Commissioning | Standard Matter device types | Uses Google Home Matter bridge |
| **Philips Hue** | Planned Adapter | Hue Bridge / OAuth | RGB lights, scenes, rooms | No secrets committed |
| **Home Assistant** | Planned Adapter | Long-Lived Token / URL | Self-hosted entities | User-provided endpoint |
| **Tuya Smart / Smart Life** | Planned Adapter | Tuya Cloud OAuth | Plugs, lights, sensors | Requires commercial project approval |
| **Amazon Alexa** | Evaluation Only | LWA OAuth | Limited mobile control surface | Respect official Smart Home skill rules |
| **LG ThinQ** | Evaluation Only | ThinQ PAT / OAuth | Appliances, AC | Region-dependent API availability |

---

## 4. External Configurations Pending (No Secrets in Repo)
1. **Google Cloud Console (`royalshield-fbd06`):** Add Gmail to OAuth Consent Screen Test Users; confirm debug SHA-1 `5C:A7:E2:AF:63:5E:15:36:8F:B4:6E:A3:2C:D6:49:3E:3B:2F:18:DA`.
2. **Google Home Developer Console:** Register package `com.royalshield.app` and enable Home APIs.
3. **Firebase App Check:** Register emulator `36`-char debug token UUID in App Check → Manage debug tokens.
4. **SmartThings / Hue / Tuya / ThinQ:** Create developer apps only when user authorizes external accounts.

---

## 5. Rollback Plan
- All work is isolated on `feature/intelligent-surveillance-automation`.
- No destructive Room schema migrations were introduced; existing `smart_devices` table remains intact.
- To revert: `git checkout royalshield-v1.0.2-unified` (no changes pushed to `master` or production).
