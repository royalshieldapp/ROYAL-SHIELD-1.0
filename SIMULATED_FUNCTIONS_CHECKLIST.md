# Royal Shield - Simulated Functions Checklist

Estado:
- `[ ]` pendiente
- `[!]` requiere credencial, infraestructura o decision de producto antes de cerrar
- `->` hecho o descartado de la lista activa

## Pendientes activos

- [!] Smart Home ya usa Google Home APIs Android SDK 1.9.1 y persistencia Room.
  - Archivos: `app/src/main/java/com/royalshield/app/features/smarthome/`, `app/src/main/java/com/royalshield/app/ui/screens/AutomationScreen.kt`, `app/src/main/java/com/royalshield/app/ui/components/AutomationComponents.kt`.
  - Cambio parcial: OAuth/consentimiento de estructura, lectura de luces y enchufes, encendido/apagado y brillo usan Google Home real; se elimino el proveedor demo.
  - Configurado: proyecto `royalshield-fbd06` importado en Google Home Developer Console, cliente OAuth Android debug registrado para `com.royalshield.app` y usuario de prueba autorizado.
  - Pendiente externo: registrar el SHA-1 de release/Google Play App Signing y probar con Google Play services compatible y un hogar real.

- [!] VPN ya no usa config mock en Android, pero requiere infraestructura WireGuard real.
  - Archivos: `app/src/main/java/com/royalshield/app/vpn/VpnProfileRepository.kt`, `backend/routes/vpn.js`, `app/src/main/java/com/royalshield/app/ui/screens/VpnScreen.kt`.
  - Cambio parcial: Android consulta `/api/vpn/status`, `/api/vpn/servers` y `/api/vpn/config`; el servicio usa `GoBackend` de WireGuard; backend responde `not_configured` o `peer_registration_not_configured` en vez de simular.
  - Pendiente: configurar servidor WireGuard real y flujo de registro de peers antes de marcarlo hecho.

-> [x] Loyalty usa variables en memoria como "mock database".
  - Archivos: `backend/routes/loyalty.js`, `app/src/main/java/com/royalshield/app/data/LoyaltyRepository.kt`.
  - Meta: persistir por usuario en base de datos o storage durable. (MIGRADO A FIREBASE FIRESTORE)

- [ ] Threat map/risk endpoints devuelven datos dummy o `mock-h3`.
  - Archivos: `backend/routes/threats.js`, `backend/routes/risk.js`, `royal_shield_backend_unified/api/routes/risk_maps.py`, `royal_shield_backend_unified/api/routes/hotspots.py`.
  - Meta: conectar a fuentes reales o a eventos reales almacenados.

- [ ] Business lead solo responde al cliente y tiene TODO de email/CRM.
  - Archivos: `backend/routes/business.js`, `royal_shield_backend_unified/api/routes/business.py`, `app/src/main/java/com/royalshield/app/data/BusinessRepository.kt`.
  - Meta: guardar lead y notificar por proveedor configurado.

- [!] Billing/entitlements implementado en fuente el 2026-08-13; pendiente de configuración y validación E2E.
  - Archivos: `backend/routes/billing.js`, `royal_shield_backend_unified/api/routes/billing.py`, `app/src/main/java/com/royalshield/app/billing/BillingRepository.kt`.
  - Implementado: autenticación Firebase, verificación server-side con Google Play, persistencia del hash del token y concesión Android solo tras respuesta verificada.
  - Pendiente de validación: configurar `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` en Render, desplegar, confirmar IDs activos y ejecutar compra/restauración/cancelación con una build de Internal testing. No se considera una compra E2E verificada todavía.

-> [x] Policy Manager inicia con persistencia real y sin datos mock.
  - Archivo: `app/src/main/java/com/royalshield/app/ui/screens/PolicyManagerScreen.kt`.
  - Implementado: persistencia con SharedPreferences, limpieza de samples legacy (`removeLegacySamplePolicies`) y arranque por defecto vacío (`defaultSecurityPolicies()`).

-> [x] Reports Center genera PDFs reales y persiste historial.
  - Archivo: `app/src/main/java/com/royalshield/app/ui/screens/ReportsCenterScreen.kt`.
  - Implementado: renderizado PDF con `PdfDocument`, persistencia con SharedPreferences y filtrado de sample reports hardcodeados (`removeLegacySampleReports`).

-> [x] Solution Engine y AiManager operan fail-closed sin resultados sintéticos ni "100% nominal".
  - Archivos: `app/src/main/java/com/royalshield/app/ui/screens/SolutionEngineScreen.kt`, `app/src/main/java/com/royalshield/app/managers/AiManager.kt`.
  - Tests: `SolutionEngineTruthfulnessTest.kt`, `AiManagerTruthfulnessTest.kt`.
  - Revisión 2026-10-23: Solution Engine presenta todos los nodos/subnodos como `UNAVAILABLE`; escaneo, reparación y flujo en vivo quedan deshabilitados mientras no exista telemetría verificada. `AiManager.simulateThreatAnalysis()` sigue declarado pero no tiene llamadas encontradas; su eliminación y auditoría de los fallbacks de Script Lab quedan pendientes de una revisión separada.
  - Implementado: `solutionEngineUnavailablePresentation()` y `unavailableAiResult()` sin resultados falsos de seguridad.

-> [x] Voice scam screen incrementa amenazas con random.
  - Archivo: `app/src/main/java/com/royalshield/app/ui/screens/VoiceScamScreen.kt`.
  - Meta: alimentar desde `VoiceScamDetectionService` o logs reales.

- [!] Seguridad alta: el token Mapbox anteriormente expuesto debe rotarse en Mapbox.
  - Cambio: `settings.gradle.kts` lee `MAPBOX_DOWNLOADS_TOKEN` desde el entorno o `local.properties`.

- [!] Config/API faltante al migrar desde otros Royal Shield.
  - Hallazgo: este checkout solo tenia `sdk.dir` en `local.properties`; faltaban nombres de claves Android usadas por Gradle.
  - Hallazgo: faltaban variables OpenClaw email/Whisper en `backend/.env.example`.
  - Hallazgo audit: AdMob seguia con ID de prueba hardcodeado en manifest.
  - Cambio parcial: agregado `local.properties.example`, documentadas variables backend faltantes sin secretos reales y `ADMOB_APP_ID` ahora entra por placeholder.

## Hechas / descartadas

-> Phone number checker ya no inventa resultados cuando falta `NUMVERIFY_API_KEY` o falla NumVerify.
  - Cambio: valida E.164, usa HTTPS y devuelve errores de configuración/proveedor explícitos.

-> Speed test mide ping, descarga y subida reales contra el backend configurado.
  - Cambio: Android realiza la medición fuera del composable y el backend entrega payloads sin cache.

-> GPS tracking Android enviaba a `https://your-api.com/location`.
  - Cambio: conectado a `BuildConfig.API_BASE_URL + /api/location/track` y agregado endpoint backend con validacion.
  - Validado: POST `/api/location/track`, bloqueo de `/api/location/recent` sin secreto y lectura con `X-Internal-Secret`.
